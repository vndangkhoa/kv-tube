import { NextRequest, NextResponse } from 'next/server';
import { tokenWantsBearer } from '../../../services/invidiousToken';
import {
  fetchWithCompanionRedirects,
  getCompanionRoot,
  shouldInjectLocalParam,
} from '../../../services/companionUrl';
import {
  fetchInnertubeSuggestions,
  searchInnertube,
} from '../../../services/innertubeSearch';
import {
  buildDashManifest,
  getAuthFeedInvidious,
  getAuthHistoryInvidious,
  getAuthSubscriptionsInvidious,
  getCaptionWebVtt,
  getChannelInvidious,
  getChannelTabInvidious,
  getCommentsInvidious,
  getMixInvidious,
  getPlaylistInvidious,
  getPopularInvidious,
  getStatsInvidious,
  getTrendingInvidious,
  getVideoInvidious,
  resolveLatestVersionParamsLocal,
} from '../../../services/innertubeEngine';

export const dynamic = 'force-dynamic';

export async function GET(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const { path } = await context.params;
  return handleProxy(req, path);
}

export async function POST(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const { path } = await context.params;
  return handleProxy(req, path);
}

export async function DELETE(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const { path } = await context.params;
  return handleProxy(req, path);
}

export async function HEAD(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const { path } = await context.params;
  return handleProxy(req, path);
}

export async function OPTIONS() {
  return new NextResponse(null, {
    status: 204,
    headers: {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, POST, DELETE, OPTIONS, HEAD',
      'Access-Control-Allow-Headers': '*',
    },
  });
}

const PUBLIC_FALLBACK_INSTANCES = [
  'https://invidious.nerdvpn.de',
  'https://inv.nadeko.net',
  'https://yewtu.be',
];

type ProxyCandidate = {
  baseUrl: string;
  kind: 'invidious' | 'companion' | 'public';
};

type CachedApiResponse = {
  body: ArrayBuffer;
  status: number;
  contentType: string;
  freshUntil: number;
  staleUntil: number;
};

// Server-side in-memory Stale-While-Revalidate (SWR) LRU cache + in-flight coalescing
const SERVER_API_CACHE = new Map<string, CachedApiResponse>();
const SERVER_INFLIGHT = new Map<string, Promise<CachedApiResponse | null>>();
const SERVER_BG_REFRESHING = new Set<string>();
const MAX_SERVER_CACHE_ENTRIES = 400;
const SEARCH_DEGRADED_COOLDOWN_MS = 2 * 60 * 1000;
let invidiousSearchDegradedUntil = 0;

// Direct videoplayback 302 redirect cache + streaming initial prefix cache (Init + sidx + Segment #1)
const VIDEOPLAYBACK_REDIRECT_CACHE = new Map<string, { url: string; expiry: number }>();
const AUDIO_PREFIX_BYTES = 212_992; // 208 KB (init + sidx + seg1 even on 1-3h mixes)
const VIDEO_PREFIX_BYTES = 524_288; // 512 KB
const HIGH_BITRATE_INIT_PREFIX_BYTES = 16_384; // 16 KB (init + sidx only for 1440p/4K)
const PREFIX_CACHE_TTL_MS = 3 * 60 * 1000;
const MAX_PREFIX_CACHE_ENTRIES = 16;
const MAX_PREFIX_CACHE_BYTES = 16 * 1024 * 1024;
const STARTUP_PREWARM_MAX_BPS = 750_000;
// Direct CDN requests share the standalone Innertube engine egress IP.
const DIRECT_VIDEO_PROXY = process.env.KVTUBE_DIRECT_VIDEO_PROXY !== '0';
const VIDEOPLAYBACK_POST_BODY = new Uint8Array([0x78, 0]);

type StreamPrefixEntry = {
  buf: Uint8Array;
  loaded: number;
  done: boolean;
  failed: boolean;
  contentType: string;
  clen: string;
  expiry: number;
  waiters: Array<{ need: number; resolve: () => void }>;
};

const STREAM_PREFIX_CACHE = new Map<string, StreamPrefixEntry>();

function setRedirectCache(key: string, url: string) {
  if (VIDEOPLAYBACK_REDIRECT_CACHE.has(key)) {
    VIDEOPLAYBACK_REDIRECT_CACHE.delete(key);
  }
  VIDEOPLAYBACK_REDIRECT_CACHE.set(key, { url, expiry: Date.now() + 15 * 60 * 1000 });
  if (VIDEOPLAYBACK_REDIRECT_CACHE.size > 500) {
    const oldest = VIDEOPLAYBACK_REDIRECT_CACHE.keys().next().value;
    if (oldest) VIDEOPLAYBACK_REDIRECT_CACHE.delete(oldest);
  }
}

function getRedirectCache(key: string): string | null {
  const hit = VIDEOPLAYBACK_REDIRECT_CACHE.get(key);
  if (!hit) return null;
  if (Date.now() > hit.expiry) {
    VIDEOPLAYBACK_REDIRECT_CACHE.delete(key);
    return null;
  }
  return hit.url;
}

const LATEST_VERSION_CACHE = new Map<string, { params: URLSearchParams; expiry: number }>();
const LATEST_VERSION_INFLIGHT = new Map<string, Promise<URLSearchParams | null>>();
const MAX_LATEST_VERSION_ENTRIES = 300;

async function resolveLatestVersionParams(
  videoId: string,
  itag: string,
  companionRoot: string,
  signal?: AbortSignal
): Promise<URLSearchParams | null> {
  const key = `${videoId}:${itag}`;
  const now = Date.now();
  const cached = LATEST_VERSION_CACHE.get(key);
  if (cached) {
    if (now < cached.expiry) {
      return new URLSearchParams(cached.params);
    }
    LATEST_VERSION_CACHE.delete(key);
  }

  let job = LATEST_VERSION_INFLIGHT.get(key);
  if (!job) {
    job = (async () => {
      try {
        const probeUrl = `${companionRoot}/companion/latest_version?id=${encodeURIComponent(videoId)}&itag=${encodeURIComponent(itag)}&local=true`;
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 10_000);
        try {
          const res = await fetch(probeUrl, {
            method: 'GET',
            headers: {
              Range: 'bytes=0-0',
              'Accept-Encoding': 'identity',
            },
            redirect: 'manual',
            signal: controller.signal,
          });
          res.body?.cancel().catch(() => {});
          const isRedirect =
            res.status === 301 ||
            res.status === 302 ||
            res.status === 303 ||
            res.status === 307 ||
            res.status === 308;
          const loc = res.headers.get('location');
          if (!isRedirect || !loc) return null;

          const resolved = new URL(loc, companionRoot);
          const qp = new URLSearchParams(resolved.searchParams);
          if (
            resolved.hostname.endsWith('.googlevideo.com') &&
            !qp.has('host')
          ) {
            qp.set('host', resolved.hostname);
          }
          if (!qp.has('id')) qp.set('id', videoId);
          if (!qp.has('itag')) qp.set('itag', itag);
          const host = qp.get('host') || '';
          if (!/^[\w.-]+\.googlevideo\.com$/i.test(host) || !qp.get('c') || !qp.get('expire')) {
            return null;
          }

          const expireSec = parseInt(qp.get('expire') || '0', 10);
          const ttlMs =
            expireSec > 0
              ? Math.min(15 * 60 * 1000, Math.max(60_000, expireSec * 1000 - Date.now() - 60_000))
              : 5 * 60 * 1000;

          if (LATEST_VERSION_CACHE.size >= MAX_LATEST_VERSION_ENTRIES) {
            const oldest = LATEST_VERSION_CACHE.keys().next().value;
            if (oldest) LATEST_VERSION_CACHE.delete(oldest);
          }
          LATEST_VERSION_CACHE.set(key, {
            params: new URLSearchParams(qp),
            expiry: Date.now() + ttlMs,
          });
          return qp;
        } finally {
          clearTimeout(timer);
        }
      } catch {
        return null;
      }
    })().finally(() => LATEST_VERSION_INFLIGHT.delete(key));
    LATEST_VERSION_INFLIGHT.set(key, job);
  }

  const result = signal
    ? await Promise.race([
        job,
        new Promise<null>((_, reject) => {
          if (signal.aborted) {
            reject(new DOMException('Aborted', 'AbortError'));
            return;
          }
          signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')), {
            once: true,
          });
        }),
      ])
    : await job;
  return result ? new URLSearchParams(result) : null;
}

function flushPrefixWaiters(entry: StreamPrefixEntry, wakeAll = false) {
  if (entry.waiters.length === 0) return;
  const remaining: Array<{ need: number; resolve: () => void }> = [];
  for (const w of entry.waiters) {
    if (wakeAll || w.need <= entry.loaded) {
      w.resolve();
    } else {
      remaining.push(w);
    }
  }
  entry.waiters = remaining;
}

function evictPrefixCacheIfNeeded(incomingBytes: number) {
  const now = Date.now();
  for (const [k, v] of STREAM_PREFIX_CACHE.entries()) {
    if (now > v.expiry || v.failed) {
      STREAM_PREFIX_CACHE.delete(k);
    }
  }
  let totalBytes = 0;
  for (const v of STREAM_PREFIX_CACHE.values()) {
    totalBytes += v.buf.byteLength;
  }
  while (
    STREAM_PREFIX_CACHE.size > 0 &&
    (STREAM_PREFIX_CACHE.size >= MAX_PREFIX_CACHE_ENTRIES ||
      totalBytes + incomingBytes > MAX_PREFIX_CACHE_BYTES)
  ) {
    const oldest = STREAM_PREFIX_CACHE.keys().next().value;
    if (!oldest) break;
    const removed = STREAM_PREFIX_CACHE.get(oldest);
    if (removed) totalBytes -= removed.buf.byteLength;
    STREAM_PREFIX_CACHE.delete(oldest);
  }
}

function getPrefixCache(key: string): StreamPrefixEntry | null {
  const entry = STREAM_PREFIX_CACHE.get(key);
  if (!entry) return null;
  if (Date.now() > entry.expiry || entry.failed) {
    STREAM_PREFIX_CACHE.delete(key);
    return null;
  }
  return entry;
}

function getGooglevideoHeaders(clientName: string | null): Record<string, string> {
  const h: Record<string, string> = {
    accept: '*/*',
    'accept-encoding': 'identity',
    'accept-language': 'en-us,en;q=0.5',
    origin: 'https://www.youtube.com',
    referer: 'https://www.youtube.com',
  };
  if (clientName === 'ANDROID') {
    h['user-agent'] =
      'com.google.android.youtube/1537338816 (Linux; U; Android 13; en_US; ; Build/TQ2A.230505.002; Cronet/113.0.5672.24)';
  } else if (clientName === 'IOS') {
    h['user-agent'] =
      'com.google.ios.youtube/19.32.8 (iPhone14,5; U; CPU iOS 17_6 like Mac OS X;)';
  } else if (clientName === 'TVHTML5') {
    h['user-agent'] =
      'Mozilla/5.0 (DirectFB; Linux x86_64) Cobalt/4.13031-qa (unlike Gecko) Starboard/1';
  } else if (clientName === 'VISIONOS') {
    h['user-agent'] =
      'Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';
  } else if (clientName === 'ANDROID_VR') {
    h['user-agent'] =
      'com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip';
  } else {
    h['user-agent'] =
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36';
  }
  return h;
}

function buildStreamCacheKey(params: URLSearchParams): string {
  const id = params.get('id') || '';
  const itag = params.get('itag') || '';
  const xtags = params.get('xtags') || '';
  return xtags ? `${id}:${itag}:${xtags}` : `${id}:${itag}`;
}

async function fetchGooglevideoHop(
  targetUrl: string,
  method: 'GET' | 'POST',
  headersToSend: Record<string, string>,
  signal?: AbortSignal
): Promise<Response> {
  const controller = new AbortController();
  const onAbort = () => controller.abort();
  if (signal) {
    if (signal.aborted) throw new DOMException('Aborted', 'AbortError');
    signal.addEventListener('abort', onAbort, { once: true });
  }
  const timer = setTimeout(() => controller.abort(), 10_000);
  try {
    return await fetch(targetUrl, {
      method,
      body: method === 'POST' ? VIDEOPLAYBACK_POST_BODY : undefined,
      redirect: 'manual',
      headers: headersToSend,
      signal: controller.signal,
    });
  } finally {
    clearTimeout(timer);
    if (signal) signal.removeEventListener('abort', onAbort);
  }
}

async function fetchDirectGooglevideoRange(
  params: URLSearchParams,
  rangeBytes: string | null,
  signal?: AbortSignal
): Promise<{ res: Response; method: 'GET' | 'POST' } | null> {
  const host = params.get('host');
  const clientName = params.get('c');
  const expire = params.get('expire');
  if (!host || !/^[\w.-]+\.googlevideo\.com$/i.test(host) || !clientName || !expire) {
    return null;
  }
  if (params.get('enc') === 'true') {
    return null;
  }

  const id = params.get('id') || '';
  const itag = params.get('itag') || '';
  const cacheKey = buildStreamCacheKey(params);
  const cachedRedirectBase = id && itag ? getRedirectCache(cacheKey) : null;

  let targetUrl: string;
  if (cachedRedirectBase) {
    const cu = new URL(cachedRedirectBase);
    if (rangeBytes) {
      cu.searchParams.set('range', rangeBytes);
    } else {
      cu.searchParams.delete('range');
    }
    targetUrl = cu.toString();
  } else {
    const qp = new URLSearchParams(params);
    qp.delete('host');
    qp.delete('title');
    qp.delete('local');
    if (rangeBytes) {
      qp.set('range', rangeBytes);
    }
    targetUrl = `https://${host}/videoplayback?${qp.toString()}`;
  }

  const headersToSend = getGooglevideoHeaders(clientName);

  for (let hop = 0; hop < 4; hop++) {
    let usedMethod: 'GET' | 'POST' = 'GET';
    let res = await fetchGooglevideoHop(targetUrl, 'GET', headersToSend, signal);
    if (res.status === 400 || res.status === 403 || res.status === 405) {
      res.body?.cancel().catch(() => {});
      usedMethod = 'POST';
      res = await fetchGooglevideoHop(targetUrl, 'POST', headersToSend, signal);
    }

    const isRedirect =
      res.status === 301 ||
      res.status === 302 ||
      res.status === 303 ||
      res.status === 307 ||
      res.status === 308;
    const loc = res.headers.get('location');
    if (isRedirect && loc && hop < 3) {
      res.body?.cancel().catch(() => {});
      const locUrl = new URL(loc, targetUrl);
      if (id && itag) {
        const baseForCache = new URL(locUrl.toString());
        baseForCache.searchParams.delete('range');
        setRedirectCache(cacheKey, baseForCache.toString());
      }
      if (rangeBytes) {
        locUrl.searchParams.set('range', rangeBytes);
      }
      targetUrl = locUrl.toString();
      continue;
    }

    if (res.status === 200 || res.status === 206) {
      return { res, method: usedMethod };
    }
    res.body?.cancel().catch(() => {});
    // If cached redirect expired or failed, clear it and retry once from original host
    if (cachedRedirectBase && hop === 0 && id && itag) {
      VIDEOPLAYBACK_REDIRECT_CACHE.delete(cacheKey);
      const qp = new URLSearchParams(params);
      qp.delete('host');
      qp.delete('title');
      qp.delete('local');
      if (rangeBytes) qp.set('range', rangeBytes);
      targetUrl = `https://${host}/videoplayback?${qp.toString()}`;
      continue;
    }
    return null;
  }
  return null;
}

function startStreamPrefix(
  params: URLSearchParams,
  prefixBytes: number
): StreamPrefixEntry | null {
  const id = params.get('id') || '';
  const itag = params.get('itag') || '';
  if (!id || !itag) return null;
  const cacheKey = buildStreamCacheKey(params);
  const existing = getPrefixCache(cacheKey);
  if (existing) return existing;

  const clenNum = parseInt(params.get('clen') || '0', 10);
  const targetSize = clenNum > 0 ? Math.min(prefixBytes, clenNum) : prefixBytes;
  if (targetSize <= 0) return null;

  evictPrefixCacheIfNeeded(targetSize);

  const isAudio =
    itag === '140' ||
    itag === '251' ||
    itag === '250' ||
    itag === '249' ||
    (params.get('mime') || '').startsWith('audio/');

  const entry: StreamPrefixEntry = {
    buf: new Uint8Array(targetSize),
    loaded: 0,
    done: false,
    failed: false,
    contentType: params.get('mime') || (isAudio ? 'audio/mp4' : 'video/mp4'),
    clen: params.get('clen') || '',
    expiry: Date.now() + PREFIX_CACHE_TTL_MS,
    waiters: [],
  };
  STREAM_PREFIX_CACHE.set(cacheKey, entry);

  void (async () => {
    const prefixController = new AbortController();
    let chunkTimer: ReturnType<typeof setTimeout> | null = null;
    const totalTimer = setTimeout(() => prefixController.abort(), 12_000);
    const resetChunkTimer = () => {
      if (chunkTimer) clearTimeout(chunkTimer);
      chunkTimer = setTimeout(() => prefixController.abort(), 6_000);
    };
    let reader: ReadableStreamDefaultReader<Uint8Array> | null = null;
    try {
      const fetched = await fetchDirectGooglevideoRange(
        params,
        `0-${targetSize - 1}`,
        prefixController.signal
      );
      const res = fetched?.res;
      if (!res || !res.body) {
        entry.failed = true;
        STREAM_PREFIX_CACHE.delete(cacheKey);
        return;
      }
      const ct = res.headers.get('content-type');
      if (ct) entry.contentType = ct;
      if (!entry.clen) {
        const cr = res.headers.get('content-range') || '';
        const crTotal = cr.includes('/') ? cr.split('/').pop()?.trim() : '';
        if (crTotal && /^\d+$/.test(crTotal)) {
          entry.clen = crTotal;
        }
      }

      reader = res.body.getReader();
      resetChunkTimer();
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        resetChunkTimer();
        if (value && value.byteLength > 0) {
          const space = entry.buf.byteLength - entry.loaded;
          if (space > 0) {
            const toCopy = Math.min(space, value.byteLength);
            entry.buf.set(value.subarray(0, toCopy), entry.loaded);
            entry.loaded += toCopy;
            flushPrefixWaiters(entry);
          }
          if (entry.loaded >= entry.buf.byteLength) {
            reader.cancel().catch(() => {});
            break;
          }
        }
      }
      if (entry.loaded === 0) {
        entry.failed = true;
        STREAM_PREFIX_CACHE.delete(cacheKey);
      } else if (!entry.clen) {
        entry.clen = String(entry.loaded);
      }
    } catch {
      reader?.cancel().catch(() => {});
      if (entry.loaded === 0) {
        entry.failed = true;
        STREAM_PREFIX_CACHE.delete(cacheKey);
      }
    } finally {
      clearTimeout(totalTimer);
      if (chunkTimer) clearTimeout(chunkTimer);
      entry.done = true;
      flushPrefixWaiters(entry, true);
    }
  })();

  return entry;
}

function waitForPrefixBytes(
  entry: StreamPrefixEntry,
  neededBytes: number,
  signal?: AbortSignal
): Promise<void> {
  if (entry.loaded >= neededBytes || entry.done) {
    return Promise.resolve();
  }
  if (signal?.aborted) {
    return Promise.reject(new DOMException('Aborted', 'AbortError'));
  }
  return new Promise<void>((resolve, reject) => {
    let settled = false;
    const cleanup = () => {
      clearTimeout(maxWaitTimer);
      if (signal) signal.removeEventListener('abort', onAbort);
    };
    const waiter = {
      need: neededBytes,
      resolve: () => {
        if (settled) return;
        settled = true;
        cleanup();
        resolve();
      },
    };
    const onAbort = () => {
      if (settled) return;
      settled = true;
      cleanup();
      entry.waiters = entry.waiters.filter((w) => w !== waiter);
      reject(new DOMException('Aborted', 'AbortError'));
    };
    const maxWaitTimer = setTimeout(() => {
      if (settled) return;
      settled = true;
      if (signal) signal.removeEventListener('abort', onAbort);
      entry.waiters = entry.waiters.filter((w) => w !== waiter);
      resolve();
    }, 5_000);
    if (signal) {
      signal.addEventListener('abort', onAbort, { once: true });
    }
    entry.waiters.push(waiter);
  });
}

function prewarmDashInitialStreams(dashXml: string, userAgent?: string | null) {
  if (!DIRECT_VIDEO_PROXY) return;
  try {
    const reps: Array<{
      attrs: string;
      baseUrl: string;
      bandwidth: number;
      codecs: string;
    }> = [];
    const repRe = /<Representation\b([^>]*)>([\s\S]*?)<\/Representation>/g;
    let m: RegExpExecArray | null;
    while ((m = repRe.exec(dashXml)) !== null) {
      const attrs = m[1];
      const inner = m[2];
      const baseMatch = /<BaseURL>([^<]+)<\/BaseURL>/.exec(inner);
      if (!baseMatch) continue;
      const baseUrl = baseMatch[1].replace(/&amp;/g, '&');
      const bwMatch = /\bbandwidth="(\d+)"/.exec(attrs);
      const codecsMatch = /\bcodecs="([^"]+)"/.exec(attrs);
      reps.push({
        attrs,
        baseUrl,
        bandwidth: bwMatch ? parseInt(bwMatch[1], 10) : 0,
        codecs: codecsMatch ? codecsMatch[1] : '',
      });
    }
    if (reps.length === 0) return;

    const audio140 = reps.filter((r) => /[?&]itag=140(?:&|$)/.test(r.baseUrl));
    const audioAny = reps.filter(
      (r) =>
        /[?&]itag=(140|251|250|249)(?:&|$)/.test(r.baseUrl) ||
        /[?&]mime=audio/i.test(r.baseUrl)
    );
    const audioPool = audio140.length > 0 ? audio140 : audioAny;
    const chosenAudio =
      audioPool.find(
        (r) =>
          /acont(?:=|%3D)original/i.test(r.baseUrl) &&
          !/drc(?:=|%3D)1/i.test(r.baseUrl)
      ) ||
      audioPool.find((r) => /acont(?:=|%3D)original/i.test(r.baseUrl)) ||
      audioPool.find((r) => !/acont(?:=|%3D)dubbed/i.test(r.baseUrl)) ||
      audioPool[0];

    if (chosenAudio) {
      const u = new URL(chosenAudio.baseUrl, 'http://companion.internal');
      startStreamPrefix(u.searchParams, AUDIO_PREFIX_BYTES);
    }

    const ua = userAgent || '';
    const isOldSafariOrIos =
      /\bVersion\/(1[0-6]|[0-9])\./i.test(ua) || /\bOS (1[0-6]|[0-9])_/i.test(ua);
    const isAndroidOrExo = /\b(ExoPlayer|Dalvik|AndroidTV|OkHttp)/i.test(ua);
    const isFirefox = /\bFirefox\//i.test(ua);
    const preferAv1 = !isOldSafariOrIos && !isAndroidOrExo && !isFirefox;

    const videoReps = reps.filter(
      (r) =>
        r.bandwidth > 0 &&
        !/[?&]itag=(140|251|250|249)(?:&|$)/.test(r.baseUrl) &&
        !/[?&]mime=audio/i.test(r.baseUrl)
    );
    if (videoReps.length === 0) return;

    const preferredCodecReps = videoReps.filter((r) =>
      preferAv1 ? /av01/i.test(r.codecs) : /avc1/i.test(r.codecs)
    );

    const pickByCap = (list: typeof videoReps) => {
      if (list.length === 0) return undefined;
      const underCap = list
        .filter((r) => r.bandwidth <= STARTUP_PREWARM_MAX_BPS)
        .sort((a, b) => b.bandwidth - a.bandwidth);
      if (underCap.length > 0) return underCap[0];
      return [...list].sort((a, b) => a.bandwidth - b.bandwidth)[0];
    };

    const chosenVideo = pickByCap(preferredCodecReps) || pickByCap(videoReps);
    if (chosenVideo) {
      const u = new URL(chosenVideo.baseUrl, 'http://companion.internal');
      startStreamPrefix(u.searchParams, VIDEO_PREFIX_BYTES);
    }
  } catch {}
}

async function handleDirectVideoPlayback(
  req: NextRequest,
  overrideParams?: URLSearchParams
): Promise<NextResponse | null> {
  if (req.method !== 'GET' && req.method !== 'HEAD') return null;
  const params = overrideParams || req.nextUrl.searchParams;
  if (params.get('enc') === 'true' || !params.get('host')) return null;

  const rangeHeader = req.headers.get('range');
  const requestBytes = rangeHeader ? rangeHeader.replace(/^bytes=/i, '').trim() : params.get('range');
  const [firstStr, lastStr] = (requestBytes || '').split('-');
  const start = firstStr ? parseInt(firstStr, 10) : NaN;
  const end = lastStr ? parseInt(lastStr, 10) : NaN;

  const id = params.get('id') || '';
  const itag = params.get('itag') || '';
  const clen = params.get('clen') || '*';
  const isAudio =
    itag === '140' ||
    itag === '251' ||
    itag === '250' ||
    itag === '249' ||
    (params.get('mime') || '').startsWith('audio/');
  const clenNum = parseInt(params.get('clen') || '0', 10);
  const durNum = parseFloat(params.get('dur') || '0');
  const estBps = clenNum > 0 && durNum > 0 ? (clenNum * 8) / durNum : 0;
  const isHighBitrateVideo =
    !isAudio && (durNum > 0 ? estBps > 3_500_000 : clenNum > 60_000_000);
  const prefixBytes = isAudio
    ? AUDIO_PREFIX_BYTES
    : isHighBitrateVideo
      ? HIGH_BITRATE_INIT_PREFIX_BYTES
      : VIDEO_PREFIX_BYTES;
  const cacheKey = buildStreamCacheKey(params);

  if (req.headers.get('x-kv-prewarm') === '1') {
    if (id && itag) {
      startStreamPrefix(params, prefixBytes);
    }
    return new NextResponse(null, {
      status: 204,
      headers: { 'x-kv-stream': 'PREWARM' },
    });
  }

  // 1. Coalesce initial SegmentBase Init + sidx Index + first segment into one streaming prefix fetch
  const isBoundedPrefix =
    !isNaN(start) && !isNaN(end) && start >= 0 && end >= start && end < prefixBytes;
  const isOpenStartRange = !!rangeHeader && start === 0 && isNaN(end);

  if (req.method === 'GET' && id && itag && (isBoundedPrefix || isOpenStartRange)) {
    let entry = getPrefixCache(cacheKey);
    if (!entry && start === 0 && (isOpenStartRange || end <= 32_768)) {
      entry = startStreamPrefix(params, prefixBytes);
    }
    if (entry && !entry.failed) {
      const waitTarget = isOpenStartRange ? Math.min(prefixBytes, 65_536) : end + 1;
      await waitForPrefixBytes(entry, waitTarget, req.signal);
      if (isBoundedPrefix && !entry.failed && end < entry.loaded) {
        const slice = entry.buf.slice(start, end + 1);
        const totalLen = entry.clen || clen || '*';
        return new NextResponse(slice.buffer, {
          status: 206,
          headers: {
            'content-type': entry.contentType,
            'content-length': String(slice.byteLength),
            'content-range': `bytes ${start}-${start + slice.byteLength - 1}/${totalLen}`,
            'accept-ranges': 'bytes',
            'Access-Control-Allow-Origin': '*',
            'x-kv-stream': 'PREFIX-HIT',
          },
        });
      }
      if (isOpenStartRange && !entry.failed && entry.loaded > 0) {
        const totalLen = entry.clen || (clen !== '*' ? clen : '');
        if (/^\d+$/.test(totalLen) && Number(totalLen) >= entry.loaded) {
          const slice = entry.buf.slice(0, entry.loaded);
          return new NextResponse(slice.buffer, {
            status: 206,
            headers: {
              'content-type': entry.contentType,
              'content-length': String(slice.byteLength),
              'content-range': `bytes 0-${entry.loaded - 1}/${totalLen}`,
              'accept-ranges': 'bytes',
              'Access-Control-Allow-Origin': '*',
              'x-kv-stream': 'PREFIX-HIT',
            },
          });
        }
      }
    }
  }

  // 2. Direct single-hop upstream fetch over WARP (GET-first with POST fallback)
  const fetched = await fetchDirectGooglevideoRange(
    params,
    requestBytes || null,
    req.signal
  );
  if (!fetched) return null;
  const { res: upstreamRes, method: upstreamMethod } = fetched;

  const contentType =
    upstreamRes.headers.get('content-type') ||
    params.get('mime') ||
    (isAudio ? 'audio/mp4' : 'video/mp4');
  const upstreamLen = upstreamRes.headers.get('content-length') || '';

  const responseHeaders = new Headers();
  responseHeaders.set('content-type', contentType);
  responseHeaders.set('accept-ranges', 'bytes');
  responseHeaders.set('Access-Control-Allow-Origin', '*');
  responseHeaders.set('Access-Control-Allow-Methods', 'GET, POST, DELETE, OPTIONS, HEAD');
  responseHeaders.set('Access-Control-Allow-Headers', '*');
  responseHeaders.set('x-kv-stream', `DIRECT-${upstreamMethod}`);
  if (upstreamLen) {
    responseHeaders.set('content-length', upstreamLen);
  }

  let status = upstreamRes.status;
  if (requestBytes && status === 200) {
    if (!isNaN(start) && !isNaN(end)) {
      status = 206;
      responseHeaders.set('content-range', `bytes ${start}-${end}/${clen || '*'}`);
    } else if (!isNaN(start) && upstreamLen) {
      const total = start + parseInt(upstreamLen, 10);
      if (start > 0) status = 206;
      responseHeaders.set('content-range', `bytes ${start}-${total - 1}/${clen !== '*' ? clen : total}`);
    }
  } else {
    const cr = upstreamRes.headers.get('content-range');
    if (cr) responseHeaders.set('content-range', cr);
  }

  if (req.method === 'HEAD') {
    upstreamRes.body?.cancel().catch(() => {});
    return new NextResponse(null, { status, headers: responseHeaders });
  }

  return new NextResponse(upstreamRes.body, {
    status,
    headers: responseHeaders,
  });
}

function getCacheTtls(subPath: string): { freshMs: number; staleMs: number } | null {
  if (
    subPath.startsWith('/api/v1/trending') ||
    subPath.startsWith('/api/v1/popular') ||
    subPath.startsWith('/api/v1/search') ||
    subPath.startsWith('/api/v1/channels') ||
    subPath.startsWith('/api/v1/comments') ||
    subPath.startsWith('/api/v1/playlists') ||
    subPath.startsWith('/api/v1/mixes')
  ) {
    return { freshMs: 3 * 60 * 1000, staleMs: 30 * 60 * 1000 };
  }
  if (subPath === '/api/v1/videos' || subPath.startsWith('/api/v1/videos/')) {
    return { freshMs: 5 * 60 * 1000, staleMs: 20 * 60 * 1000 };
  }
  if (subPath.startsWith('/api/manifest/dash/')) {
    return { freshMs: 2 * 60 * 1000, staleMs: 5 * 60 * 1000 };
  }
  return null;
}

function setServerCache(key: string, entry: CachedApiResponse) {
  if (SERVER_API_CACHE.has(key)) {
    SERVER_API_CACHE.delete(key);
  }
  SERVER_API_CACHE.set(key, entry);
  if (SERVER_API_CACHE.size > MAX_SERVER_CACHE_ENTRIES) {
    const oldestKey = SERVER_API_CACHE.keys().next().value;
    if (oldestKey) SERVER_API_CACHE.delete(oldestKey);
  }
}

let prewarmTriggered = false;
function triggerServerCachePrewarm(origin: string) {
  if (prewarmTriggered) return;
  prewarmTriggered = true;
  setTimeout(() => {
    const warmPaths = [
      '/api/invidious/api/v1/trending?region=VN',
      '/api/invidious/api/v1/search?q=nh%E1%BA%A1c+tr%E1%BA%BB+th%E1%BB%8Bnh+h%C3%A0nh+vi%E1%BB%87t+nam&page=1&type=video&region=VN&date=month&sort_by=upload_date',
      '/api/invidious/api/v1/search?q=nh%E1%BA%A1c+tr%E1%BA%BB+th%E1%BB%8Bnh+h%C3%A0nh+vi%E1%BB%87t+nam&page=1&type=video&region=VN&date=month&sort_by=view_count',
    ];
    for (const p of warmPaths) {
      fetch(`${origin}${p}`, {
        headers: { 'x-kv-prewarm': '1', Accept: 'application/json' },
      }).catch(() => {});
    }
  }, 300);
}

function isLoopback(urlStr?: string | null): boolean {
  if (!urlStr) return false;
  try {
    const u = new URL(urlStr);
    const host = u.hostname.toLowerCase().replace(/^\[|\]$/g, '');
    return (
      host === '127.0.0.1' ||
      host === 'localhost' ||
      host === '0.0.0.0' ||
      host === '::1'
    );
  } catch {
    return /^(https?:\/\/)?(127\.0\.0\.1|localhost|0\.0\.0\.0|\[::1\])(:\d+)?(\/|$)/i.test(urlStr);
  }
}

function isStaleDomain(urlStr?: string | null): boolean {
  if (!urlStr) return false;
  try {
    const u = new URL(urlStr.startsWith('http') ? urlStr : `https://${urlStr}`);
    const host = u.hostname.toLowerCase();
    return host === 'yt.khoavo.myds.me' || host === 'youtube.khoavo.myds.me';
  } catch {
    return /(^|\/\/)(yt|youtube)\.khoavo\.myds\.me(\/|:|$)/i.test(urlStr);
  }
}

function isFrontendHost(urlStr?: string | null, req?: NextRequest): boolean {
  if (!urlStr) return true;
  try {
    const u = new URL(urlStr.startsWith('http') ? urlStr : `https://${urlStr}`);
    const targetHost = u.hostname.toLowerCase();
    if (req) {
      const hostHeader = (
        req.headers.get('x-forwarded-host') ||
        req.headers.get('host') ||
        req.nextUrl.host ||
        ''
      )
        .toLowerCase()
        .split(',')[0]
        .trim()
        .split(':')[0];
      if (hostHeader && targetHost === hostHeader) return true;
      if (req.nextUrl.hostname && targetHost === req.nextUrl.hostname.toLowerCase()) return true;
    }
    if (targetHost.startsWith('ut.') || targetHost.startsWith('u.')) return true;
  } catch {
    return true;
  }
  return false;
}

function isValidCustomInstance(raw?: string | null, req?: NextRequest): boolean {
  if (!raw || !raw.trim()) return false;
  const trimmed = raw.trim();
  if (!/^https?:\/\//i.test(trimmed)) return false;
  if (isLoopback(trimmed)) return false;
  if (isStaleDomain(trimmed)) return false;
  if (isFrontendHost(trimmed, req)) return false;
  return true;
}

// ---- Thumbnail fast path ---------------------------------------------------
// Invidious proxies /vi/... through the same WARP tunnel as video traffic,
// which times out after ~5 s and returns an empty 200 — so poster images never
// loaded in the Android apps. i.ytimg.com / yt3.ggpht.com are reachable
// directly from the server, so serve them straight from there and cache.
type ThumbEntry = { body: Uint8Array; contentType: string; expires: number };
const THUMB_CACHE = new Map<string, ThumbEntry>();
const THUMB_INFLIGHT = new Map<string, Promise<ThumbEntry | null>>();
const THUMB_TTL_MS = 24 * 60 * 60 * 1000;
const THUMB_MAX_ENTRIES = 1500;
const THUMB_VIDEO_RE = /^\/vi(?:_webp)?\/([A-Za-z0-9_-]{6,15})\/([a-z0-9_]{3,24})\.(jpg|webp)$/;
const THUMB_GGPHT_RE = /^\/ggpht\/([A-Za-z0-9_\-=./]{3,300})$/;

function thumbUpstreamUrl(subPath: string): string | null {
  const v = THUMB_VIDEO_RE.exec(subPath);
  if (v) {
    const dir = subPath.startsWith('/vi_webp/') ? 'vi_webp' : 'vi';
    return `https://i.ytimg.com/${dir}/${v[1]}/${v[2]}.${v[3]}`;
  }
  const g = THUMB_GGPHT_RE.exec(subPath);
  if (g && !g[1].includes('..')) return `https://yt3.ggpht.com/${g[1]}`;
  return null;
}

async function fetchThumb(url: string): Promise<ThumbEntry | null> {
  const now = Date.now();
  const hit = THUMB_CACHE.get(url);
  if (hit && hit.expires > now) return hit;
  const running = THUMB_INFLIGHT.get(url);
  if (running) return running;
  const job = (async () => {
    // Direct first (fast); fall back to hqdefault when a size does not exist.
    const candidates = [url];
    const m = /\/(maxresdefault|sddefault|hq720)\.(jpg|webp)$/.exec(url);
    if (m) candidates.push(url.replace(m[0], `/hqdefault.${m[2]}`));
    for (const u of candidates) {
      try {
        const res = await fetch(u, {
          headers: { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36' },
          signal: AbortSignal.timeout(6000),
        });
        const ct = res.headers.get('content-type') || '';
        if (!res.ok || !ct.startsWith('image/')) continue;
        const body = new Uint8Array(await res.arrayBuffer());
        if (body.byteLength === 0) continue;
        const entry: ThumbEntry = { body, contentType: ct, expires: Date.now() + THUMB_TTL_MS };
        if (THUMB_CACHE.size >= THUMB_MAX_ENTRIES) {
          const first = THUMB_CACHE.keys().next().value;
          if (first) THUMB_CACHE.delete(first);
        }
        THUMB_CACHE.set(url, entry);
        return entry;
      } catch {
        // try next candidate
      }
    }
    return null;
  })().finally(() => THUMB_INFLIGHT.delete(url));
  THUMB_INFLIGHT.set(url, job);
  return job;
}

async function handleProxy(req: NextRequest, pathParts: string[]) {
  const subPath = '/' + (pathParts || []).join('/');
  const isApiV1 = subPath.startsWith('/api/v1/');
  const isAuthApi = subPath.startsWith('/api/v1/auth');
  const isVideosApi = subPath === '/api/v1/videos' || subPath.startsWith('/api/v1/videos/');
  const isSearchApi = subPath === '/api/v1/search';
  const isSuggestionsApi = subPath === '/api/v1/search/suggestions';

  if (!req.headers.get('x-kv-prewarm') && !req.headers.get('x-kv-bg-revalidate')) {
    triggerServerCachePrewarm(req.nextUrl.origin);
  }

  const isDirectCompanionStream =
    subPath === '/companion' ||
    subPath.startsWith('/companion/') ||
    /^\/videoplayback(\/|$)/.test(subPath);
  const isManifestOrLatestVersion =
    subPath.startsWith('/api/manifest/') || /^\/latest_version(\/|$)/.test(subPath);
  const isStreamOrMediaPath =
    /^\/(videoplayback|latest_version)(\/|$)/.test(subPath) ||
    /^\/companion\/(videoplayback|latest_version)(\/|$)/.test(subPath);
  const isMediaOrManifestRoute = isDirectCompanionStream || isManifestOrLatestVersion;

  // Thumbnail fast path (direct to YouTube's image CDN, cached 24 h).
  if (req.method === 'GET' || req.method === 'HEAD') {
    const thumbUrl = thumbUpstreamUrl(subPath);
    if (thumbUrl) {
      const entry = await fetchThumb(thumbUrl);
      if (entry) {
        return new NextResponse(req.method === 'HEAD' ? null : (entry.body as unknown as BodyInit), {
          status: 200,
          headers: {
            'content-type': entry.contentType,
            'content-length': String(entry.body.byteLength),
            'Access-Control-Allow-Origin': '*',
            'Cache-Control': 'public, max-age=86400, stale-while-revalidate=604800, immutable',
          },
        });
      }
      // else: fall through to the Invidious proxy path
    }
  }

  // Fast path: single direct POST to googlevideo (cached 302 edge + coalesced init/sidx/segment-1 prefix)
  if (
    DIRECT_VIDEO_PROXY &&
    /^\/(companion\/)?videoplayback\/?$/.test(subPath) &&
    (req.method === 'GET' || req.method === 'HEAD')
  ) {
    try {
      const fast = await handleDirectVideoPlayback(req);
      if (fast) return fast;
    } catch (e) {
      if (req.signal.aborted) return new NextResponse(null, { status: 499 });
      // fall through to Companion proxy path
    }
  }

  // Fast path: resolve latest_version via standalone Innertube engine + stream directly from googlevideo
  if (
    /^\/(companion\/)?latest_version\/?$/.test(subPath) &&
    (req.method === 'GET' || req.method === 'HEAD')
  ) {
    const vid = req.nextUrl.searchParams.get('id') || '';
    const itag = req.nextUrl.searchParams.get('itag') || '18';
    if (vid) {
      try {
        const resolvedParams = await resolveLatestVersionParamsLocal(vid, itag);
        if (resolvedParams) {
          const fast = await handleDirectVideoPlayback(req, resolvedParams);
          if (fast) return fast;
        }
      } catch {
        if (req.signal.aborted) return new NextResponse(null, { status: 499 });
      }
      return NextResponse.json({ error: `Could not resolve stream for ${vid}` }, { status: 502 });
    }
  }

  const customInstance = req.headers.get('x-invidious-instance');
  const validCustomInstance = isValidCustomInstance(customInstance, req)
    ? customInstance!.trim().replace(/\/+$/, '')
    : null;

  // Standalone Innertube Engine (v5.0) — handles all endpoints directly when no custom Invidious instance is requested
  if (!validCustomInstance) {
    const sp = req.nextUrl.searchParams;
    const region = (sp.get('region') || 'VN').trim().toUpperCase();
    const hl = sp.get('hl') || (region === 'VN' ? 'vi' : 'en');
    const forceFresh = sp.get('fresh') === '1';
    const corsJson = (payload: unknown, status = 200) =>
      NextResponse.json(payload, {
        status,
        headers: {
          'Access-Control-Allow-Origin': '*',
          'Cache-Control': status === 200 ? 'private, max-age=15' : 'no-store',
          'x-kv-source': 'innertube-v5',
        },
      });

    try {
      if (subPath === '/api/v1/stats') {
        return corsJson(getStatsInvidious());
      }

      if (subPath.startsWith('/api/manifest/dash/id/')) {
        const vid = decodeURIComponent(subPath.slice('/api/manifest/dash/id/'.length).replace(/\.mpd$/i, '').split('/')[0]);
        const xml = await buildDashManifest(vid);
        if (!xml) {
          return corsJson({ error: `No DASH formats available for ${vid}` }, 404);
        }
        prewarmDashInitialStreams(xml, req.headers.get('user-agent'));
        return new NextResponse(req.method === 'HEAD' ? null : xml, {
          status: 200,
          headers: {
            'content-type': 'application/dash+xml',
            'Access-Control-Allow-Origin': '*',
            'Cache-Control': 'private, max-age=60',
            'x-kv-source': 'innertube-v5',
          },
        });
      }

      if (subPath.startsWith('/api/v1/videos/')) {
        const vid = decodeURIComponent(subPath.slice('/api/v1/videos/'.length).split('/')[0]);
        const data = await getVideoInvidious(vid, region, hl, forceFresh);
        const clean = { ...data };
        if (Array.isArray(clean.captions)) {
          clean.captions = clean.captions.map((c: any) => {
            const { _baseUrl, ...rest } = c;
            return rest;
          });
        }
        return corsJson(clean);
      }

      if (subPath === '/api/v1/trending') {
        return corsJson(await getTrendingInvidious(region, sp.get('type') || '', hl));
      }

      if (subPath === '/api/v1/popular') {
        return corsJson(await getPopularInvidious(region));
      }

      if (subPath === '/api/v1/search/suggestions') {
        const q = (sp.get('q') || '').trim();
        const gl = region === 'GLOBAL' || region.length !== 2 ? 'US' : region;
        return corsJson(q ? await fetchInnertubeSuggestions(q, hl, gl) : { query: '', suggestions: [] });
      }

      if (subPath === '/api/v1/search') {
        const q = (sp.get('q') || '').trim();
        if (!q) return corsJson([]);
        const page = parseInt(sp.get('page') || '1', 10) || 1;
        const items = await searchInnertube({
          q,
          page,
          sort_by: sp.get('sort_by') || undefined,
          date: sp.get('date') || undefined,
          duration: sp.get('duration') || undefined,
          type: sp.get('type') || undefined,
          features: sp.get('features') || undefined,
          region,
          hl,
        });
        return corsJson(items);
      }

      if (subPath.startsWith('/api/v1/channels/')) {
        const rest = subPath.slice('/api/v1/channels/'.length).split('/').filter(Boolean);
        const cid = decodeURIComponent(rest[0] || '');
        const tab = rest[1] || '';
        if (!tab) return corsJson(await getChannelInvidious(cid, hl));
        return corsJson(await getChannelTabInvidious(cid, tab));
      }

      if (subPath.startsWith('/api/v1/comments/')) {
        const vid = decodeURIComponent(subPath.slice('/api/v1/comments/'.length).split('/')[0]);
        return corsJson(await getCommentsInvidious(vid));
      }

      if (subPath.startsWith('/api/v1/playlists/')) {
        const pid = decodeURIComponent(subPath.slice('/api/v1/playlists/'.length).split('/')[0]);
        return corsJson(await getPlaylistInvidious(pid));
      }

      if (subPath.startsWith('/api/v1/mixes/')) {
        const rdid = decodeURIComponent(subPath.slice('/api/v1/mixes/'.length).split('/')[0]);
        return corsJson(await getMixInvidious(rdid));
      }

      if (subPath.startsWith('/api/v1/captions/')) {
        const vid = decodeURIComponent(subPath.slice('/api/v1/captions/'.length).split('/')[0]);
        const vtt = await getCaptionWebVtt(vid, sp.get('lang') || undefined, sp.get('label') || undefined);
        if (!vtt) return new NextResponse('', { status: 404 });
        return new NextResponse(vtt, {
          status: 200,
          headers: {
            'content-type': 'text/vtt; charset=utf-8',
            'Access-Control-Allow-Origin': '*',
            'Cache-Control': 'private, max-age=300',
          },
        });
      }

      if (subPath === '/api/v1/auth/subscriptions') {
        return corsJson(await getAuthSubscriptionsInvidious());
      }
      if (subPath === '/api/v1/auth/feed' || subPath === '/api/v1/auth/feed/unseen') {
        return corsJson(await getAuthFeedInvidious());
      }
      if (subPath === '/api/v1/auth/history') {
        return corsJson(await getAuthHistoryInvidious());
      }
      if (subPath === '/api/v1/auth/notifications') {
        return corsJson([]);
      }
      if (subPath === '/api/v1/auth/playlists') {
        return corsJson([]);
      }
      if (isAuthApi) {
        return corsJson({ ok: true });
      }
    } catch (err: any) {
      return corsJson({ error: err?.message || 'Innertube error' }, 502);
    }
  }

  const cacheTtls =
    req.method === 'GET' && !isAuthApi && !isStreamOrMediaPath && !req.headers.get('range')
      ? getCacheTtls(subPath)
      : null;
  const forceFresh = req.nextUrl.searchParams.get('fresh') === '1';
  const cacheParams = new URLSearchParams(req.nextUrl.searchParams);
  cacheParams.delete('fresh');
  const cacheKey = cacheTtls
    ? `${validCustomInstance || 'default'}:${subPath}?${cacheParams.toString()}`
    : null;
  const isBgRevalidate = req.headers.get('x-kv-bg-revalidate') === '1';

  if (cacheKey && !isBgRevalidate && !forceFresh) {
    const cached = SERVER_API_CACHE.get(cacheKey);
    const now = Date.now();
    if (cached && now < cached.staleUntil) {
      if (subPath.startsWith('/api/manifest/dash/')) {
        prewarmDashInitialStreams(
          new TextDecoder().decode(cached.body),
          req.headers.get('user-agent')
        );
      }
      if (now >= cached.freshUntil && !SERVER_BG_REFRESHING.has(cacheKey)) {
        SERVER_BG_REFRESHING.add(cacheKey);
        fetch(req.url, {
          headers: {
            'x-kv-bg-revalidate': '1',
            ...(validCustomInstance ? { 'x-invidious-instance': validCustomInstance } : {}),
          },
        })
          .catch(() => {})
          .finally(() => {
            SERVER_BG_REFRESHING.delete(cacheKey);
          });
      }
      return new NextResponse(cached.body, {
        status: cached.status,
        headers: {
          'content-type': cached.contentType,
          'Access-Control-Allow-Origin': '*',
          'Cache-Control': 'public, max-age=30, stale-while-revalidate=300',
          'x-kv-cache': now < cached.freshUntil ? 'HIT' : 'STALE',
        },
      });
    }

    const inflight = SERVER_INFLIGHT.get(cacheKey);
    if (inflight) {
      try {
        const shared = await inflight;
        if (shared) {
          return new NextResponse(shared.body, {
            status: shared.status,
            headers: {
              'content-type': shared.contentType,
              'Access-Control-Allow-Origin': '*',
              'Cache-Control': 'public, max-age=30, stale-while-revalidate=300',
              'x-kv-cache': 'COALESCED',
            },
          });
        }
      } catch {}
    }
  }

  let resolveInflight: ((val: CachedApiResponse | null) => void) | null = null;
  if (cacheKey && !SERVER_INFLIGHT.has(cacheKey)) {
    const p = new Promise<CachedApiResponse | null>((resolve) => {
      resolveInflight = resolve;
    });
    SERVER_INFLIGHT.set(cacheKey, p);
  }
  const finishInflight = (val: CachedApiResponse | null) => {
    if (cacheKey && resolveInflight) {
      SERVER_INFLIGHT.delete(cacheKey);
      resolveInflight(val);
      resolveInflight = null;
    }
  };

  const respondWithFallbackJson = (
    payload: unknown,
    shouldCache: boolean,
    reason?: string
  ): NextResponse => {
    const encoded = new TextEncoder().encode(JSON.stringify(payload));
    const buf = encoded.buffer.slice(encoded.byteOffset, encoded.byteOffset + encoded.byteLength);
    if (shouldCache && cacheKey && cacheTtls && buf.byteLength > 0) {
      const now = Date.now();
      const entry: CachedApiResponse = {
        body: buf,
        status: 200,
        contentType: 'application/json',
        freshUntil: now + cacheTtls.freshMs,
        staleUntil: now + cacheTtls.staleMs,
      };
      setServerCache(cacheKey, entry);
      finishInflight(entry);
    } else {
      finishInflight(null);
    }
    return new NextResponse(buf, {
      status: 200,
      headers: {
        'content-type': 'application/json',
        'Access-Control-Allow-Origin': '*',
        'Cache-Control': 'public, max-age=30, stale-while-revalidate=300',
        'x-kv-source': 'innertube-fallback',
        ...(reason ? { 'x-kv-fallback-reason': reason } : {}),
      },
    });
  };

  const trySearchFallback = async (reason: string): Promise<NextResponse | null> => {
    try {
      const sp = req.nextUrl.searchParams;
      const q = (sp.get('q') || '').trim();
      if (!q) return null;
      const page = parseInt(sp.get('page') || '1', 10) || 1;
      const items = await searchInnertube({
        q,
        page,
        sort_by: sp.get('sort_by') || undefined,
        date: sp.get('date') || undefined,
        duration: sp.get('duration') || undefined,
        type: sp.get('type') || undefined,
        features: sp.get('features') || undefined,
        region: sp.get('region') || undefined,
        hl: sp.get('hl') || undefined,
      });
      if (!Array.isArray(items) || (items.length === 0 && page === 1)) return null;
      return respondWithFallbackJson(items, items.length > 0, reason);
    } catch {
      return null;
    }
  };

  const trySuggestionsFallback = async (): Promise<NextResponse | null> => {
    try {
      const sp = req.nextUrl.searchParams;
      const q = (sp.get('q') || '').trim();
      if (!q) return null;
      const region = (sp.get('region') || 'VN').trim().toUpperCase();
      const gl = region === 'GLOBAL' || region.length !== 2 ? 'US' : region;
      const hl = sp.get('hl') || (gl === 'VN' ? 'vi' : 'en');
      const data = await fetchInnertubeSuggestions(q, hl, gl);
      return respondWithFallbackJson(data, data.suggestions.length > 0);
    } catch {
      return null;
    }
  };

  if (
    req.method === 'GET' &&
    isSearchApi &&
    !validCustomInstance &&
    Date.now() < invidiousSearchDegradedUntil
  ) {
    const fastFallback = await trySearchFallback('degraded-cooldown');
    if (fastFallback) return fastFallback;
  }

  const companionRoot = getCompanionRoot(process.env.COMPANION_URL);

  const configuredInvidiousEnv =
    process.env.INVIDIOUS_URL &&
    !isStaleDomain(process.env.INVIDIOUS_URL) &&
    !isFrontendHost(process.env.INVIDIOUS_URL, req)
      ? process.env.INVIDIOUS_URL.trim().replace(/\/+$/, '')
      : null;

  const rawCandidates: ProxyCandidate[] = [];

  const buildLocalInvidiousCandidates = (): ProxyCandidate[] => {
    const list: ProxyCandidate[] = [];
    if (validCustomInstance) {
      list.push({ baseUrl: validCustomInstance, kind: 'invidious' });
    }
    if (configuredInvidiousEnv) {
      list.push({ baseUrl: configuredInvidiousEnv, kind: 'invidious' });
    }
    list.push({ baseUrl: 'http://invidious:3000', kind: 'invidious' });
    list.push({ baseUrl: 'http://kvtube-invidious:3000', kind: 'invidious' });
    if (
      process.env.NEXT_PUBLIC_INVIDIOUS_URL &&
      !isStaleDomain(process.env.NEXT_PUBLIC_INVIDIOUS_URL) &&
      !isFrontendHost(process.env.NEXT_PUBLIC_INVIDIOUS_URL, req) &&
      !isLoopback(process.env.NEXT_PUBLIC_INVIDIOUS_URL)
    ) {
      list.push({
        baseUrl: process.env.NEXT_PUBLIC_INVIDIOUS_URL.trim().replace(/\/+$/, ''),
        kind: 'invidious',
      });
    }
    if (!configuredInvidiousEnv) {
      list.push({ baseUrl: 'http://127.0.0.1:7601', kind: 'invidious' });
    }
    return list;
  };

  if (isDirectCompanionStream) {
    // Attempt companionRoot once — never loop multiple times against Companion or fall back to Invidious/public
    rawCandidates.push({ baseUrl: companionRoot, kind: 'companion' });
  } else if (isManifestOrLatestVersion) {
    // Attempt companionRoot once first; allow a single primary Invidious fallback only if Companion 404s
    rawCandidates.push({ baseUrl: companionRoot, kind: 'companion' });
    const primaryInvidious = buildLocalInvidiousCandidates()[0];
    if (primaryInvidious) {
      rawCandidates.push(primaryInvidious);
    }
  } else {
    rawCandidates.push(...buildLocalInvidiousCandidates());

    // Never fall back to public Invidious instances on /api/v1/videos/*, auth routes,
    // media/manifest routes, or when a local INVIDIOUS_URL is configured.
    if (!isAuthApi && !isVideosApi && !isMediaOrManifestRoute && !configuredInvidiousEnv) {
      for (const pub of PUBLIC_FALLBACK_INSTANCES) {
        rawCandidates.push({ baseUrl: pub, kind: 'public' });
      }
    }
  }

  // Deduplicate candidates preserving priority order
  const seenCandidateKeys = new Set<string>();
  const uniqueCandidates: ProxyCandidate[] = [];
  for (const c of rawCandidates) {
    if (!c.baseUrl) continue;
    const key = `${c.kind}:${c.baseUrl}`;
    if (!seenCandidateKeys.has(key)) {
      seenCandidateKeys.add(key);
      uniqueCandidates.push(c);
    }
  }

  const headers: Record<string, string> = {
    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) KV-Tube',
    'Accept-Language': req.headers.get('accept-language') || 'vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7',
  };

  const range = req.headers.get('range');
  if (range) headers['Range'] = range;

  // Prevent upstream gzip compression on Range / media stream requests so Content-Length and Content-Range stay exact
  if (range || isStreamOrMediaPath || isMediaOrManifestRoute) {
    headers['Accept-Encoding'] = 'identity';
  }

  const accept = req.headers.get('accept');
  if (accept) headers['Accept'] = accept;

  const authHeader = req.headers.get('authorization');
  if (authHeader) {
    headers['Authorization'] = authHeader;
  }

  const customCookie = req.headers.get('x-invidious-cookie');
  const customToken = req.headers.get('x-invidious-token');
  const defaultToken = process.env.INVIDIOUS_TOKEN || process.env.NEXT_PUBLIC_INVIDIOUS_TOKEN;

  if (customCookie) {
    headers['Cookie'] = customCookie;
  } else if (customToken) {
    const t = customToken.trim();
    if (tokenWantsBearer(t)) {
      headers['Authorization'] = `Bearer ${t}`;
    } else {
      headers['Cookie'] = `SID=${t}`;
    }
  } else if (defaultToken) {
    const t = defaultToken.trim();
    if (tokenWantsBearer(t)) {
      headers['Authorization'] = `Bearer ${t}`;
    } else {
      headers['Cookie'] = `SID=${t}`;
    }
  }

  let body: BodyInit | undefined = undefined;
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    try {
      body = await req.arrayBuffer();
      const contentType = req.headers.get('content-type');
      if (contentType) headers['Content-Type'] = contentType;
    } catch {}
  }

  // Response-header-only timeout: 20_000ms for streams/manifests, 15_000ms for /api/v1/videos/, 3_500ms for search, 8_000ms for other API calls
  const headerTimeoutMs =
    isMediaOrManifestRoute || !!range
      ? 20_000
      : isVideosApi
        ? 15_000
        : isSearchApi || isSuggestionsApi
          ? 3_500
          : 8_000;

  let lastError: any = null;
  let firstHttpError: Error | null = null;
  let primaryErrorStatus: number | null = null;

  for (const candidate of uniqueCandidates) {
    if (req.signal.aborted) {
      break;
    }

    const instance = candidate.baseUrl;
    try {
      const effectivePath =
        candidate.kind === 'companion' && subPath !== '/companion' && !subPath.startsWith('/companion/')
          ? `/companion${subPath.startsWith('/') ? subPath : `/${subPath}`}`
          : candidate.kind === 'invidious' && subPath.startsWith('/companion/')
            ? subPath.replace(/^\/companion/, '') || '/'
            : subPath;

      const targetUrl = new URL(effectivePath, instance);
      req.nextUrl.searchParams.forEach((val, key) => {
        if (key !== 'fresh') targetUrl.searchParams.set(key, val);
      });

      if (
        (candidate.kind === 'companion' || candidate.kind === 'invidious') &&
        shouldInjectLocalParam(effectivePath)
      ) {
        targetUrl.searchParams.set('local', 'true');
      }

      const attemptHeaders: Record<string, string> = { ...headers };
      if (!isAuthApi && (candidate.kind === 'public' || candidate.kind === 'companion')) {
        delete attemptHeaders['Authorization'];
        delete attemptHeaders['Cookie'];
      }

      const candidateTimeoutMs = candidate.kind === 'public' ? 3_000 : headerTimeoutMs;
      const res = await fetchWithCompanionRedirects(targetUrl.toString(), {
        method: req.method,
        headers: attemptHeaders,
        body,
        headerTimeoutMs: candidateTimeoutMs,
        maxRedirects: 4,
        clientSignal: req.signal,
        companionRoot,
      });

      const upstreamContentType = (res.headers.get('content-type') || '').toLowerCase();
      const isHtmlResponse = upstreamContentType.includes('text/html');
      const isExpectedJsonApi =
        (isApiV1 && !subPath.startsWith('/api/v1/captions') && req.method === 'GET') ||
        upstreamContentType.includes('application/json');
      const isEmptyMediaOrManifest =
        isMediaOrManifestRoute &&
        req.method !== 'HEAD' &&
        res.headers.get('content-length') === '0';
      const isEmptyApiJsonHeader =
        isExpectedJsonApi &&
        req.method !== 'HEAD' &&
        res.status === 200 &&
        res.headers.get('content-length') === '0';

      if (isAuthApi) {
        if (res.status >= 500 || isHtmlResponse || isEmptyApiJsonHeader) {
          res.body?.cancel().catch(() => {});
          lastError = new Error(
            isEmptyApiJsonHeader
              ? `Instance ${instance} returned empty 200 OK response for ${subPath}`
              : `Instance ${instance} returned status ${res.status}`
          );
          if (!firstHttpError) firstHttpError = lastError;
          continue;
        }
      } else {
        let isUpstreamFailure =
          res.status >= 500 ||
          res.status === 401 ||
          res.status === 403 ||
          res.status === 404 ||
          res.status === 429 ||
          (res.status === 400 && (isSearchApi || isSuggestionsApi)) ||
          ((isApiV1 || isMediaOrManifestRoute) && isHtmlResponse) ||
          isEmptyMediaOrManifest ||
          isEmptyApiJsonHeader;

        let inspected400Buf: ArrayBuffer | null = null;
        let inspected400Error: string | null = null;
        if (
          !isUpstreamFailure &&
          res.status === 400 &&
          isApiV1 &&
          upstreamContentType.includes('application/json')
        ) {
          try {
            inspected400Buf = await res.arrayBuffer();
            const parsed = JSON.parse(new TextDecoder().decode(inspected400Buf));
            const errText = `${parsed?.error || ''} ${parsed?.errorBacktrace || ''}`;
            if (/DB::PoolTimeout|Could not check out a connection/i.test(errText)) {
              isUpstreamFailure = true;
              inspected400Error = parsed?.error || 'DB::PoolTimeout';
            }
          } catch {}
        }

        if (isUpstreamFailure) {
          let detail = isEmptyApiJsonHeader
            ? `Instance ${instance} returned empty 200 OK response (content-length: 0) for ${subPath}`
            : inspected400Error
              ? `Instance ${instance} returned status ${res.status}: ${inspected400Error}`
              : `Instance ${instance} returned status ${res.status}`;
          if (!isEmptyApiJsonHeader && !inspected400Buf && upstreamContentType.includes('application/json')) {
            try {
              const errJson = await res.json();
              if (errJson?.error) detail = `${detail}: ${errJson.error}`;
              if (!primaryErrorStatus && res.status === 404) primaryErrorStatus = 404;
            } catch {}
          } else if (!inspected400Buf) {
            res.body?.cancel().catch(() => {});
          }
          lastError = new Error(detail);
          if (!firstHttpError) firstHttpError = lastError;

          // If Companion returned a non-404 error on a manifest/latest_version route, do not retry Invidious
          if (isManifestOrLatestVersion && candidate.kind === 'companion' && res.status !== 404) {
            break;
          }
          continue;
        }

        if (inspected400Buf) {
          finishInflight(null);
          return new NextResponse(inspected400Buf, {
            status: res.status,
            headers: {
              'content-type': res.headers.get('content-type') || 'application/json',
              'Access-Control-Allow-Origin': '*',
              'Cache-Control': 'private, no-cache',
            },
          });
        }
      }

      const isMedia =
        isStreamOrMediaPath ||
        upstreamContentType.startsWith('video/') ||
        upstreamContentType.startsWith('audio/') ||
        upstreamContentType.startsWith('application/octet-stream') ||
        res.status === 206 ||
        !!range;

      const responseHeaders = new Headers();
      const headersToForward = [
        'content-type',
        'content-range',
        'accept-ranges',
        'location',
      ];
      headersToForward.forEach((h) => {
        const val = res.headers.get(h);
        if (val) responseHeaders.set(h, val);
      });

      responseHeaders.set('Access-Control-Allow-Origin', '*');
      responseHeaders.set('Access-Control-Allow-Methods', 'GET, POST, DELETE, OPTIONS, HEAD');
      responseHeaders.set('Access-Control-Allow-Headers', '*');

      const contentEncoding = (res.headers.get('content-encoding') || '').toLowerCase();
      const hasIdentityLength = !contentEncoding || contentEncoding === 'identity';

      if (req.method === 'HEAD') {
        const len = res.headers.get('content-length');
        if (len && hasIdentityLength) responseHeaders.set('content-length', len);
        return new NextResponse(null, {
          status: res.status,
          headers: responseHeaders,
        });
      }

      // Media streams must be streamed through untouched (range support, 206 Partial Content, low memory).
      if (isMedia) {
        const len = res.headers.get('content-length');
        if (len && hasIdentityLength) responseHeaders.set('content-length', len);
        return new NextResponse(res.body, {
          status: res.status,
          headers: responseHeaders,
        });
      }

      // JSON / other small payloads are buffered so the client always receives a
      // complete body with a correct content-length (and 0-byte 200 OK bodies on
      // /api/v1/* are rejected as 502 instead of crashing res.json() in browser).
      const buf = await res.arrayBuffer();
      const decodedTrimmed = isExpectedJsonApi ? new TextDecoder().decode(buf).trim() : '';
      if (isExpectedJsonApi && res.status === 200) {
        if (buf.byteLength === 0 || decodedTrimmed.length === 0) {
          lastError = new Error(`Instance ${instance} returned empty 200 OK JSON body for ${subPath}`);
          if (!firstHttpError) firstHttpError = lastError;
          continue;
        }
      }

      const isEmptySearchArray =
        req.method === 'GET' && isSearchApi && res.status === 200 && decodedTrimmed === '[]';
      if (isEmptySearchArray) {
        const searchPage = parseInt(req.nextUrl.searchParams.get('page') || '1', 10) || 1;
        if (searchPage <= 1 && !req.signal.aborted) {
          const fallbackRes = await trySearchFallback('upstream-empty');
          if (fallbackRes) return fallbackRes;
        }
      }

      if (subPath.startsWith('/api/manifest/dash/') && res.status === 200 && buf.byteLength > 0) {
        prewarmDashInitialStreams(
          new TextDecoder().decode(buf),
          req.headers.get('user-agent')
        );
      }

      if (cacheKey && cacheTtls && res.status === 200 && buf.byteLength > 0 && !isEmptySearchArray) {
        const now = Date.now();
        const entry: CachedApiResponse = {
          body: buf,
          status: res.status,
          contentType: res.headers.get('content-type') || 'application/json',
          freshUntil: now + cacheTtls.freshMs,
          staleUntil: now + cacheTtls.staleMs,
        };
        setServerCache(cacheKey, entry);
        finishInflight(entry);
        responseHeaders.set('Cache-Control', 'public, max-age=30, stale-while-revalidate=300');
        responseHeaders.set('x-kv-cache', 'MISS');
      } else {
        finishInflight(null);
        responseHeaders.set('Cache-Control', 'private, no-cache');
      }

      return new NextResponse(buf, {
        status: res.status,
        headers: responseHeaders,
      });
    } catch (e: any) {
      if (req.signal.aborted) {
        finishInflight(null);
        return new NextResponse(null, { status: 499 });
      }
      lastError = e;
      continue;
    }
  }

  if (req.method === 'GET' && isSearchApi && !req.signal.aborted) {
    if (!validCustomInstance) {
      invidiousSearchDegradedUntil = Date.now() + SEARCH_DEGRADED_COOLDOWN_MS;
    }
    const fallbackRes = await trySearchFallback('upstream-failed');
    if (fallbackRes) return fallbackRes;
  }

  if (req.method === 'GET' && isSuggestionsApi && !req.signal.aborted) {
    const fallbackRes = await trySuggestionsFallback();
    if (fallbackRes) return fallbackRes;
  }

  finishInflight(null);
  return NextResponse.json(
    { error: (firstHttpError || lastError)?.message || 'Proxy request failed' },
    {
      status: primaryErrorStatus || 502,
      headers: {
        'Access-Control-Allow-Origin': '*',
        'Cache-Control': 'private, no-cache',
      },
    }
  );
}
