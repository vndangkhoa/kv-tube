'use client';

import { useEffect, useState, useCallback, useRef } from 'react';
import { useSearchParams } from 'next/navigation';
import VideoCard from './components/VideoCard';
import ShortsShelf, { ShortItem } from './components/ShortsShelf';
import ExploreTopicsShelf, { DEFAULT_EXPLORE_TOPICS } from './components/ExploreTopicsShelf';
import SmartSuggestionsShelf from './components/SmartSuggestionsShelf';
import InfiniteScrollTrigger from './components/InfiniteScrollTrigger';
import { VideoData } from './constants';
import { invidious } from './services/invidious';
import { categoryQuery, getRegionContent } from './regionContent';
import { searchVideosClient } from './clientActions';
import { formatRelativeTime, proxiedImageUrl, isShortVideo } from './utils';
import { getHistory, HistoryItem } from './storage';
import { useResponsiveGridCols } from './hooks/useResponsiveGridCols';
import { IoChevronBack, IoChevronForward, IoChevronDown } from 'react-icons/io5';

const CATEGORY_TOPIC_MAP: Record<string, string[]> = {
  Music: [
    'Immersive K-Pop audio',
    'Electronic vibes only',
    'Lo-Fi beats study chill',
    'Acoustic guitar live sessions',
    '80s synthwave retro music',
    'Rock guitar solos',
    'Electropop music hits',
  ],
  'Youth music': [
    'Nhạc trẻ remix thịnh hành',
    'V-Pop acoustic live',
    'Indie Việt hay nhất',
    'Nhạc lofi Việt chill',
    'Ballad Việt Nam',
  ],
  Gaming: [
    'Retro gaming walkthroughs',
    'PC build benchmarks',
    'Speedruns world record',
    'Unreal Engine 5 games',
    'Graphics processing units',
    'Indie game development',
    'Elden Ring boss fights',
  ],
  Electropop: [
    'Synthwave 80s retro',
    'Future bass electronic',
    'Electropop music hits',
    'Electronic vibes only',
  ],
  Mixes: [
    'DJ nonstop remix',
    'Deep house club mix',
    'Chillout sunset mix',
    'Remix trending songs',
  ],
  'Dance-Pop': [
    'Dance pop playlist',
    'Party dance workout',
    'Electronic dance music',
    'Upbeat dance hits',
  ],
  AI: [
    'AI video generation',
    'AI image editing',
    'Deep learning tools',
    'LLM prompt engineering',
    'Autonomous AI agents',
    'Graphics processing units',
  ],
  'Computer Hardware': [
    'Graphics processing units',
    'PC build benchmarks',
    'Windows 11 troubleshooting',
    'Raspberry Pi projects',
    'Smart eyewear',
    'Custom water cooling PC',
  ],
  Podcasts: [
    'Tech interviews podcasts',
    'Deep dive conversations',
    'Self improvement talks',
    'Science tech podcast',
  ],
  Apple: [
    'Apple iPhone tips',
    'MacBook Pro setup',
    'Apple Vision Pro review',
    'iOS features and hidden tricks',
  ],
  News: [
    'Tech industry news',
    'World news breakdown',
    'Science and nature discoveries',
  ],
};

const REGION_MUSIC_TOPICS: Record<string, string[]> = {
  VN: [
    'Nhạc trẻ remix thịnh hành',
    'V-Pop acoustic live',
    'Indie Việt hay nhất',
    'Nhạc lofi Việt chill',
    'Ballad Việt Nam',
    'Rap Việt hot trend',
    'Nhạc acoustic chill thư giãn',
  ],
  JP: [
    'J-Pop 最新 ヒット',
    'アニソン 最新',
    'ボカロ 名曲',
    'シティポップ',
    '邦楽 ロック',
  ],
  KR: [
    'K-POP 인기곡',
    '케이팝 댄스',
    'K-Indie 감성 힐링',
    '한국 힙합 최신',
  ],
  IN: [
    'Hindi songs top hits',
    'Bollywood romantic songs',
    'Punjabi party songs',
    'Indian lofi chill beats',
  ],
};

function getCategoryTopics(categoryId: string, regionCode: string): string[] {
  if ((categoryId === 'Music' || categoryId === 'Youth music') && REGION_MUSIC_TOPICS[regionCode]) {
    return REGION_MUSIC_TOPICS[regionCode];
  }
  return CATEGORY_TOPIC_MAP[categoryId] || DEFAULT_EXPLORE_TOPICS;
}

interface CategoryConfig {
  id: string;
  label: string;
  trendingType?: string;
  searchQuery?: string;
}

// Matching the category pills from the KV-Tube Android Phone App
const CATEGORIES: CategoryConfig[] = [
  { id: 'All', label: 'All' },
  { id: 'Trending', label: 'Trending' },
  { id: 'Music', label: 'Music' },
  { id: 'Gaming', label: 'Gaming' },
  { id: 'News', label: 'News' },
  { id: 'Sports', label: 'Sports', searchQuery: 'sports highlights live matches games' },
  { id: 'Live', label: 'Live' },
  { id: 'Education', label: 'Education', searchQuery: 'education learning course tutorial' },
  { id: 'Comedy', label: 'Comedy', searchQuery: 'comedy funny standup sketches' },
  { id: 'Tech', label: 'Tech', searchQuery: 'tech technology gadgets review' },
  { id: 'Food', label: 'Food', searchQuery: 'food cooking recipes street food' },
  { id: 'Travel', label: 'Travel', searchQuery: 'travel vlog tourism guide explore' },
  { id: 'Fashion', label: 'Fashion', searchQuery: 'fashion style outfit trends' },
  { id: 'Science', label: 'Science', searchQuery: 'science physics astronomy discoveries' },
];

function isUsableFreshVideo(v: any): boolean {
  if (!v || !(v.videoId || v.id) || !v.title) return false;
  if (v.liveNow) return false;
  if (isShortVideo(v)) return false;
  if (v.viewCount === 0 && (v.lengthSeconds === 0 || v.duration === '0:00')) return false;

  const pText = (v.publishedText || v.upload_date || '').toLowerCase();
  if (
    pText.includes('year') ||
    pText.includes('yr') ||
    pText.includes('năm') ||
    pText.includes('سنة') ||
    pText.includes('السنة')
  ) {
    return false;
  }
  if (typeof v.published === 'number' && v.published > 0) {
    const nowSec = Math.floor(Date.now() / 1000);
    if (nowSec - v.published > 120 * 24 * 3600) {
      return false;
    }
  }
  return true;
}

function isUsableTrendingVideo(v: any): boolean {
  if (!v || !(v.videoId || v.id) || !v.title) return false;
  if (v.liveNow) return false;
  if (isShortVideo(v)) return false;
  if (v.viewCount === 0 && (v.lengthSeconds === 0 || v.duration === '0:00')) return false;
  return true;
}

function mapInvidiousVideo(v: any, regionCode: string = 'VN'): VideoData {
  const vidId = v.videoId || v.id || '';
  let thumbUrl = vidId ? `https://i.ytimg.com/vi_webp/${vidId}/hq720.webp` : '';
  if (Array.isArray(v.videoThumbnails) && v.videoThumbnails.length > 0) {
    const best = v.videoThumbnails.find((t: any) =>
      t.quality === 'high' || t.quality === 'maxres' || t.url?.includes('hq720') || t.url?.includes('hqdefault')
    );
    thumbUrl = proxiedImageUrl(best?.url || v.videoThumbnails[0]?.url || thumbUrl, vidId);
  } else if (v.thumbnail && !v.thumbnail.includes('mqdefault.jpg')) {
    thumbUrl = proxiedImageUrl(v.thumbnail, vidId);
  }

  let dur = '';
  if (typeof v.lengthSeconds === 'number' && v.lengthSeconds > 0) {
    const mins = Math.floor(v.lengthSeconds / 60);
    const secs = v.lengthSeconds % 60;
    dur = `${mins}:${secs.toString().padStart(2, '0')}`;
  } else if (v.duration) {
    dur = String(v.duration);
  }

  let avatar =
    v.authorThumbnails?.[0]?.url ||
    v.authorThumbnails?.[v.authorThumbnails.length - 1]?.url ||
    v.authorThumbnail ||
    v.avatar_url ||
    '';
  if (avatar.startsWith('//')) {
    avatar = 'https:' + avatar;
  } else if (avatar.startsWith('/ggpht') || avatar.startsWith('/yt')) {
    avatar = 'https://yt3.ggpht.com' + avatar;
  } else if (!avatar && (v.authorId || v.channel_id)) {
    avatar = `/api/channel-avatar?id=${encodeURIComponent(v.authorId || v.channel_id)}`;
  }

  const locale = regionCode === 'VN' ? 'vi' : 'en';
  const relTime = formatRelativeTime(v.publishedText || v.upload_date, v.published, locale);

  return {
    id: vidId,
    title: v.title || 'Untitled',
    uploader: v.author || v.uploader || v.channelTitle || 'Unknown Creator',
    channel_id: v.authorId || v.channel_id || '',
    thumbnail: thumbUrl,
    duration: dur,
    view_count: v.viewCount ?? v.view_count ?? 0,
    upload_date: relTime || v.publishedText || v.upload_date || '',
    publishedAt: relTime || v.publishedText || '',
    avatar_url: avatar,
  };
}

const HOME_FEED_MEMORY_CACHE = new Map<string, { videos: VideoData[]; ts: number }>();
const HOME_FEED_STORAGE_PREFIX = 'kv_home_feed_v2_';
const HOME_FEED_MAX_AGE_MS = 30 * 60 * 1000;

function getCachedHomeFeed(categoryId: string, regionCode: string): VideoData[] | null {
  const key = `${categoryId}_${regionCode}`;
  const mem = HOME_FEED_MEMORY_CACHE.get(key);
  if (mem && mem.videos.length > 0 && Date.now() - mem.ts < HOME_FEED_MAX_AGE_MS) {
    return mem.videos;
  }
  if (typeof window === 'undefined') return null;
  try {
    const raw = localStorage.getItem(`${HOME_FEED_STORAGE_PREFIX}${key}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (
      parsed &&
      Array.isArray(parsed.videos) &&
      parsed.videos.length > 0 &&
      Date.now() - (parsed.ts || 0) < HOME_FEED_MAX_AGE_MS
    ) {
      HOME_FEED_MEMORY_CACHE.set(key, { videos: parsed.videos, ts: parsed.ts });
      return parsed.videos;
    }
  } catch {}
  return null;
}

function setCachedHomeFeed(categoryId: string, regionCode: string, videos: VideoData[]): void {
  if (!Array.isArray(videos) || videos.length === 0) return;
  const key = `${categoryId}_${regionCode}`;
  const ts = Date.now();
  HOME_FEED_MEMORY_CACHE.set(key, { videos, ts });
  if (typeof window === 'undefined') return;
  try {
    localStorage.setItem(
      `${HOME_FEED_STORAGE_PREFIX}${key}`,
      JSON.stringify({ videos: videos.slice(0, 40), ts })
    );
  } catch {}
}

export default function ClientHomePage() {
  const { videoCols } = useResponsiveGridCols();
  const searchParams = useSearchParams();
  const categoryParam = searchParams.get('category') || 'All';
  const [videos, setVideos] = useState<VideoData[]>([]);
  const [shorts, setShorts] = useState<ShortItem[]>([]);
  const [shortsLoading, setShortsLoading] = useState(true);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [currentCategory, setCurrentCategory] = useState(categoryParam);
  const [regionCode, setRegionCode] = useState('VN');
  const [page, setPage] = useState(1);
  const [hasMore, setHasMore] = useState(true);
  const [showClusterExpanded, setShowClusterExpanded] = useState(false);
  const [activeSubTopic, setActiveSubTopic] = useState('');
  const [clusterVideos, setClusterVideos] = useState<VideoData[]>([]);
  const [clusterLoading, setClusterLoading] = useState(false);
  const [isShelfHidden, setIsShelfHidden] = useState(false);
  const [isSmartShelfHidden, setIsSmartShelfHidden] = useState(false);
  const [historyItems, setHistoryItems] = useState<HistoryItem[]>([]);
  const [dismissedTopics, setDismissedTopics] = useState<string[]>([]);

  // Load preferences and choose dynamic initial subtopic on mount
  useEffect(() => {
    try {
      const hidden = localStorage.getItem('kv_hide_explore_shelf') === 'true';
      setIsShelfHidden(hidden);
      const smartHidden = localStorage.getItem('kv_hide_smart_shelf') === 'true';
      setIsSmartShelfHidden(smartHidden);
      const hist = getHistory(20);
      if (Array.isArray(hist)) setHistoryItems(hist);
      const dismissed: string[] = JSON.parse(localStorage.getItem('kv_dismissed_subtopics') || '[]');
      if (Array.isArray(dismissed)) setDismissedTopics(dismissed);

      const candidateTopics = getCategoryTopics(currentCategory, regionCode)
        .filter((t) => !dismissed.includes(t));

      if (candidateTopics.length > 0) {
        let chosenTopic = '';
        // 1. Try matching with recent watch history
        try {
          const history = JSON.parse(localStorage.getItem('kvtube_history') || '[]');
          if (Array.isArray(history) && history.length > 0) {
            const recentTitles = history
              .slice(0, 15)
              .map((h: any) => (h.title || '').toLowerCase())
              .join(' ');
            const matched = candidateTopics.find((topic) => {
              const words = topic.toLowerCase().split(/\s+/).filter((w: string) => w.length > 3);
              return words.some((w: string) => recentTitles.includes(w));
            });
            if (matched) chosenTopic = matched;
          }
        } catch {}

        // 2. Pick a random candidate topic for fresh variety if no watch history match
        if (!chosenTopic) {
          const randomIndex = Math.floor(Math.random() * candidateTopics.length);
          chosenTopic = candidateTopics[randomIndex];
        }

        setActiveSubTopic(chosenTopic);
      }
    } catch {}
  }, []);

  const currentCategoryTopics = getCategoryTopics(currentCategory, regionCode);
  const availableSubTopics = currentCategoryTopics.filter((t) => !dismissedTopics.includes(t));

  // Sync activeSubTopic if available subtopics change (and activeSubTopic was set but no longer valid)
  useEffect(() => {
    if (activeSubTopic && availableSubTopics.length > 0 && !availableSubTopics.includes(activeSubTopic)) {
      setActiveSubTopic(availableSubTopics[0]);
    }
  }, [availableSubTopics, activeSubTopic]);

  // Fetch videos for the inline Explore Topics cluster (deferred slightly & low priority so main feed paints first)
  useEffect(() => {
    if (isShelfHidden || !activeSubTopic) return;
    let cancelled = false;
    setClusterLoading(true);

    const timer = setTimeout(() => {
      searchVideosClient(activeSubTopic, 14, 'low')
        .then((items) => {
          if (!cancelled) {
            setClusterVideos(items || []);
            setClusterLoading(false);
          }
        })
        .catch((err) => {
          console.warn('[ExploreTopicsShelf] Failed to fetch cluster videos:', err);
          if (!cancelled) setClusterLoading(false);
        });
    }, 180);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [activeSubTopic, isShelfHidden]);

  const handleSelectSubTopic = (subTopic: string) => {
    setActiveSubTopic(subTopic);
  };

  const handleHideShelf = () => {
    setIsShelfHidden(true);
    try {
      localStorage.setItem('kv_hide_explore_shelf', 'true');
    } catch {}
  };

  const handleHideSmartShelf = () => {
    setIsSmartShelfHidden(true);
    try {
      localStorage.setItem('kv_hide_smart_shelf', 'true');
    } catch {}
  };

  const handleDismissTopic = (topic: string) => {
    const updated = [...dismissedTopics, topic];
    setDismissedTopics(updated);
    try {
      localStorage.setItem('kv_dismissed_subtopics', JSON.stringify(updated));
    } catch {}
    const remaining = availableSubTopics.filter((t) => t !== topic);
    if (remaining.length > 0) {
      setActiveSubTopic(remaining[0]);
    }
  };

  const chipsRef = useRef<HTMLDivElement>(null);
  const [canScrollLeft, setCanScrollLeft] = useState(false);
  const [canScrollRight, setCanScrollRight] = useState(true);

  const checkScroll = () => {
    if (chipsRef.current) {
      const { scrollLeft, scrollWidth, clientWidth } = chipsRef.current;
      setCanScrollLeft(scrollLeft > 10);
      setCanScrollRight(scrollLeft + clientWidth < scrollWidth - 10);
    }
  };

  const scrollChips = (dir: 'left' | 'right') => {
    if (chipsRef.current) {
      const amount = dir === 'left' ? -260 : 260;
      chipsRef.current.scrollBy({ left: amount, behavior: 'smooth' });
      setTimeout(checkScroll, 300);
    }
  };

  // Sync state with URL parameter
  useEffect(() => {
    if (categoryParam) {
      setCurrentCategory(categoryParam);
    }
  }, [categoryParam]);

  // Initialize and listen to region changes
  useEffect(() => {
    try {
      const saved = localStorage.getItem('kv_region');
      if (saved) setRegionCode(saved);
    } catch {}

    const handleRegionChange = (e: any) => {
      if (e.detail?.region) {
        setRegionCode(e.detail.region);
      }
    };
    window.addEventListener('regionchange', handleRegionChange);
    return () => window.removeEventListener('regionchange', handleRegionChange);
  }, []);

  // Fetch real YouTube Shorts for the home Shorts shelf (session-cached + authentic sequence API first)
  useEffect(() => {
    let cancelled = false;
    const cacheKey = `kv_home_shorts_v4_${regionCode}`;
    let hasCached = false;
    try {
      const cached = sessionStorage.getItem(cacheKey);
      if (cached) {
        const parsed = JSON.parse(cached);
        if (Array.isArray(parsed) && parsed.length > 0) {
          setShorts(parsed);
          setShortsLoading(false);
          hasCached = true;
        }
      }
    } catch {}
    if (!hasCached) {
      setShortsLoading(true);
    }

    const timer = setTimeout(async () => {
      try {
        let mapped: ShortItem[] = [];
        let fromAuthenticFeed = false;

        // 1. Primary: authentic YouTube Shorts sequence feed
        try {
          const res = await fetch(`/api/shorts/feed?region=${encodeURIComponent(regionCode)}`);
          if (res.ok) {
            const data = await res.json();
            if (Array.isArray(data.shorts) && data.shorts.length > 0) {
              fromAuthenticFeed = true;
              mapped = data.shorts.slice(0, 16).map((s: any, i: number) => ({
                id: s.id,
                title: s.title || 'YouTube Short',
                uploader: s.uploader || '',
                thumbnail: s.thumbnail || `https://i.ytimg.com/vi/${s.id}/frame0.jpg`,
                fallbackThumbnail: s.fallbackThumbnail || `https://i.ytimg.com/vi/${s.id}/hq720.jpg`,
                view_count: typeof s.view_count === 'number' ? s.view_count : undefined,
                isNew: i === 0 || i === 4,
              }));
            }
          }
        } catch {}

        // 2. Strict Invidious fallback (only real short-duration videos)
        if (mapped.length === 0) {
          const query = regionCode === 'VN' ? '#shorts việt nam' : '#shorts trending';
          const items = await invidious.search(query, {
            page: 1,
            type: 'video',
            duration: 'short',
            region: regionCode,
            priority: 'low',
          });

          if (Array.isArray(items) && items.length > 0) {
            const strictShorts = items.filter((v: any) => {
              const vidId = v.videoId || v.id;
              return (
                vidId &&
                typeof v.lengthSeconds === 'number' &&
                v.lengthSeconds >= 4 &&
                v.lengthSeconds <= 65
              );
            });

            mapped = strictShorts.slice(0, 16).map((v: any, i: number) => {
              const vidId = v.videoId || v.id;
              return {
                id: vidId,
                title: v.title,
                uploader: v.author || v.uploader || '',
                thumbnail: `https://i.ytimg.com/vi/${vidId}/hq720.jpg`,
                fallbackThumbnail: `https://i.ytimg.com/vi/${vidId}/hqdefault.jpg`,
                view_count: v.viewCount ?? v.view_count,
                isNew: i === 0 || i === 4,
              };
            });
          }
        }

        if (!cancelled && mapped.length > 0) {
          setShorts(mapped);
          if (fromAuthenticFeed) {
            try {
              sessionStorage.setItem(cacheKey, JSON.stringify(mapped));
            } catch {}
          }
        }
      } catch (err) {
        console.error('Failed to load shorts for shelf:', err);
      } finally {
        if (!cancelled) setShortsLoading(false);
      }
    }, 240);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [regionCode]);

  // Fetch videos for selected category directly via Invidious backend with progressive first-paint callback
  const fetchFeed = useCallback(
    async (
      categoryId: string,
      pageNum: number,
      onPartial?: (partial: VideoData[]) => void
    ): Promise<VideoData[]> => {
      const cat = CATEGORIES.find((c) => c.id === categoryId) || CATEGORIES[0];
      const rc = getRegionContent(regionCode);

      try {
        let items: any[] = [];

        if (cat.id === 'All' && pageNum > 1) {
          items = await invidious.search(rc.trending, {
            page: pageNum,
            type: 'video',
            region: regionCode,
            date: 'month',
            sort_by: 'upload_date',
          });
          if (Array.isArray(items)) {
            items = items.filter(isUsableFreshVideo);
          }
          if (!items || items.length === 0) {
            items = await invidious.search(rc.trending, {
              page: pageNum,
              type: 'video',
              region: regionCode,
              date: 'month',
              sort_by: 'view_count',
            });
            if (Array.isArray(items)) {
              items = items.filter(isUsableFreshVideo);
            }
          }
        } else if (cat.id === 'All') {
          let emittedPartial = false;
          const emitPartialIfReady = (rawList: any[], filterFn: (v: any) => boolean) => {
            if (emittedPartial || !onPartial || !Array.isArray(rawList)) return;
            const usable = rawList.filter(filterFn);
            if (usable.length >= 6) {
              emittedPartial = true;
              onPartial(usable.slice(0, 24).map((v) => mapInvidiousVideo(v, regionCode)));
            }
          };

          const pLatest = invidious
            .search(rc.trending, {
              page: 1,
              type: 'video',
              region: regionCode,
              date: 'month',
              sort_by: 'upload_date',
            })
            .then((res) => {
              emitPartialIfReady(res, isUsableFreshVideo);
              return res;
            });

          const pPopular = invidious
            .search(rc.trending, {
              page: 1,
              type: 'video',
              region: regionCode,
              date: 'month',
              sort_by: 'view_count',
            })
            .then((res) => {
              emitPartialIfReady(res, isUsableFreshVideo);
              return res;
            });

          const pTrending = invidious.getTrending(regionCode).then((res) => {
            emitPartialIfReady(res, isUsableTrendingVideo);
            return res;
          });

          const [latestRes, popularRes, trendingRes] = await Promise.allSettled([
            pLatest,
            pPopular,
            pTrending,
          ]);
          const latest =
            latestRes.status === 'fulfilled'
              ? (latestRes.value || []).filter(isUsableFreshVideo)
              : [];
          const popular =
            popularRes.status === 'fulfilled'
              ? (popularRes.value || []).filter(isUsableFreshVideo)
              : [];
          const trendingNow =
            trendingRes.status === 'fulfilled'
              ? (trendingRes.value || []).filter(isUsableTrendingVideo)
              : [];

          const seen = new Set<string>();
          const merged: any[] = [];
          let li = 0;
          let pi = 0;
          let ti = 0;
          const total = latest.length + popular.length + trendingNow.length;
          const targetCount = Math.min(total, 40);

          while (merged.length < targetCount) {
            for (let k = 0; k < 2 && li < latest.length; k++) {
              const id = latest[li].videoId || latest[li].id;
              if (id && !seen.has(id)) {
                seen.add(id);
                merged.push(latest[li]);
              }
              li++;
            }
            if (pi < popular.length) {
              const id = popular[pi].videoId || popular[pi].id;
              if (id && !seen.has(id)) {
                seen.add(id);
                merged.push(popular[pi]);
              }
              pi++;
            }
            if (ti < trendingNow.length) {
              const id = trendingNow[ti].videoId || trendingNow[ti].id;
              if (id && !seen.has(id)) {
                seen.add(id);
                merged.push(trendingNow[ti]);
              }
              ti++;
            }
            if (li >= latest.length && pi >= popular.length && ti >= trendingNow.length) break;
          }
          items = merged;
        } else if (cat.id === 'Live') {
          const localizedQuery = rc.categories['Live'] || 'live stream';
          items = await invidious.search(localizedQuery, {
            page: pageNum,
            type: 'video',
            region: regionCode,
            features: 'live',
          });
          if (!items || items.length === 0) {
            items = await invidious.search(localizedQuery, {
              page: pageNum,
              type: 'video',
              region: regionCode,
            });
          }
          if (Array.isArray(items)) {
            items = items.filter((v: any) => (v.videoId || v.id) && v.title);
          }
        } else {
          const localizedQuery =
            rc.categories[cat.id] || cat.searchQuery || categoryQuery(regionCode, cat.id);

          items = await invidious.search(localizedQuery, {
            page: pageNum,
            type: 'video',
            region: regionCode,
          });
          if (Array.isArray(items)) {
            const fresh = items.filter(isUsableFreshVideo);
            items =
              fresh.length >= 4
                ? fresh
                : items.filter((v: any) => (v.videoId || v.id) && v.title && !v.liveNow);
          }
        }

        const mapped = items.map((v) => mapInvidiousVideo(v, regionCode));
        if (pageNum === 1 && mapped.length > 0) {
          setCachedHomeFeed(categoryId, regionCode, mapped);
        }
        return mapped;
      } catch (err) {
        console.error('Error in fetchFeed:', err);
        return [];
      }
    },
    [regionCode]
  );

  // Load feed on category or region change (0ms instant paint from SWR cache + progressive streaming)
  useEffect(() => {
    let cancelled = false;
    setPage(1);
    setHasMore(true);

    const cached = getCachedHomeFeed(currentCategory, regionCode);
    const hasWarmCache = Boolean(cached && cached.length > 0);
    if (hasWarmCache && cached) {
      setVideos(cached);
      setLoading(false);
    } else {
      setLoading(true);
    }

    fetchFeed(currentCategory, 1, (partialVideos) => {
      if (!cancelled && !hasWarmCache && partialVideos.length > 0) {
        setVideos(partialVideos);
        setLoading(false);
      }
    })
      .then((res) => {
        if (!cancelled) {
          if (res.length > 0) {
            setVideos(res);
            setLoading(false);
            // Gently warm the #1 video in background after feed settles
            if (res[0]?.id) {
              setTimeout(() => invidious.prefetchVideo(res[0].id, { priority: 'low', includeDetails: false }), 500);
            }
          } else if (!hasWarmCache) {
            setVideos([]);
            setLoading(false);
            setHasMore(false);
          }
        }
      })
      .catch(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [currentCategory, regionCode, fetchFeed]);

  const handleLoadMore = useCallback(async () => {
    if (loadingMore || !hasMore) return;
    setLoadingMore(true);
    const nextPage = page + 1;
    try {
      const newVideos = await fetchFeed(currentCategory, nextPage);
      if (newVideos.length > 0) {
        let addedCount = 0;
        setVideos((prev) => {
          const existingIds = new Set(prev.map((v) => v.id));
          const filtered = newVideos.filter((v) => !existingIds.has(v.id));
          addedCount = filtered.length;
          return [...prev, ...filtered];
        });
        setPage(nextPage);
        if (addedCount === 0) setHasMore(false);
      } else {
        setHasMore(false);
      }
    } catch (err) {
      console.error('[HomePage] Failed to load more videos:', err);
    } finally {
      setLoadingMore(false);
    }
  }, [loadingMore, hasMore, page, fetchFeed, currentCategory]);

  const handleCategoryClick = (catId: string) => {
    setCurrentCategory(catId);
    const url = new URL(window.location.href);
    url.searchParams.set('category', catId);
    window.history.pushState({}, '', url);

    const nextTopics = getCategoryTopics(catId, regionCode).filter(
      (t) => !dismissedTopics.includes(t)
    );
    if (nextTopics.length > 0) {
      setActiveSubTopic(nextTopics[0]);
    }
  };

  return (
    <div className="home-page-container">
      {/* Category Pills / Topic Chips Row matching YouTube */}
      <div className="yt-chips-container">
        {canScrollLeft && (
          <div className="yt-chips-arrow-wrapper left">
            <button
              type="button"
              className="yt-chips-arrow-btn"
              onClick={() => scrollChips('left')}
              title="Previous"
            >
              <IoChevronBack size={18} />
            </button>
          </div>
        )}

        <div
          ref={chipsRef}
          onScroll={checkScroll}
          className="yt-chips-scrollable"
        >
          {CATEGORIES.map((cat) => {
            const isActive = currentCategory === cat.id;
            return (
              <button
                key={cat.id}
                type="button"
                onClick={() => handleCategoryClick(cat.id)}
                className={`yt-topic-chip ${isActive ? 'active' : ''}`}
              >
                <span>{cat.label}</span>
              </button>
            );
          })}
        </div>

        {canScrollRight && (
          <div className="yt-chips-arrow-wrapper right">
            <button
              type="button"
              className="yt-chips-arrow-btn"
              onClick={() => scrollChips('right')}
              title="Next"
            >
              <IoChevronForward size={18} />
            </button>
          </div>
        )}
      </div>

      {/* Videos Grid with YouTube Shorts Shelf interweaved */}
      {loading ? (
        <div className="home-video-grid">
          {Array.from({ length: 12 }).map((_, i) => (
            <div key={i} className="yt-skeleton-card">
              <div className="yt-skeleton-thumb" />
              <div className="yt-skeleton-meta">
                <div className="yt-skeleton-avatar" />
                <div className="yt-skeleton-lines">
                  <div className="yt-skeleton-line title" />
                  <div className="yt-skeleton-line sub" />
                </div>
              </div>
            </div>
          ))}
        </div>
      ) : videos.length === 0 ? (
        <div className="yt-no-videos">
          <h3>No videos found</h3>
          <p>Select another category or refresh.</p>
          <button
            onClick={() => handleCategoryClick('All')}
            className="yt-reload-btn"
          >
            Go to All
          </button>
        </div>
      ) : (
        <>
          {/* Smart Suggestions Shelf based on watch history (top of main page) */}
          {page === 1 && currentCategory === 'All' && !isSmartShelfHidden && historyItems.length > 0 && (
            <SmartSuggestionsShelf
              historyItems={historyItems}
              onHideShelf={handleHideSmartShelf}
            />
          )}

          {/* Row 1: Top video cards (first 2 cards elevated for LCP) */}
          <div className="home-video-grid">
            {videos.slice(0, videoCols).map((v, idx) => (
              <VideoCard key={v.id} video={v} priority={idx < 2} />
            ))}
          </div>

          {/* Explore More Topics in-feed shelf (matching screenshot) */}
          {page === 1 && !isShelfHidden && availableSubTopics.length > 0 && (
            <>
              <ExploreTopicsShelf
                topics={availableSubTopics}
                activeTopic={activeSubTopic}
                onSelectTopic={handleSelectSubTopic}
                onHideShelf={handleHideShelf}
                onDismissTopic={handleDismissTopic}
              />

              {/* Row 2: Cluster video cards */}
              <div className="home-video-grid">
                {clusterLoading || !activeSubTopic ? (
                  Array.from({ length: videoCols }).map((_, i) => (
                    <div key={`cluster-skel-${i}`} className="yt-skeleton-card">
                      <div className="yt-skeleton-thumb" />
                      <div className="yt-skeleton-meta">
                        <div className="yt-skeleton-avatar" />
                        <div className="yt-skeleton-lines">
                          <div className="yt-skeleton-line title" />
                          <div className="yt-skeleton-line sub" />
                        </div>
                      </div>
                    </div>
                  ))
                ) : clusterVideos.length > 0 ? (
                  clusterVideos.slice(0, showClusterExpanded ? videoCols * 2 : videoCols).map((v) => (
                    <VideoCard key={`cluster-${v.id}`} video={v} />
                  ))
                ) : (
                  videos.slice(videoCols, videoCols * 2).map((v) => (
                    <VideoCard key={`cluster-fallback-${v.id}`} video={v} />
                  ))
                )}
              </div>

              {/* Inline Show More Cluster Divider */}
              {(clusterVideos.length > videoCols || (!clusterLoading && videos.length > videoCols * 2)) && (
                <div className="yt-cluster-divider">
                  <div className="yt-cluster-line" />
                  <button
                    type="button"
                    className="yt-cluster-show-more-btn"
                    onClick={() => setShowClusterExpanded(!showClusterExpanded)}
                  >
                    <span>{showClusterExpanded ? 'Show fewer' : 'Show more'}</span>
                    <IoChevronDown
                      size={18}
                      style={{
                        transform: showClusterExpanded ? 'rotate(180deg)' : 'none',
                        transition: 'transform 0.2s',
                      }}
                    />
                  </button>
                  <div className="yt-cluster-line" />
                </div>
              )}
            </>
          )}

          {/* YouTube Shorts Shelf */}
          {page === 1 && <ShortsShelf shorts={shorts} loading={shortsLoading} />}

          {/* Row 3 onwards: Regular video cards (offscreen cards use content-visibility: auto) */}
          <div className="home-video-grid">
            {videos.slice(videoCols).map((v, idx) => (
              <VideoCard key={v.id} video={v} deferred={idx >= 6} />
            ))}
          </div>

          {/* Infinite Scroll Lazy Loading */}
          <InfiniteScrollTrigger
            onLoadMore={handleLoadMore}
            hasMore={hasMore}
            isLoading={loadingMore}
            endMessage="No more videos"
          />
        </>
      )}
    </div>
  );
}