/**
 * Standalone KV-Tube Innertube + Google OAuth 2.0 Device Code Engine (v5.0)
 * Zero Invidious / Zero Companion dependency.
 *
 * Ported & adapted from KV-BB's battle-tested tube-innertube.js.
 */

import fs from 'node:fs';
import path from 'node:path';
import https from 'node:https';
import crypto from 'node:crypto';
import vm from 'node:vm';

const OAUTH_DEVICE_CODE_URL = 'https://oauth2.googleapis.com/device/code';
const OAUTH_TOKEN_URL = 'https://oauth2.googleapis.com/token';
const OAUTH_REVOKE_URL = 'https://oauth2.googleapis.com/revoke';
const YT_OAUTH_TOKEN_URL = 'https://www.youtube.com/o/oauth2/token';
const YT_OAUTH_REVOKE_URL = 'https://www.youtube.com/o/oauth2/revoke';
const OAUTH_SCOPE = 'https://www.googleapis.com/auth/youtube';
const DEFAULT_VERIFICATION_URL = 'https://www.google.com/device';
const INNERTUBE_BASE = 'https://www.youtube.com/youtubei/v1';

const TVHTML5_UA =
  'Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)';
const TV_DOWNGRADED_UA =
  'Mozilla/5.0 (DirectFB; Linux x86_64) Cobalt/4.13031-qa (unlike Gecko) Starboard/1';
const TV_BOOTSTRAP_UA =
  'Mozilla/5.0 (Linux armeabi-v7a; Android 7.1.2; Fire OS 6.0) Cobalt/22.lts.3.306369-gold (unlike Gecko) v8/8.8.278.8-jit gles Starboard/13, Amazon_ATV_mediatek8695_2019/NS6294 (Amazon, AFTMM, Wireless) com.amazon.firetv.youtube/22.3.r2.v66.0';
const VISIONOS_UA =
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';
const ANDROID_VR_UA =
  'com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip';
const WEB_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

type ClientKind = 'TVHTML5' | 'TV_DOWNGRADED' | 'WEB' | 'VISIONOS' | 'ANDROID_VR';

const CLIENT_PROFILES: Record<
  ClientKind,
  { client: Record<string, any>; headers: Record<string, string>; ua: string; cParam: string }
> = {
  TVHTML5: {
    client: {
      clientName: 'TVHTML5',
      clientVersion: '7.20260311.12.00',
      clientScreen: 'WATCH',
      hl: 'en',
      gl: 'US',
      utcOffsetMinutes: 0,
    },
    headers: {
      'User-Agent': TVHTML5_UA,
      'X-YouTube-Client-Name': '7',
      'X-YouTube-Client-Version': '7.20260311.12.00',
      Origin: 'https://www.youtube.com',
      Referer: 'https://www.youtube.com/tv',
    },
    ua: TVHTML5_UA,
    cParam: 'TVHTML5',
  },
  TV_DOWNGRADED: {
    client: {
      clientName: 'TVHTML5',
      clientVersion: '5.20260707',
      clientScreen: 'WATCH',
      userAgent: TV_DOWNGRADED_UA,
      acceptLanguage: 'en',
      acceptRegion: 'US',
      utcOffsetMinutes: '0',
    },
    headers: {
      'User-Agent': TV_DOWNGRADED_UA,
      'X-YouTube-Client-Name': '7',
      'X-YouTube-Client-Version': '5.20260707',
      Origin: 'https://www.youtube.com',
      Referer: 'https://www.youtube.com/tv',
    },
    ua: TV_DOWNGRADED_UA,
    cParam: 'TVHTML5',
  },
  WEB: {
    client: {
      clientName: 'WEB',
      clientVersion: '2.20261124.01.00',
      hl: 'en',
      gl: 'US',
      utcOffsetMinutes: 0,
    },
    headers: {
      'User-Agent': WEB_UA,
      'X-YouTube-Client-Name': '1',
      'X-YouTube-Client-Version': '2.20261124.01.00',
      Origin: 'https://www.youtube.com',
      Referer: 'https://www.youtube.com/',
    },
    ua: WEB_UA,
    cParam: 'WEB',
  },
  VISIONOS: {
    client: {
      clientName: 'VISIONOS',
      clientVersion: '1.02',
      deviceMake: 'Apple',
      deviceModel: 'RealityDevice17,1',
      osName: 'visionOS',
      osVersion: '26.5.23O471',
      userAgent: VISIONOS_UA,
      hl: 'en',
      gl: 'US',
    },
    headers: {
      'User-Agent': VISIONOS_UA,
      'X-YouTube-Client-Name': '101',
      'X-YouTube-Client-Version': '1.02',
    },
    ua: VISIONOS_UA,
    cParam: 'VISIONOS',
  },
  ANDROID_VR: {
    client: {
      clientName: 'ANDROID_VR',
      clientVersion: '1.65.10',
      deviceMake: 'Oculus',
      deviceModel: 'Quest 3',
      androidSdkVersion: 32,
      osName: 'Android',
      osVersion: '12L',
      hl: 'en',
      gl: 'US',
    },
    headers: {
      'User-Agent': ANDROID_VR_UA,
      'X-YouTube-Client-Name': '28',
      'X-YouTube-Client-Version': '1.65.10',
    },
    ua: ANDROID_VR_UA,
    cParam: 'ANDROID_VR',
  },
};

export interface AccountProfile {
  name: string;
  handle: string;
  avatar: string;
}

interface StoredOAuth {
  accessToken: string;
  refreshToken: string;
  expiresAt: number;
  tokenType: string;
  scope: string;
  mode: 'ytjs' | 'custom';
  clientId?: string;
  clientSecret?: string;
  profile: AccountProfile;
  signedInAt: number;
}

export interface AuthStatus {
  signedIn: boolean;
  requireLogin: boolean;
  profile: AccountProfile | null;
  expiresAt: number | null;
  mode: 'ytjs' | 'custom' | null;
  hasRefreshToken: boolean;
  backend: 'innertube';
  version: string;
}

const YT_HTTPS_AGENT = new https.Agent({ keepAlive: true, maxSockets: 24, keepAliveMsecs: 30000 });

// Global state persisted across Next.js hot reloads / route modules via globalThis
const g = globalThis as any;
if (!g.__kvTubeEngineState) {
  g.__kvTubeEngineState = {
    ytModulePromise: null as Promise<any> | null,
    innertubePromise: null as Promise<any> | null,
    innertubeInstance: null as any,
    innertubeCreatedAt: 0,
    builtinOAuthCache: null as { client_id: string; client_secret: string; ts: number } | null,
    builtinOAuthPromise: null as Promise<{ client_id: string; client_secret: string }> | null,
    tvVisitorCache: { value: '', ts: 0 },
    tvVisitorPromise: null as Promise<string> | null,
    refreshPromise: null as Promise<string | null> | null,
    storedCache: null as StoredOAuth | null,
    storedLoaded: false,
    videoCache: new Map<string, { ts: number; data: any }>(),
    videoInflight: new Map<string, Promise<any>>(),
    apiCache: new Map<string, { ts: number; data: any }>(),
    decipherWarned: new Set<string>(),
  };
}
const STATE = g.__kvTubeEngineState;

const INNERTUBE_MAX_AGE_MS = 6 * 60 * 60 * 1000;
const BUILTIN_OAUTH_TTL_MS = 12 * 60 * 60 * 1000;
const TV_VISITOR_TTL_MS = 6 * 60 * 60 * 1000;
const VIDEO_CACHE_TTL_MS = 5 * 60 * 1000;
const VIDEO_CACHE_MAX = 120;
const API_CACHE_TTL_MS = 3 * 60 * 1000;
const API_CACHE_MAX = 150;

function putLru<V>(map: Map<string, V>, max: number, key: string, val: V) {
  if (map.has(key)) map.delete(key);
  map.set(key, val);
  while (map.size > max) {
    const oldest = map.keys().next().value;
    if (oldest === undefined) break;
    map.delete(oldest);
  }
}

// ---------------------------------------------------------------------------
// Persistent OAuth Store (0o600)
// ---------------------------------------------------------------------------
function resolveOAuthFilePath(): string {
  const candidates = [
    process.env.KVTUBE_DATA_DIR || '/app/data',
    '/tmp/kvtube-data',
  ];
  for (const dir of candidates) {
    try {
      fs.mkdirSync(dir, { recursive: true, mode: 0o755 });
      const testFile = path.join(dir, '.write-check');
      fs.writeFileSync(testFile, 'ok', { mode: 0o600 });
      fs.unlinkSync(testFile);
      return path.join(dir, 'yt-oauth.json');
    } catch {
      // try next fallback dir
    }
  }
  return path.join('/tmp', 'yt-oauth.json');
}

function readOAuthFilePath(): string {
  const primary = path.join(process.env.KVTUBE_DATA_DIR || '/app/data', 'yt-oauth.json');
  if (fs.existsSync(primary)) return primary;
  const fallback = path.join('/tmp/kvtube-data', 'yt-oauth.json');
  if (fs.existsSync(fallback)) return fallback;
  return primary;
}

function loadStoredOAuth(forceDisk = false): StoredOAuth | null {
  if (STATE.storedLoaded && !forceDisk) return STATE.storedCache;
  STATE.storedLoaded = true;
  try {
    const file = readOAuthFilePath();
    if (!fs.existsSync(file)) {
      STATE.storedCache = null;
      return null;
    }
    const raw = fs.readFileSync(file, 'utf8');
    const parsed = JSON.parse(raw);
    if (parsed && typeof parsed.accessToken === 'string' && parsed.accessToken.trim()) {
      STATE.storedCache = parsed as StoredOAuth;
      return STATE.storedCache;
    }
  } catch {
    // ignore corrupt file
  }
  STATE.storedCache = null;
  return null;
}

function saveStoredOAuth(data: StoredOAuth) {
  STATE.storedCache = data;
  STATE.storedLoaded = true;
  try {
    const file = resolveOAuthFilePath();
    const tmp = `${file}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(data, null, 2), { mode: 0o600 });
    fs.chmodSync(tmp, 0o600);
    fs.renameSync(tmp, file);
  } catch (err) {
    console.warn('[innertube] failed to persist yt-oauth.json:', (err as Error)?.message || err);
  }
}

function clearStoredOAuth() {
  STATE.storedCache = null;
  STATE.storedLoaded = true;
  STATE.videoCache.clear();
  STATE.apiCache.clear();
  for (const p of [
    path.join(process.env.KVTUBE_DATA_DIR || '/app/data', 'yt-oauth.json'),
    path.join('/tmp/kvtube-data', 'yt-oauth.json'),
  ]) {
    try {
      if (fs.existsSync(p)) fs.unlinkSync(p);
    } catch {}
  }
}

export function isLoginRequired(): boolean {
  return String(process.env.REQUIRE_YOUTUBE_LOGIN ?? 'true').toLowerCase() !== 'false';
}

export function getAuthStatus(): AuthStatus {
  const stored = loadStoredOAuth();
  if (!stored || (!stored.accessToken && !stored.refreshToken)) {
    return {
      signedIn: false,
      requireLogin: isLoginRequired(),
      profile: null,
      expiresAt: null,
      mode: null,
      hasRefreshToken: false,
      backend: 'innertube',
      version: '5.0.0',
    };
  }
  return {
    signedIn: true,
    requireLogin: isLoginRequired(),
    profile: stored.profile || { name: 'YouTube Account', handle: '', avatar: '' },
    expiresAt: stored.expiresAt || null,
    mode: stored.mode || 'ytjs',
    hasRefreshToken: Boolean(stored.refreshToken),
    backend: 'innertube',
    version: '5.0.0',
  };
}

// ---------------------------------------------------------------------------
// HTTPS helper (IPv4 keep-alive for clean Google/YouTube calls)
// ---------------------------------------------------------------------------
function httpsRequest(
  urlStr: string,
  opts: { method?: string; headers?: Record<string, string>; body?: string | Buffer; timeoutMs?: number; maxBytes?: number } = {}
): Promise<{ ok: boolean; status: number; headers: Record<string, any>; text: string; json: any }> {
  const method = opts.method || 'GET';
  const headers: Record<string, string> = { ...(opts.headers || {}) };
  const bodyBuf = opts.body ? (Buffer.isBuffer(opts.body) ? opts.body : Buffer.from(opts.body, 'utf8')) : null;
  const timeoutMs = opts.timeoutMs || 10000;
  if (bodyBuf && !headers['Content-Length']) {
    headers['Content-Length'] = String(bodyBuf.length);
  }
  return new Promise((resolve, reject) => {
    const u = new URL(urlStr);
    const req = https.request(
      u,
      { method, family: 4, agent: YT_HTTPS_AGENT, timeout: timeoutMs, headers },
      (res) => {
        const chunks: Buffer[] = [];
        let total = 0;
        const maxBytes = opts.maxBytes || 8 * 1024 * 1024;
        res.on('data', (c: Buffer) => {
          total += c.length;
          if (total <= maxBytes) chunks.push(c);
        });
        res.on('end', () => {
          const text = Buffer.concat(chunks).toString('utf8');
          let json = null;
          try {
            json = JSON.parse(text);
          } catch {}
          resolve({
            ok: (res.statusCode || 0) >= 200 && (res.statusCode || 0) < 300,
            status: res.statusCode || 0,
            headers: res.headers || {},
            text,
            json,
          });
        });
        res.on('error', reject);
      }
    );
    req.on('timeout', () => req.destroy(new Error(`Request timeout after ${timeoutMs}ms`)));
    req.on('error', reject);
    if (bodyBuf) req.write(bodyBuf);
    req.end();
  });
}

// ---------------------------------------------------------------------------
// youtubei.js singleton + decipher shim + TV visitorData
// ---------------------------------------------------------------------------
async function getYoutubeiModule(): Promise<any> {
  if (!STATE.ytModulePromise) {
    STATE.ytModulePromise = import('youtubei.js')
      .then((yt: any) => {
        const Platform = yt.Platform || (yt.default && yt.default.Platform);
        if (Platform && Platform.shim && !Platform.shim.__kvEvalInstalled) {
          Platform.shim.eval = async (data: any) => {
            const src = data && data.output ? String(data.output) : '';
            if (!src) throw new Error('Empty decipher script');
            return vm.runInNewContext('(function() {\n' + src + '\n})()', {}, { timeout: 3000 });
          };
          Platform.shim.__kvEvalInstalled = true;
        }
        return yt;
      })
      .catch((err) => {
        STATE.ytModulePromise = null;
        throw err;
      });
  }
  return STATE.ytModulePromise;
}

async function getSharedInnertube(forceReset = false): Promise<any> {
  const now = Date.now();
  if (forceReset) {
    STATE.innertubeInstance = null;
    STATE.innertubePromise = null;
    STATE.innertubeCreatedAt = 0;
  }
  if (STATE.innertubeInstance && now - STATE.innertubeCreatedAt < INNERTUBE_MAX_AGE_MS) {
    return STATE.innertubeInstance;
  }
  if (STATE.innertubePromise) return STATE.innertubePromise;

  STATE.innertubePromise = (async () => {
    const yt = await getYoutubeiModule();
    const Innertube = yt.Innertube || (yt.default && yt.default.Innertube);
    if (!Innertube) throw new Error('youtubei.js Innertube export missing');
    const instance = await Innertube.create({
      retrieve_player: true,
      enable_session_cache: false,
      lang: 'en',
      location: 'US',
    });
    STATE.innertubeInstance = instance;
    STATE.innertubeCreatedAt = Date.now();
    return instance;
  })()
    .catch((err) => {
      STATE.innertubeInstance = null;
      STATE.innertubeCreatedAt = 0;
      throw err;
    })
    .finally(() => {
      STATE.innertubePromise = null;
    });

  return STATE.innertubePromise;
}

async function getTvVisitorData(forceRefresh = false): Promise<string> {
  const now = Date.now();
  if (!forceRefresh && STATE.tvVisitorCache.value && now - STATE.tvVisitorCache.ts < TV_VISITOR_TTL_MS) {
    return STATE.tvVisitorCache.value;
  }
  if (STATE.tvVisitorPromise) return STATE.tvVisitorPromise;

  STATE.tvVisitorPromise = (async () => {
    try {
      const r = await httpsRequest('https://www.youtube.com/tv', {
        method: 'GET',
        headers: { 'User-Agent': TV_BOOTSTRAP_UA, 'Accept-Language': 'en-US' },
        timeoutMs: 8000,
      });
      if (r.ok && r.text) {
        const m = r.text.match(/"visitorData":"([^"]*)"/);
        if (m && m[1]) {
          STATE.tvVisitorCache = { value: String(m[1]), ts: Date.now() };
          return STATE.tvVisitorCache.value;
        }
      }
    } catch {}
    return STATE.tvVisitorCache.value || '';
  })().finally(() => {
    STATE.tvVisitorPromise = null;
  });

  return STATE.tvVisitorPromise;
}

async function getBuiltinOAuthClient(forceRefresh = false): Promise<{ client_id: string; client_secret: string }> {
  const now = Date.now();
  if (!forceRefresh && STATE.builtinOAuthCache && now - STATE.builtinOAuthCache.ts < BUILTIN_OAUTH_TTL_MS) {
    return STATE.builtinOAuthCache;
  }
  if (STATE.builtinOAuthPromise) return STATE.builtinOAuthPromise;

  STATE.builtinOAuthPromise = (async () => {
    let lastErr: Error | null = null;
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const yt = await getSharedInnertube(attempt > 0);
        const cid = await yt.session.oauth.getClientID();
        if (cid && cid.client_id && cid.client_secret) {
          STATE.builtinOAuthCache = {
            client_id: String(cid.client_id),
            client_secret: String(cid.client_secret),
            ts: Date.now(),
          };
          return STATE.builtinOAuthCache;
        }
        lastErr = new Error('Could not obtain YouTube TV OAuth client identity');
      } catch (err: any) {
        lastErr = err;
      }
    }
    throw lastErr || new Error('Could not obtain YouTube TV OAuth client identity');
  })().finally(() => {
    STATE.builtinOAuthPromise = null;
  });

  return STATE.builtinOAuthPromise;
}

function resolveOAuthCreds(body: { clientId?: string; clientSecret?: string } = {}) {
  const clientId = String(body.clientId || process.env.TUBE_OAUTH_CLIENT_ID || '').trim();
  const clientSecret = String(body.clientSecret || process.env.TUBE_OAUTH_CLIENT_SECRET || '').trim();
  if (clientId) {
    return { mode: 'custom' as const, clientId, clientSecret };
  }
  return { mode: 'ytjs' as const, clientId: '', clientSecret: '' };
}

// ---------------------------------------------------------------------------
// OAuth 2.0 Device Flow (start / poll / refresh / signOut)
// ---------------------------------------------------------------------------
export async function startDeviceLogin(body: { clientId?: string; clientSecret?: string } = {}) {
  const creds = resolveOAuthCreds(body);
  if (creds.mode === 'custom') {
    const form = new URLSearchParams({
      client_id: creds.clientId,
      scope: OAUTH_SCOPE,
    });
    const r = await httpsRequest(OAUTH_DEVICE_CODE_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: form.toString(),
      timeoutMs: 10000,
    });
    const j = r.json || {};
    if (!r.ok || !j.device_code) {
      throw new Error(j.error_description || j.error || `Google device code HTTP ${r.status}`);
    }
    return {
      deviceCode: String(j.device_code),
      userCode: String(j.user_code || ''),
      verificationUrl: String(j.verification_url || j.verification_uri || DEFAULT_VERIFICATION_URL),
      expiresIn: Number(j.expires_in || 1800) || 1800,
      interval: Math.max(2, Number(j.interval || 5) || 5),
      mode: 'custom' as const,
    };
  }

  const yt = await getSharedInnertube();
  const cid = await getBuiltinOAuthClient();
  yt.session.oauth.client_id = { client_id: cid.client_id, client_secret: cid.client_secret };
  const j = await yt.session.oauth.getDeviceAndUserCode();
  if (!j || !j.device_code) {
    throw new Error('YouTube did not return a device code.');
  }
  return {
    deviceCode: String(j.device_code),
    userCode: String(j.user_code || ''),
    verificationUrl: String(j.verification_url || j.verification_uri || DEFAULT_VERIFICATION_URL),
    expiresIn: Number(j.expires_in || 1800) || 1800,
    interval: Math.max(2, Number(j.interval || 5) || 5),
    mode: 'ytjs' as const,
  };
}

export async function pollDeviceLogin(body: {
  deviceCode?: string;
  clientId?: string;
  clientSecret?: string;
}): Promise<
  | { status: 'pending'; slowDown?: boolean }
  | { status: 'expired'; error: string }
  | { status: 'signed_in'; profile: AccountProfile; auth: AuthStatus }
> {
  const deviceCode = String(body.deviceCode || '').trim();
  if (!deviceCode) {
    return { status: 'expired', error: 'Missing deviceCode' };
  }
  const creds = resolveOAuthCreds(body);

  let r;
  if (creds.mode === 'custom') {
    const form = new URLSearchParams({
      client_id: creds.clientId,
      grant_type: 'urn:ietf:params:oauth:grant-type:device_code',
      device_code: deviceCode,
    });
    if (creds.clientSecret) form.set('client_secret', creds.clientSecret);
    r = await httpsRequest(OAUTH_TOKEN_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: form.toString(),
      timeoutMs: 10000,
    });
  } else {
    const cid = await getBuiltinOAuthClient();
    const payload = {
      client_id: cid.client_id,
      client_secret: cid.client_secret,
      code: deviceCode,
      grant_type: 'http://oauth.net/grant_type/device/1.0',
    };
    r = await httpsRequest(YT_OAUTH_TOKEN_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      timeoutMs: 10000,
    });
  }

  const j = r.json || {};
  if (!r.ok || !j.access_token) {
    const errCode = String(j.error || 'token_error');
    if (errCode === 'authorization_pending') {
      return { status: 'pending' };
    }
    if (errCode === 'slow_down') {
      return { status: 'pending', slowDown: true };
    }
    return { status: 'expired', error: String(j.error_description || errCode) };
  }

  const accessToken = String(j.access_token);
  const refreshToken = String(j.refresh_token || '');
  const expiresIn = Number(j.expires_in || 3600) || 3600;
  const profile = await fetchAccountProfile(accessToken);

  const stored: StoredOAuth = {
    accessToken,
    refreshToken,
    expiresAt: Date.now() + expiresIn * 1000,
    tokenType: String(j.token_type || 'Bearer'),
    scope: String(j.scope || OAUTH_SCOPE),
    mode: creds.mode,
    ...(creds.mode === 'custom'
      ? { clientId: creds.clientId, clientSecret: creds.clientSecret }
      : {}),
    profile,
    signedInAt: Date.now(),
  };
  saveStoredOAuth(stored);
  STATE.videoCache.clear();
  STATE.apiCache.clear();

  return { status: 'signed_in', profile, auth: getAuthStatus() };
}

export async function getValidAccessToken(): Promise<string | null> {
  const stored = loadStoredOAuth();
  if (!stored) return null;

  const needsRefresh =
    !stored.accessToken || (stored.expiresAt > 0 && Date.now() > stored.expiresAt - 5 * 60 * 1000);
  if (!needsRefresh) return stored.accessToken;
  if (!stored.refreshToken) return stored.accessToken || null;

  if (STATE.refreshPromise) return STATE.refreshPromise;
  STATE.refreshPromise = (async () => {
    try {
      let r;
      if (stored.mode === 'custom' && stored.clientId) {
        const form = new URLSearchParams({
          client_id: stored.clientId,
          grant_type: 'refresh_token',
          refresh_token: stored.refreshToken,
        });
        if (stored.clientSecret) form.set('client_secret', stored.clientSecret);
        r = await httpsRequest(OAUTH_TOKEN_URL, {
          method: 'POST',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
          body: form.toString(),
          timeoutMs: 10000,
        });
      } else {
        const cid = await getBuiltinOAuthClient();
        r = await httpsRequest(YT_OAUTH_TOKEN_URL, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            client_id: cid.client_id,
            client_secret: cid.client_secret,
            refresh_token: stored.refreshToken,
            grant_type: 'refresh_token',
          }),
          timeoutMs: 10000,
        });
      }
      const j = r.json || {};
      if (!r.ok || !j.access_token) {
        if (r.status === 400 || r.status === 401 || j.error === 'invalid_grant') {
          clearStoredOAuth();
          return null;
        }
        return stored.accessToken || null;
      }
      const updated: StoredOAuth = {
        ...stored,
        accessToken: String(j.access_token),
        refreshToken: String(j.refresh_token || stored.refreshToken),
        expiresAt: Date.now() + (Number(j.expires_in || 3600) || 3600) * 1000,
      };
      saveStoredOAuth(updated);
      return updated.accessToken;
    } catch {
      return stored.accessToken || null;
    }
  })().finally(() => {
    STATE.refreshPromise = null;
  });

  return STATE.refreshPromise;
}

export async function signOut(): Promise<{ ok: boolean }> {
  const stored = loadStoredOAuth();
  if (stored) {
    const token = stored.refreshToken || stored.accessToken;
    if (token) {
      try {
        if (stored.mode === 'custom') {
          await httpsRequest(OAUTH_REVOKE_URL, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: new URLSearchParams({ token }).toString(),
            timeoutMs: 6000,
          });
        } else {
          await httpsRequest(`${YT_OAUTH_REVOKE_URL}?token=${encodeURIComponent(token)}`, {
            method: 'POST',
            timeoutMs: 6000,
          });
        }
      } catch {}
    }
  }
  clearStoredOAuth();
  return { ok: true };
}

// ---------------------------------------------------------------------------
// InnerTube request helper
// ---------------------------------------------------------------------------
function makeAuthExpiredError(msg: string) {
  const e: any = new Error(msg || 'YouTube session expired');
  e.code = 'AUTH_EXPIRED';
  e.status = 401;
  return e;
}

async function postInnertube(
  endpoint: string,
  payload: Record<string, any> = {},
  accessToken: string | null = null,
  clientKind: ClientKind = 'TVHTML5',
  timeoutMs = 10000,
  region = 'VN',
  hl = 'en'
) {
  const profile = CLIENT_PROFILES[clientKind] || CLIENT_PROFILES.TVHTML5;
  const cleanRegion = /^[A-Z]{2}$/i.test(String(region || '')) ? String(region).toUpperCase() : 'US';
  const cleanHl = /^[a-z]{2}(-[A-Z]{2})?$/i.test(String(hl || '')) ? hl : 'en';
  const clientCtx =
    clientKind === 'TV_DOWNGRADED'
      ? { ...profile.client, acceptRegion: cleanRegion, acceptLanguage: cleanHl }
      : { ...profile.client, gl: cleanRegion, hl: cleanHl };
  const mergedClient = { ...clientCtx, ...(payload.context?.client || {}) };
  const body = {
    ...payload,
    context: {
      ...(payload.context || {}),
      client: mergedClient,
      user: { enableSafetyMode: false, lockedSafetyMode: false, ...(payload.context?.user || {}) },
    },
  };
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
    ...profile.headers,
  };
  if (mergedClient.visitorData && !headers['X-Goog-Visitor-Id']) {
    headers['X-Goog-Visitor-Id'] = String(mergedClient.visitorData);
  }
  const token = String(accessToken || '').trim();
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
    if (clientKind === 'TVHTML5' || clientKind === 'TV_DOWNGRADED') {
      headers['X-Goog-AuthUser'] = '0';
    }
  }
  const cleanEp = endpoint.replace(/^\/+/, '');
  const url = `${INNERTUBE_BASE}/${cleanEp}${cleanEp.includes('?') ? '' : '?prettyPrint=false'}`;
  const r = await httpsRequest(url, {
    method: 'POST',
    headers,
    body: JSON.stringify(body),
    timeoutMs,
  });
  if (r.status === 401 || r.json?.error?.status === 'UNAUTHENTICATED') {
    throw makeAuthExpiredError(r.json?.error?.message || 'YouTube session expired');
  }
  return r;
}

// ---------------------------------------------------------------------------
// Text / Thumbnail / Renderer Parsing Helpers
// ---------------------------------------------------------------------------
function readText(obj: any): string {
  if (!obj) return '';
  if (typeof obj === 'string') return obj;
  if (typeof obj.simpleText === 'string') return obj.simpleText;
  if (typeof obj.content === 'string') return obj.content;
  if (Array.isArray(obj.runs)) return obj.runs.map((r: any) => r?.text || '').join('');
  return '';
}

function cleanChannelPart(raw: string): string {
  const s = String(raw || '').trim();
  if (!s) return '';
  const first = s.split(/\s*[•·]\s*/)[0].trim();
  if (!first) return '';
  if (/^\d[\d.,\s]*(k|m|b|n|tr|t|views?|lượt xem)/i.test(first)) return '';
  if (/^\d+\s+(second|minute|hour|day|week|month|year|giây|phút|giờ|ngày|tuần|tháng|năm)/i.test(first)) return '';
  return first;
}

function extractNextMetadata(root: any): {
  title: string;
  author: string;
  authorId: string;
  avatarThumbs: Array<{ url: string; width: number; height: number }>;
  subCountText: string;
  description: string;
  viewCount: number;
  publishedText: string;
} {
  let title = '';
  let author = '';
  let authorId = '';
  let avatarThumbs: Array<{ url: string; width: number; height: number }> = [];
  let subCountText = '';
  let description = '';
  let viewText = '';
  let publishedText = '';

  const stack = [root];
  let steps = 0;
  while (stack.length > 0 && steps < 8000) {
    steps++;
    const node = stack.pop();
    if (!node || typeof node !== 'object') continue;
    if (Array.isArray(node)) {
      for (let i = node.length - 1; i >= 0; i--) stack.push(node[i]);
      continue;
    }
    const p = node.videoPrimaryInfoRenderer;
    if (p && typeof p === 'object') {
      if (!title) title = readText(p.title);
      if (!viewText) {
        const vc = p.viewCount?.videoViewCountRenderer;
        viewText = readText(vc?.viewCount) || readText(vc?.shortViewCount);
      }
      if (!publishedText) publishedText = readText(p.dateText);
    }
    const s = node.videoSecondaryInfoRenderer;
    if (s && typeof s === 'object') {
      const owner = s.owner?.videoOwnerRenderer;
      if (owner && typeof owner === 'object') {
        if (!author) author = readText(owner.title);
        if (!authorId) authorId = owner.navigationEndpoint?.browseEndpoint?.browseId || '';
        if (avatarThumbs.length === 0) avatarThumbs = mapThumbs(owner.thumbnail?.thumbnails);
        if (!subCountText) subCountText = readText(owner.subscriberCountText);
      }
      if (!description) description = readText(s.attributedDescription);
    }
    const m = node.videoMetadataRenderer;
    if (m && typeof m === 'object') {
      if (!title) title = readText(m.title);
      if (!viewText) viewText = readText(m.viewCountText);
      if (!publishedText) publishedText = readText(m.dateText);
    }
    for (const k of Object.keys(node)) {
      const v = node[k];
      if (v && typeof v === 'object') stack.push(v);
    }
  }
  return {
    title,
    author,
    authorId,
    avatarThumbs,
    subCountText,
    description,
    viewCount: parseCountText(viewText),
    publishedText,
  };
}

function normalizeThumbUrl(url?: string): string {
  if (!url) return '';
  if (url.startsWith('//')) return `https:${url}`;
  return url;
}

function mapThumbs(arr: any): Array<{ url: string; width: number; height: number }> {
  if (!Array.isArray(arr)) return [];
  return arr
    .filter((t) => t && t.url)
    .map((t) => ({ url: normalizeThumbUrl(String(t.url)), width: Number(t.width || 0), height: Number(t.height || 0) }));
}

function pickBestThumb(thumbs: any): string {
  const list = mapThumbs(thumbs);
  if (list.length === 0) return '';
  list.sort((a, b) => b.width - a.width);
  return list[0].url;
}

function parseDurationText(str: string): number {
  if (!str) return 0;
  const parts = str
    .trim()
    .split(':')
    .map((n) => parseInt(n, 10));
  if (parts.some((n) => Number.isNaN(n))) return 0;
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  return parts[0] || 0;
}

function parseCountText(str: string): number {
  if (!str) return 0;
  const clean = str.replace(/\u00a0/g, ' ').trim();
  const m = /([\d.,]+)\s*(K|M|B|N|Tr|T|nghìn|ngàn|triệu|tỷ)\b/i.exec(clean);
  if (m) {
    let ns = m[1];
    if (ns.includes(',') && !ns.includes('.')) ns = ns.replace(',', '.');
    else if (ns.includes(',') && ns.includes('.')) ns = ns.replace(/,/g, '');
    const base = parseFloat(ns);
    if (Number.isNaN(base)) return 0;
    const u = m[2].toLowerCase();
    const mult =
      u === 'k' || u === 'n' || u === 'nghìn' || u === 'ngàn'
        ? 1_000
        : u === 'm' || u === 'tr' || u === 'triệu'
          ? 1_000_000
          : 1_000_000_000;
    return Math.round(base * mult);
  }
  const digits = clean.replace(/[^0-9]/g, '');
  return digits ? parseInt(digits, 10) || 0 : 0;
}

function parseRelativePublished(text: string): number {
  if (!text) return 0;
  const m = /(\d+)\s+(second|minute|hour|day|week|month|year|giây|phút|giờ|ngày|tuần|tháng|năm)/i.exec(text);
  if (!m) return 0;
  const amount = parseInt(m[1], 10);
  if (!amount) return 0;
  const u = m[2].toLowerCase();
  const unit =
    u === 'second' || u === 'giây'
      ? 1
      : u === 'minute' || u === 'phút'
        ? 60
        : u === 'hour' || u === 'giờ'
          ? 3600
          : u === 'day' || u === 'ngày'
            ? 86400
            : u === 'week' || u === 'tuần'
              ? 7 * 86400
              : u === 'month' || u === 'tháng'
                ? 30 * 86400
                : 365 * 86400;
  return Math.max(0, Math.floor(Date.now() / 1000) - amount * unit);
}

function videoFromRenderer(r: any): any | null {
  if (!r || typeof r !== 'object') return null;
  const videoId = r.videoId || r.contentId;
  if (!videoId || typeof videoId !== 'string' || videoId.length < 6) return null;

  // Handle lockupViewModel (newer YouTube TV/WEB layout)
  if (r.metadata?.lockupMetadataViewModel) {
    const lm = r.metadata.lockupMetadataViewModel;
    const title = readText(lm.title) || '';
    const rows = lm.metadata?.contentMetadataViewModel?.metadataRows || [];
    const author = rows[0]?.metadataParts?.[0]?.text?.content || '';
    const viewsText = rows[1]?.metadataParts?.[0]?.text?.content || '';
    const pubText = rows[1]?.metadataParts?.[1]?.text?.content || '';
    const thumbs = mapThumbs(r.contentImage?.thumbnailViewModel?.image?.sources);
    const authorId =
      lm.image?.decoratedAvatarViewModel?.rendererContext?.commandContext?.onTap?.innertubeCommand?.browseEndpoint
        ?.browseId || '';
    const avatarThumbs = mapThumbs(lm.image?.decoratedAvatarViewModel?.avatar?.avatarViewModel?.image?.sources);
    return {
      type: 'video',
      title,
      videoId,
      author,
      authorId,
      authorUrl: authorId ? `/channel/${authorId}` : '',
      authorThumbnails: avatarThumbs,
      videoThumbnails:
        thumbs.length > 0
          ? thumbs
          : [{ url: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`, width: 480, height: 360 }],
      viewCount: parseCountText(viewsText),
      viewCountText: viewsText,
      lengthSeconds: 0,
      published: parseRelativePublished(pubText),
      publishedText: pubText,
      liveNow: false,
    };
  }

  const title = readText(r.title) || readText(r.headline) || '';
  if (!title) return null;
  const ownerRun =
    r.ownerText?.runs?.[0] || r.longBylineText?.runs?.[0] || r.shortBylineText?.runs?.[0];
  const author = readText(r.ownerText) || readText(r.longBylineText) || readText(r.shortBylineText) || '';
  const authorId = ownerRun?.navigationEndpoint?.browseEndpoint?.browseId || '';
  const thumbs = mapThumbs(r.thumbnail?.thumbnails);
  const avatarThumbs = mapThumbs(
    r.channelThumbnailSupportedRenderers?.channelThumbnailWithLinkRenderer?.thumbnail?.thumbnails ||
      r.channelThumbnail?.thumbnails
  );
  const lengthText = readText(r.lengthText);
  const viewText = readText(r.viewCountText) || readText(r.shortViewCountText);
  const publishedText = readText(r.publishedTimeText);
  const liveNow = /live/i.test(lengthText) || (r.badges || []).some((b: any) => /live/i.test(b?.metadataBadgeRenderer?.label || ''));

  return {
    type: 'video',
    title,
    videoId,
    author,
    authorId,
    authorUrl: authorId ? `/channel/${authorId}` : '',
    authorThumbnails: avatarThumbs,
    videoThumbnails:
      thumbs.length > 0
        ? thumbs
        : [{ url: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`, width: 480, height: 360 }],
    viewCount: parseCountText(viewText),
    viewCountText: viewText,
    lengthSeconds: parseDurationText(lengthText),
    published: parseRelativePublished(publishedText),
    publishedText,
    liveNow,
    description: readText(r.descriptionSnippet) || '',
  };
}

function extractVideosFromTree(root: any, maxVideos = 40): any[] {
  const out: any[] = [];
  const seen = new Set<string>();
  const stack = [root];
  let steps = 0;
  const keys = [
    'videoRenderer',
    'compactVideoRenderer',
    'gridVideoRenderer',
    'playlistVideoRenderer',
    'playlistPanelVideoRenderer',
    'reelItemRenderer',
    'lockupViewModel',
    'richItemRenderer',
    'tileRenderer',
  ];

  while (stack.length > 0 && steps < 12000 && out.length < maxVideos) {
    steps++;
    const node = stack.pop();
    if (!node || typeof node !== 'object') continue;
    if (Array.isArray(node)) {
      for (let i = node.length - 1; i >= 0; i--) stack.push(node[i]);
      continue;
    }
    for (const k of keys) {
      if (node[k]) {
        const inner =
          k === 'richItemRenderer'
            ? node[k].content?.videoRenderer || node[k].content?.reelItemRenderer || node[k].content?.lockupViewModel
            : k === 'tileRenderer'
              ? (() => {
                  const tm = node[k].metadata?.tileMetadataRenderer;
                  const lines = Array.isArray(tm?.lines) ? tm.lines : [];
                  const lineTexts: string[] = lines.map((ln: any) =>
                    (ln?.lineRenderer?.items || [])
                      .map((it: any) => readText(it?.lineItemRenderer?.text))
                      .filter(Boolean)
                      .join(' • ')
                  ).filter(Boolean);
                  const line0 = lineTexts[0] || '';
                  const parts0 = line0.split(/\s*[•·]\s*/).map((p: string) => p.trim()).filter(Boolean);
                  const cleanAuthor = cleanChannelPart(parts0[0] || '');
                  const rest0 = cleanAuthor ? parts0.slice(1) : parts0;
                  const metaParts = [...rest0, ...lineTexts.slice(1)];
                  const viewsCandidate = metaParts.find((p: string) => /(views?|lượt xem|\d+[kmbntr])/i.test(p)) || '';
                  const pubCandidate = metaParts.find((p: string) => /(ago|trước|second|minute|hour|day|week|month|year|giây|phút|giờ|ngày|tuần|tháng|năm)/i.test(p)) || '';
                  const browseId =
                    lines[0]?.lineRenderer?.items?.[0]?.lineItemRenderer?.text?.runs?.[0]?.navigationEndpoint?.browseEndpoint?.browseId ||
                    node[k].onSelectCommand?.watchEndpoint?.channelId ||
                    '';
                  return {
                    videoId: node[k].contentId || node[k].onSelectCommand?.watchEndpoint?.videoId,
                    title: tm?.title,
                    ownerText: cleanAuthor
                      ? { runs: [{ text: cleanAuthor, navigationEndpoint: browseId ? { browseEndpoint: { browseId } } : undefined }] }
                      : undefined,
                    viewCountText: viewsCandidate ? { simpleText: viewsCandidate } : undefined,
                    publishedTimeText: pubCandidate ? { simpleText: pubCandidate } : undefined,
                    thumbnail: node[k].header?.tileHeaderRenderer?.thumbnail,
                    lengthText: node[k].header?.tileHeaderRenderer?.thumbnailOverlays?.[0]?.thumbnailOverlayTimeStatusRenderer?.text,
                  };
                })()
              : node[k];
        const v = videoFromRenderer(inner);
        if (v && !seen.has(v.videoId)) {
          seen.add(v.videoId);
          out.push(v);
        }
      }
    }
    for (const k of Object.keys(node)) {
      if (k === 'videoRenderer' || k === 'compactVideoRenderer' || k === 'gridVideoRenderer' || k === 'playlistVideoRenderer') continue;
      const v = node[k];
      if (v && typeof v === 'object') stack.push(v);
    }
  }
  return out;
}

function findAccountHeader(root: any): AccountProfile | null {
  const stack = [root];
  let steps = 0;
  while (stack.length > 0 && steps < 4000) {
    steps++;
    const node = stack.pop();
    if (!node || typeof node !== 'object') continue;
    if (node.activeAccountHeaderRenderer) {
      const h = node.activeAccountHeaderRenderer;
      return {
        name: readText(h.accountName) || 'YouTube Account',
        handle: readText(h.channelHandle) || readText(h.email) || '',
        avatar: pickBestThumb(h.accountPhoto?.thumbnails),
      };
    }
    if (node.accountItem?.accountName) {
      const h = node.accountItem;
      return {
        name: readText(h.accountName) || 'YouTube Account',
        handle: readText(h.channelHandle) || '',
        avatar: pickBestThumb(h.accountPhoto?.thumbnails),
      };
    }
    if (Array.isArray(node)) {
      for (const el of node) stack.push(el);
    } else {
      for (const k of Object.keys(node)) {
        const v = node[k];
        if (v && typeof v === 'object') stack.push(v);
      }
    }
  }
  return null;
}

async function fetchAccountProfile(accessToken: string): Promise<AccountProfile> {
  try {
    const r = await postInnertube('account/account_menu', {}, accessToken, 'TVHTML5', 8000);
    if (r.ok && r.json) {
      const found = findAccountHeader(r.json);
      if (found) return found;
    }
    const g = await postInnertube('guide', {}, accessToken, 'TVHTML5', 8000);
    if (g.ok && g.json) {
      const found = findAccountHeader(g.json);
      if (found) return found;
    }
  } catch {}
  return { name: 'YouTube Account', handle: '', avatar: '' };
}

// ---------------------------------------------------------------------------
// Stream Decipher & URL Rewrite Helpers
// ---------------------------------------------------------------------------
async function decipherFormatUrl(player: any, fmt: any): Promise<string> {
  if (!fmt) return '';
  const rawUrl = fmt.url ? String(fmt.url) : '';
  const sigCipher = fmt.signatureCipher ? String(fmt.signatureCipher) : '';
  const cipher = fmt.cipher ? String(fmt.cipher) : '';
  const needsCipher = Boolean(sigCipher || cipher);
  if (!rawUrl && !needsCipher) return '';
  if (
    player &&
    typeof player.decipher === 'function' &&
    (needsCipher || rawUrl.includes('&n=') || rawUrl.includes('?n='))
  ) {
    try {
      const dec = await player.decipher(rawUrl || undefined, sigCipher || undefined, cipher || undefined);
      if (dec) return String(dec);
    } catch (err: any) {
      const msg = (err?.message ? String(err.message) : 'unknown').slice(0, 140);
      if (!STATE.decipherWarned.has(msg)) {
        if (STATE.decipherWarned.size > 40) STATE.decipherWarned.clear();
        STATE.decipherWarned.add(msg);
        console.warn('[innertube] decipher failed:', msg);
      }
      if (needsCipher) return '';
    }
  }
  return needsCipher ? '' : rawUrl;
}

function rewriteToProxyVideoplayback(rawUrl: string, clientParam: string): { proxyUrl: string; params: URLSearchParams } | null {
  try {
    const u = new URL(rawUrl);
    if (!/\.googlevideo\.com$/i.test(u.hostname)) return null;
    const qp = new URLSearchParams(u.searchParams);
    qp.set('host', u.hostname);
    if (!qp.get('c')) qp.set('c', clientParam);
    return {
      proxyUrl: `/api/invidious/videoplayback?${qp.toString()}`,
      params: qp,
    };
  } catch {
    return null;
  }
}

function isDubbedAudio(f: any): boolean {
  const name = `${f?.audioTrack?.displayName || ''} ${f?.audioTrack?.id || ''}`.toLowerCase();
  return name.includes('dubbed') || name.includes('auto-dubbed') || name.includes('descriptive');
}

function formatContainerAndEncoding(mimeType: string): { container: string; encoding: string } {
  const ct = (mimeType || '').split(';')[0].trim();
  const container = ct.includes('/') ? ct.split('/')[1] : 'mp4';
  const codecM = /codecs="([^"]+)"/i.exec(mimeType || '');
  return { container, encoding: codecM ? codecM[1] : '' };
}

function xmlEscape(s: string): string {
  return String(s || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

// ---------------------------------------------------------------------------
// Public API (Invidious-compatible response shapes)
// ---------------------------------------------------------------------------
export function getStatsInvidious() {
  return {
    version: '5.0.0-innertube',
    software: {
      name: 'kv-tube-innertube',
      version: '5.0.0',
      branch: 'standalone',
    },
    openRegistrations: false,
    usage: { users: { total: 1, activeHalfyear: 1, activeMonth: 1 } },
  };
}

export async function getVideoInvidious(
  videoId: string,
  region = 'VN',
  hl = 'vi',
  forceFresh = false
): Promise<any> {
  const id = String(videoId || '').trim();
  if (!id) throw new Error('videoId is required');

  const accessToken = await getValidAccessToken();
  const scope = accessToken ? crypto.createHash('sha1').update(accessToken).digest('hex').slice(0, 10) : 'anon';
  const cacheKey = `${id}|${scope}|${region}`;

  if (!forceFresh) {
    const cached = STATE.videoCache.get(cacheKey);
    if (cached && Date.now() - cached.ts < VIDEO_CACHE_TTL_MS) {
      return cached.data;
    }
    const running = STATE.videoInflight.get(cacheKey);
    if (running) return running;
  }

  const job = (async () => {
    const [ytRes, vdRes, nextRes] = await Promise.allSettled([
      getSharedInnertube(),
      getTvVisitorData(),
      postInnertube('next', { videoId: id }, null, 'WEB', 8000, region, hl),
    ]);

    const yt = ytRes.status === 'fulfilled' ? ytRes.value : null;
    let player = yt?.session?.player || null;
    let sts = Number(player?.signature_timestamp || 0) || 0;
    let visitorData = vdRes.status === 'fulfilled' ? vdRes.value : '';

    const attempts: Array<{ clientKind: ClientKind; useAuth: boolean; retryOnReload?: boolean }> = [];
    if (accessToken) {
      attempts.push({ clientKind: 'TV_DOWNGRADED', useAuth: true, retryOnReload: true });
    }
    attempts.push({ clientKind: 'VISIONOS', useAuth: false });
    attempts.push({ clientKind: 'ANDROID_VR', useAuth: false });
    attempts.push({ clientKind: 'TV_DOWNGRADED', useAuth: false });

    let bestPlayerJson: any = null;
    let bestClient: ClientKind = 'TV_DOWNGRADED';
    const reasons: string[] = [];

    for (const att of attempts) {
      let retriedReload = false;
      while (true) {
        try {
          const payload: Record<string, any> = {
            videoId: id,
            contentCheckOk: true,
            racyCheckOk: true,
          };
          if (att.clientKind === 'TV_DOWNGRADED') {
            if (visitorData) payload.context = { client: { visitorData } };
            if (sts > 0) {
              payload.playbackContext = {
                contentPlaybackContext: {
                  html5Preference: 'HTML5_PREF_WANTS',
                  lactMilliseconds: 60000,
                  isInlinePlaybackNoAd: true,
                  signatureTimestamp: sts,
                },
                devicePlaybackCapabilities: { supportsVp9Encoding: true, supportXhr: false },
              };
            }
          }
          const r = await postInnertube(
            'player',
            payload,
            att.useAuth ? accessToken : null,
            att.clientKind,
            9000,
            region,
            hl
          );
          if (!r.ok || !r.json) {
            reasons.push(`${att.clientKind}${att.useAuth ? '+a' : ''}:http${r.status}`);
            break;
          }
          const ps = r.json.playabilityStatus || {};
          const status = ps.status || '';
          if (status && status !== 'OK') {
            if (
              att.retryOnReload &&
              !retriedReload &&
              status === 'UNPLAYABLE' &&
              /reload/i.test(String(ps.reason || ''))
            ) {
              retriedReload = true;
              const [freshYt, freshVd] = await Promise.allSettled([
                getSharedInnertube(true),
                getTvVisitorData(true),
              ]);
              if (freshYt.status === 'fulfilled' && freshYt.value) {
                player = freshYt.value?.session?.player || player;
                sts = Number(player?.signature_timestamp || sts) || sts;
              }
              if (freshVd.status === 'fulfilled' && freshVd.value) {
                visitorData = freshVd.value;
              }
              continue;
            }
            reasons.push(`${att.clientKind}${att.useAuth ? '+a' : ''}:${status}(${String(ps.reason || '').slice(0, 40)})`);
            if (!bestPlayerJson && r.json.videoDetails?.title) {
              bestPlayerJson = r.json;
              bestClient = att.clientKind;
            }
            break;
          }
          if (r.json.streamingData) {
            bestPlayerJson = r.json;
            bestClient = att.clientKind;
            break;
          }
          reasons.push(`${att.clientKind}:no_streaming_data`);
          break;
        } catch (err: any) {
          reasons.push(`${att.clientKind}:err(${String(err?.message || '').slice(0, 40)})`);
          break;
        }
      }
      if (bestPlayerJson?.streamingData && bestPlayerJson.playabilityStatus?.status === 'OK') break;
    }

    // Final fallback: youtubei.js getBasicInfo
    if ((!bestPlayerJson || !bestPlayerJson.streamingData) && yt) {
      try {
        const info = await yt.getBasicInfo(id);
        const sd = info?.streaming_data;
        if (sd) {
          bestPlayerJson = {
            playabilityStatus: { status: 'OK' },
            streamingData: {
              hlsManifestUrl: sd.hls_manifest_url || '',
              formats: Array.isArray(sd.formats) ? sd.formats : [],
              adaptiveFormats: Array.isArray(sd.adaptive_formats) ? sd.adaptive_formats : [],
            },
            videoDetails: {
              title: info.basic_info?.title || '',
              author: info.basic_info?.author || '',
              channelId: info.basic_info?.channel_id || '',
              shortDescription: info.basic_info?.short_description || '',
              lengthSeconds: info.basic_info?.duration || 0,
              viewCount: info.basic_info?.view_count || 0,
              isLiveContent: Boolean(info.basic_info?.is_live),
              thumbnail: { thumbnails: info.basic_info?.thumbnail || [] },
            },
            captions: info.captions,
          };
          bestClient = 'WEB';
        }
      } catch (err: any) {
        reasons.push(`basicInfo:${String(err?.message || '').slice(0, 40)}`);
      }
    }

    if (!bestPlayerJson) {
      throw new Error(`Could not resolve video ${id}: ${reasons.join(', ')}`);
    }

    const vd = bestPlayerJson.videoDetails || {};
    const sd = bestPlayerJson.streamingData || {};
    const mf = bestPlayerJson.microformat?.playerMicroformatRenderer || {};
    const clientParam = CLIENT_PROFILES[bestClient].cParam;

    const rawFormats = Array.isArray(sd.formats) ? sd.formats : [];
    const rawAdaptive = Array.isArray(sd.adaptiveFormats) ? sd.adaptiveFormats : [];

    const formatStreams: any[] = [];
    for (const f of rawFormats) {
      const dec = await decipherFormatUrl(player, f);
      if (!dec) continue;
      const rew = rewriteToProxyVideoplayback(dec, clientParam);
      if (!rew) continue;
      const { container, encoding } = formatContainerAndEncoding(f.mimeType || '');
      formatStreams.push({
        url: rew.proxyUrl,
        itag: String(f.itag || ''),
        type: f.mimeType || 'video/mp4',
        quality: f.quality || '',
        fps: Number(f.fps || 0) || undefined,
        container,
        encoding,
        resolution: f.height ? `${f.height}p` : f.qualityLabel || '',
        qualityLabel: f.qualityLabel || (f.height ? `${f.height}p` : ''),
        size: f.width && f.height ? `${f.width}x${f.height}` : undefined,
      });
    }

    const adaptiveFormats: any[] = [];
    await Promise.all(
      rawAdaptive.map(async (f: any) => {
        if (isDubbedAudio(f)) return;
        const dec = await decipherFormatUrl(player, f);
        if (!dec) return;
        const rew = rewriteToProxyVideoplayback(dec, clientParam);
        if (!rew) return;
        const { container, encoding } = formatContainerAndEncoding(f.mimeType || '');
        const init =
          f.initRange && f.initRange.end
            ? `${f.initRange.start || 0}-${f.initRange.end}`
            : undefined;
        const index =
          f.indexRange && f.indexRange.end
            ? `${f.indexRange.start || 0}-${f.indexRange.end}`
            : undefined;
        adaptiveFormats.push({
          init,
          index,
          bitrate: f.bitrate ? String(f.bitrate) : undefined,
          url: rew.proxyUrl,
          itag: String(f.itag || ''),
          type: f.mimeType || '',
          clen: f.contentLength ? String(f.contentLength) : undefined,
          lmt: f.lastModified ? String(f.lastModified) : undefined,
          projectionType: 0,
          container,
          encoding,
          qualityLabel: f.qualityLabel || undefined,
          resolution: f.height ? `${f.height}p` : undefined,
          audioQuality: f.audioQuality || undefined,
          audioSampleRate: f.audioSampleRate ? Number(f.audioSampleRate) : undefined,
          audioChannels: f.audioChannels ? Number(f.audioChannels) : undefined,
          fps: f.fps ? Number(f.fps) : undefined,
          size: f.width && f.height ? `${f.width}x${f.height}` : undefined,
        });
      })
    );

    const captionTracks =
      bestPlayerJson.captions?.playerCaptionsTracklistRenderer?.captionTracks ||
      bestPlayerJson.captions?.caption_tracks ||
      [];
    const captions = (Array.isArray(captionTracks) ? captionTracks : []).map((c: any) => {
      const lang = String(c.languageCode || c.language_code || 'en');
      const label = readText(c.name) || c.name?.text || lang;
      return {
        label,
        languageCode: lang,
        url: `/api/invidious/api/v1/captions/${encodeURIComponent(id)}?lang=${encodeURIComponent(lang)}&label=${encodeURIComponent(label)}`,
        _baseUrl: c.baseUrl || c.base_url || '',
      };
    });

    const nextJson = nextRes.status === 'fulfilled' && nextRes.value?.ok ? nextRes.value.json : null;
    const nextMeta = nextJson ? extractNextMetadata(nextJson) : null;
    const recommendedVideos = nextJson
      ? extractVideosFromTree(nextJson, 25).filter((v) => v.videoId !== id)
      : [];

    let published = 0;
    if (mf.publishDate) {
      const ts = Math.floor(Date.parse(mf.publishDate) / 1000);
      if (!Number.isNaN(ts) && ts > 0) published = ts;
    }

    const description = vd.shortDescription || nextMeta?.description || '';
    const videoThumbs = mapThumbs(vd.thumbnail?.thumbnails);
    const resolvedTitle = vd.title || nextMeta?.title || '';
    const resolvedAuthor = vd.author || nextMeta?.author || '';
    const resolvedAuthorId = vd.channelId || nextMeta?.authorId || '';
    const resolvedViewCount = Number(vd.viewCount || 0) || nextMeta?.viewCount || 0;
    const resolvedPublishedText = mf.publishDate || nextMeta?.publishedText || '';

    const data = {
      type: 'video',
      title: resolvedTitle,
      videoId: id,
      videoThumbnails:
        videoThumbs.length > 0
          ? videoThumbs
          : [
              { quality: 'maxresdefault', url: `https://i.ytimg.com/vi/${id}/maxresdefault.jpg`, width: 1280, height: 720 },
              { quality: 'hqdefault', url: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`, width: 480, height: 360 },
            ],
      description,
      descriptionHtml: description
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/\n/g, '<br/>'),
      published,
      publishedText: resolvedPublishedText,
      keywords: Array.isArray(vd.keywords) ? vd.keywords : [],
      viewCount: resolvedViewCount,
      likeCount: 0,
      dislikeCount: 0,
      paid: false,
      premium: false,
      isFamilyFriendly: Boolean(mf.isFamilySafe ?? true),
      allowedRegions: [],
      genre: mf.category || '',
      genreUrl: '',
      author: resolvedAuthor,
      authorId: resolvedAuthorId,
      authorUrl: resolvedAuthorId ? `/channel/${resolvedAuthorId}` : '',
      authorThumbnails: nextMeta?.avatarThumbs || [],
      subCountText: nextMeta?.subCountText || '',
      lengthSeconds: Number(vd.lengthSeconds || 0) || 0,
      allowRatings: true,
      rating: 5,
      isListed: true,
      liveNow: Boolean(vd.isLiveContent && vd.isLive),
      isUpcoming: Boolean(vd.isUpcoming),
      dashUrl: `/api/invidious/api/manifest/dash/id/${encodeURIComponent(id)}`,
      hlsUrl: sd.hlsManifestUrl || undefined,
      adaptiveFormats,
      formatStreams,
      captions,
      recommendedVideos,
      _playability: bestPlayerJson.playabilityStatus?.status || 'OK',
      _playabilityReason: bestPlayerJson.playabilityStatus?.reason || '',
    };

    if (adaptiveFormats.length > 0 || formatStreams.length > 0 || data.hlsUrl) {
      putLru(STATE.videoCache, VIDEO_CACHE_MAX, cacheKey, { ts: Date.now(), data });
    }
    return data;
  })().finally(() => {
    STATE.videoInflight.delete(cacheKey);
  });

  STATE.videoInflight.set(cacheKey, job);
  return job;
}

export async function buildDashManifest(videoId: string): Promise<string | null> {
  const video = await getVideoInvidious(videoId);
  const adaptive: any[] = Array.isArray(video?.adaptiveFormats) ? video.adaptiveFormats : [];
  const durationSec = Math.max(0, Number(video?.lengthSeconds || 0));

  const valid = adaptive.filter((f) => f && f.url && f.init && f.index && f.type);
  const videos = valid.filter((f) => String(f.type).startsWith('video/'));
  const audios = valid.filter((f) => String(f.type).startsWith('audio/'));

  if (videos.length === 0 && audios.length === 0) return null;

  const repXml = (f: any, isAudio: boolean) => {
    const id = xmlEscape(f.itag || '0');
    const mime = xmlEscape(String(f.type).split(';')[0].trim());
    const codecs = xmlEscape(f.encoding || '');
    const bw = Math.max(1, Number(f.bitrate || 0) || (isAudio ? 128000 : 1000000));
    const [wStr, hStr] = String(f.size || '').split('x');
    const width = Number(wStr || 0);
    const height = Number(hStr || 0);
    const extraAttrs = isAudio
      ? f.audioSampleRate
        ? ` audioSamplingRate="${Number(f.audioSampleRate)}"`
        : ''
      : `${width > 0 ? ` width="${width}"` : ''}${height > 0 ? ` height="${height}"` : ''}${f.fps ? ` frameRate="${Number(f.fps)}"` : ''}`;
    const audioCh =
      isAudio && f.audioChannels
        ? `<AudioChannelConfiguration schemeIdUri="urn:mpeg:dash:23003:3:audio_channel_configuration:2011" value="${Number(f.audioChannels)}"/>`
        : '';
    return `<Representation id="${id}" mimeType="${mime}"${codecs ? ` codecs="${codecs}"` : ''} bandwidth="${bw}"${extraAttrs}>${audioCh}<BaseURL>${xmlEscape(f.url)}</BaseURL><SegmentBase indexRange="${xmlEscape(f.index)}"><Initialization range="${xmlEscape(f.init)}"/></SegmentBase></Representation>`;
  };

  // Group video reps by mime container (mp4 vs webm) and audio reps similarly
  const vMp4 = videos.filter((f) => f.container === 'mp4');
  const vWebm = videos.filter((f) => f.container === 'webm');
  const aMp4 = audios.filter((f) => f.container === 'mp4');
  const aWebm = audios.filter((f) => f.container === 'webm');

  const sets: string[] = [];
  let setId = 0;
  for (const group of [vMp4, vWebm]) {
    if (group.length > 0) {
      sets.push(
        `<AdaptationSet id="${setId++}" contentType="video" subsegmentAlignment="true" subsegmentStartsWithSAP="1">${group.map((f) => repXml(f, false)).join('')}</AdaptationSet>`
      );
    }
  }
  for (const group of [aMp4, aWebm]) {
    if (group.length > 0) {
      sets.push(
        `<AdaptationSet id="${setId++}" contentType="audio" subsegmentAlignment="true" subsegmentStartsWithSAP="1">${group.map((f) => repXml(f, true)).join('')}</AdaptationSet>`
      );
    }
  }
  if (sets.length === 0) return null;

  return `<?xml version="1.0" encoding="UTF-8"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT${durationSec}S" minBufferTime="PT1.5S" profiles="urn:mpeg:dash:profile:isoff-on-demand:2011"><Period id="0" duration="PT${durationSec}S">${sets.join('')}</Period></MPD>`;
}

export async function resolveLatestVersionParamsLocal(
  videoId: string,
  itag: string
): Promise<URLSearchParams | null> {
  try {
    const video = await getVideoInvidious(videoId);
    const wanted = String(itag || '18');
    const all = [
      ...(Array.isArray(video.formatStreams) ? video.formatStreams : []),
      ...(Array.isArray(video.adaptiveFormats) ? video.adaptiveFormats : []),
    ];
    let pick = all.find((f) => String(f.itag) === wanted && f.url);
    if (!pick) {
      if (wanted === '140' || wanted === '251' || wanted === '250' || wanted === '249') {
        pick = all.find((f) => ['140', '251', '250', '249'].includes(String(f.itag)) && f.url);
      } else {
        pick = all.find((f) => ['18', '22'].includes(String(f.itag)) && f.url) || all.find((f) => f.url);
      }
    }
    if (!pick?.url) return null;
    const u = new URL(pick.url, 'http://local.internal');
    if (!u.searchParams.get('host')) return null;
    return u.searchParams;
  } catch {
    return null;
  }
}

export async function getTrendingInvidious(region = 'VN', type = '', hl = 'vi'): Promise<any[]> {
  const reg = String(region || 'VN').trim().toUpperCase();
  const typeLow = String(type || 'all').trim().toLowerCase();
  const cacheKey = `trending:${reg}:${typeLow}:${hl}`;
  const cached = STATE.apiCache.get(cacheKey);
  if (cached && Date.now() - cached.ts < API_CACHE_TTL_MS) return cached.data;

  const accessToken = await getValidAccessToken();
  const paramsMap: Record<string, string> = {
    music: '4gINGgt5dG1hX2NoYXJ0cw==',
    gaming: '4gIcGhpnYW1pbmdfY29ycHVzX21vc3RfcG9wdWxhcg==',
    movies: '4gIKGgh0cmFpbGVycw==',
  };

  let videos: any[] = [];
  try {
    const payload: Record<string, any> = { browseId: 'FEtrending' };
    if (paramsMap[typeLow]) payload.params = paramsMap[typeLow];
    const r = await postInnertube('browse', payload, accessToken, accessToken ? 'TVHTML5' : 'WEB', 10000, reg, hl);
    if (r.ok && r.json) {
      videos = extractVideosFromTree(r.json, 40);
    }
  } catch {}

  if (videos.length === 0) {
    try {
      const q = typeLow && typeLow !== 'all' ? `${typeLow} trending ${reg}` : `trending ${reg} music`;
      const r = await postInnertube('search', { query: q }, accessToken, 'WEB', 8000, reg, hl);
      if (r.ok && r.json) videos = extractVideosFromTree(r.json, 35);
    } catch {}
  }

  if (videos.length > 0) {
    putLru(STATE.apiCache, API_CACHE_MAX, cacheKey, { ts: Date.now(), data: videos });
  }
  return videos;
}

export async function getPopularInvidious(region = 'VN'): Promise<any[]> {
  return getTrendingInvidious(region, 'all', region === 'VN' ? 'vi' : 'en');
}

export async function getChannelInvidious(channelId: string, hl = 'vi'): Promise<any> {
  const cid = String(channelId || '').trim();
  const cacheKey = `channel:${cid}`;
  const cached = STATE.apiCache.get(cacheKey);
  if (cached && Date.now() - cached.ts < API_CACHE_TTL_MS) return cached.data;

  const accessToken = await getValidAccessToken();
  const r = await postInnertube(
    'browse',
    { browseId: cid },
    accessToken,
    accessToken ? 'TVHTML5' : 'WEB',
    10000,
    'VN',
    hl
  );
  if (!r.ok || !r.json) {
    throw new Error(`Channel lookup failed HTTP ${r.status}`);
  }
  const md = r.json.metadata?.channelMetadataRenderer || {};
  const hdr = r.json.header?.c4TabbedHeaderRenderer || r.json.header?.pageHeaderRenderer || {};
  const videos = extractVideosFromTree(r.json, 30);
  const avatarThumbs = mapThumbs(md.avatar?.thumbnails || hdr.avatar?.thumbnails);
  const bannerThumbs = mapThumbs(hdr.banner?.thumbnails);
  const data = {
    author: md.title || hdr.title || cid,
    authorId: md.externalId || cid,
    authorUrl: `/channel/${md.externalId || cid}`,
    authorBanners: bannerThumbs,
    authorThumbnails: avatarThumbs,
    subCount: parseCountText(readText(hdr.subscriberCountText)),
    totalViews: 0,
    joined: 0,
    autoGenerated: false,
    isFamilyFriendly: Boolean(md.isFamilySafe ?? true),
    description: md.description || '',
    descriptionHtml: (md.description || '').replace(/\n/g, '<br/>'),
    allowedRegions: [],
    tabs: ['videos', 'shorts', 'streams', 'playlists'],
    tags: [],
    latestVideos: videos,
    relatedChannels: [],
  };
  putLru(STATE.apiCache, API_CACHE_MAX, cacheKey, { ts: Date.now(), data });
  return data;
}

export async function getChannelTabInvidious(channelId: string, tab = 'videos'): Promise<any> {
  const ch = await getChannelInvidious(channelId);
  return {
    videos: ch.latestVideos || [],
    continuation: '',
    tab,
  };
}

function findCommentsContinuationToken(root: any): string {
  const stack = [root];
  let steps = 0;
  while (stack.length > 0 && steps < 8000) {
    steps++;
    const node = stack.pop();
    if (!node || typeof node !== 'object') continue;
    if (Array.isArray(node)) {
      for (let i = node.length - 1; i >= 0; i--) stack.push(node[i]);
      continue;
    }
    const sec = node.itemSectionRenderer;
    if (sec?.sectionIdentifier === 'comment-item-section' && Array.isArray(sec.contents)) {
      for (const item of sec.contents) {
        const tok = item?.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token;
        if (tok) return String(tok);
      }
    }
    const ep = node.engagementPanelSectionListRenderer;
    if (ep?.panelIdentifier === 'engagement-panel-comments-section') {
      const epStack = [ep];
      let epSteps = 0;
      while (epStack.length > 0 && epSteps < 1500) {
        epSteps++;
        const n = epStack.pop();
        if (!n || typeof n !== 'object') continue;
        if (Array.isArray(n)) {
          for (let i = n.length - 1; i >= 0; i--) epStack.push(n[i]);
          continue;
        }
        const tok = n.continuationCommand?.token;
        if (tok) return String(tok);
        for (const k of Object.keys(n)) {
          if (n[k] && typeof n[k] === 'object') epStack.push(n[k]);
        }
      }
    }
    for (const k of Object.keys(node)) {
      if (node[k] && typeof node[k] === 'object') stack.push(node[k]);
    }
  }
  return '';
}

export async function getCommentsInvidious(videoId: string): Promise<any> {
  try {
    const nextResp = await postInnertube('next', { videoId }, null, 'WEB', 10000);
    if (nextResp.ok && nextResp.json) {
      const tok = findCommentsContinuationToken(nextResp.json);
      if (tok) {
        const cResp = await postInnertube('next', { continuation: tok }, null, 'WEB', 10000);
        if (cResp.ok && cResp.json) {
          const list: any[] = [];
          const seen = new Set<string>();
          const stack = [cResp.json];
          let steps = 0;
          while (stack.length > 0 && steps < 12000) {
            steps++;
            const node = stack.pop();
            if (!node || typeof node !== 'object') continue;
            if (Array.isArray(node)) {
              for (let i = node.length - 1; i >= 0; i--) stack.push(node[i]);
              continue;
            }
            const cep = node.commentEntityPayload;
            if (cep && typeof cep === 'object') {
              const cid = String(cep.properties?.commentId || '');
              const text = String(cep.properties?.content?.content || '');
              if (text && (!cid || !seen.has(cid))) {
                if (cid) seen.add(cid);
                const authorName = String(cep.author?.displayName || 'User');
                const authorId = String(cep.author?.channelId || '');
                const avatar = normalizeThumbUrl(String(cep.author?.avatarThumbnailUrl || ''));
                const likeText = String(cep.toolbar?.likeCountNotliked || cep.toolbar?.likeCountLiked || '');
                list.push({
                  author: authorName,
                  authorThumbnails: avatar ? [{ url: avatar, width: 88, height: 88 }] : [],
                  authorId,
                  authorUrl: authorId ? `/channel/${authorId}` : '',
                  isEdited: false,
                  isPinned: false,
                  content: text,
                  contentHtml: text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br/>'),
                  published: 0,
                  publishedText: String(cep.properties?.publishedTime || ''),
                  likeCount: parseCountText(likeText),
                  commentId: cid,
                  authorIsChannelOwner: Boolean(cep.author?.isCreator),
                });
              }
            }
            const cr = node.commentRenderer;
            if (cr && typeof cr === 'object') {
              const cid = String(cr.commentId || '');
              const text = readText(cr.contentText);
              if (text && (!cid || !seen.has(cid))) {
                if (cid) seen.add(cid);
                const authorId = String(cr.authorEndpoint?.browseEndpoint?.browseId || '');
                list.push({
                  author: readText(cr.authorText) || 'User',
                  authorThumbnails: mapThumbs(cr.authorThumbnail?.thumbnails),
                  authorId,
                  authorUrl: authorId ? `/channel/${authorId}` : '',
                  isEdited: false,
                  isPinned: Boolean(cr.pinnedCommentBadge),
                  content: text,
                  contentHtml: text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br/>'),
                  published: 0,
                  publishedText: readText(cr.publishedTimeText),
                  likeCount: parseCountText(readText(cr.voteCount)),
                  commentId: cid,
                  authorIsChannelOwner: Boolean(cr.authorIsChannelOwner),
                });
              }
            }
            for (const k of Object.keys(node)) {
              if (node[k] && typeof node[k] === 'object') stack.push(node[k]);
            }
          }
          if (list.length > 0) {
            return { commentCount: list.length, comments: list.slice(0, 60), continuation: '' };
          }
        }
      }
    }
  } catch {}
  try {
    const yt = await getSharedInnertube();
    const comments = await yt.getComments(videoId);
    const list = (comments?.contents || [])
      .slice(0, 40)
      .map((c: any) => ({
        author: c?.comment?.author?.name || 'User',
        authorThumbnails: mapThumbs(c?.comment?.author?.thumbnails),
        authorId: c?.comment?.author?.id || '',
        authorUrl: c?.comment?.author?.id ? `/channel/${c.comment.author.id}` : '',
        isEdited: false,
        isPinned: Boolean(c?.comment?.is_pinned),
        content: c?.comment?.content?.text || '',
        contentHtml: String(c?.comment?.content?.text || '').replace(/\n/g, '<br/>'),
        published: 0,
        publishedText: c?.comment?.published_time || '',
        likeCount: Number(c?.comment?.like_count || 0) || 0,
        commentId: c?.comment?.comment_id || '',
        authorIsChannelOwner: Boolean(c?.comment?.author_is_channel_owner),
      }));
    return { commentCount: list.length, comments: list, continuation: '' };
  } catch {
    return { commentCount: 0, comments: [], continuation: '' };
  }
}

export async function getPlaylistInvidious(playlistId: string): Promise<any> {
  const pid = String(playlistId || '').trim();
  const browseId = pid.startsWith('VL') ? pid : `VL${pid}`;
  const accessToken = await getValidAccessToken();
  const r = await postInnertube('browse', { browseId }, accessToken, accessToken ? 'TVHTML5' : 'WEB', 10000);
  if (!r.ok || !r.json) {
    throw new Error(`Playlist failed HTTP ${r.status}`);
  }
  const md = r.json.metadata?.playlistMetadataRenderer || {};
  const videos = extractVideosFromTree(r.json, 100).map((v, idx) => ({ ...v, index: idx }));
  return {
    title: md.title || pid,
    playlistId: pid,
    author: '',
    authorId: '',
    authorUrl: '',
    authorThumbnails: [],
    description: md.description || '',
    videoCount: videos.length,
    videos,
  };
}

export async function getMixInvidious(rdid: string): Promise<any> {
  const videoId = rdid.startsWith('RD') ? rdid.slice(2) : rdid;
  const accessToken = await getValidAccessToken();
  const r = await postInnertube(
    'next',
    { videoId, playlistId: rdid },
    accessToken,
    accessToken ? 'TVHTML5' : 'WEB',
    8000
  );
  const videos = r.ok && r.json ? extractVideosFromTree(r.json, 40) : [];
  return { title: 'Mix', mixId: rdid, videos };
}

export async function getCaptionWebVtt(videoId: string, lang?: string, label?: string): Promise<string | null> {
  try {
    const video = await getVideoInvidious(videoId);
    const caps: any[] = Array.isArray(video?.captions) ? video.captions : [];
    const pick =
      caps.find((c) => lang && c.languageCode === lang) ||
      caps.find((c) => label && c.label === label) ||
      caps[0];
    if (!pick?._baseUrl) return null;
    const url = pick._baseUrl.includes('fmt=') ? pick._baseUrl : `${pick._baseUrl}&fmt=vtt`;
    const r = await httpsRequest(url, { timeoutMs: 6000 });
    if (r.ok && r.text) return r.text;
    return null;
  } catch {
    return null;
  }
}

export async function getAuthSubscriptionsInvidious(): Promise<any[]> {
  const accessToken = await getValidAccessToken();
  if (!accessToken) return [];
  try {
    const r = await postInnertube('browse', { browseId: 'FEchannels' }, accessToken, 'TVHTML5', 10000);
    if (!r.ok || !r.json) return [];
    const subs: any[] = [];
    const seen = new Set<string>();
    const stack = [r.json];
    let steps = 0;
    while (stack.length > 0 && steps < 6000) {
      steps++;
      const node = stack.pop();
      if (!node || typeof node !== 'object') continue;
      if (node.channelRenderer || node.gridChannelRenderer) {
        const ch = node.channelRenderer || node.gridChannelRenderer;
        const id = ch.channelId;
        if (id && !seen.has(id)) {
          seen.add(id);
          subs.push({
            author: readText(ch.title) || id,
            authorId: id,
            authorUrl: `/channel/${id}`,
            authorThumbnails: mapThumbs(ch.thumbnail?.thumbnails),
          });
        }
      }
      if (Array.isArray(node)) {
        for (const el of node) stack.push(el);
      } else {
        for (const k of Object.keys(node)) {
          const v = node[k];
          if (v && typeof v === 'object') stack.push(v);
        }
      }
    }
    return subs;
  } catch {
    return [];
  }
}

export async function getAuthFeedInvidious(): Promise<any[]> {
  const accessToken = await getValidAccessToken();
  if (!accessToken) return [];
  try {
    const r = await postInnertube('browse', { browseId: 'FEsubscriptions' }, accessToken, 'TVHTML5', 10000);
    if (r.ok && r.json) return extractVideosFromTree(r.json, 50);
  } catch {}
  return [];
}

export async function getAuthHistoryInvidious(): Promise<any[]> {
  const accessToken = await getValidAccessToken();
  if (!accessToken) return [];
  try {
    const r = await postInnertube('browse', { browseId: 'FEhistory' }, accessToken, 'TVHTML5', 10000);
    if (r.ok && r.json) return extractVideosFromTree(r.json, 50);
  } catch {}
  return [];
}
