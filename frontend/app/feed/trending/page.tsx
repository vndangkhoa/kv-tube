'use client';

import { useState, useEffect, useCallback } from 'react';
import VideoCard from '@/app/components/VideoCard';
import InfiniteScrollTrigger from '@/app/components/InfiniteScrollTrigger';
import { VideoData } from '@/app/constants';
import { invidious } from '@/app/services/invidious';
import { getRegionContent, categoryQuery } from '@/app/regionContent';
import { formatRelativeTime } from '@/app/utils';
import {
  IoFlameOutline,
  IoMusicalNotesOutline,
  IoGameControllerOutline,
  IoFilmOutline,
  IoNewspaperOutline,
  IoHardwareChipOutline,
  IoCodeSlashOutline,
  IoFootballOutline,
  IoMicOutline,
  IoHappyOutline,
  IoFastFoodOutline,
  IoPlanetOutline,
} from 'react-icons/io5';

interface TrendingTabConfig {
  id: string;
  label: string;
  icon: React.ReactNode;
  searchQuery?: string;
  description: string;
}

function isUsableFreshVideo(v: any): boolean {
  if (!v || !(v.videoId || v.id) || !v.title) return false;
  if (v.liveNow) return false;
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
  if (v.viewCount === 0 && (v.lengthSeconds === 0 || v.duration === '0:00')) return false;
  return true;
}

// Map a raw Invidious response into the app's VideoData shape.
function mapTrendingItems(items: any[], region: string = 'VN'): VideoData[] {
  const locale = region === 'VN' ? 'vi' : 'en';
  return (Array.isArray(items) ? items : []).map((v: any) => {
    const relTime = formatRelativeTime(v.publishedText || v.upload_date, v.published, locale);
    return {
      id: v.videoId || v.id,
      title: v.title,
      uploader: v.author || v.uploader || v.channelTitle || 'Creator',
      thumbnail:
        v.videoThumbnails?.[0]?.url ||
        v.thumbnail ||
        (v.videoId || v.id ? `https://i.ytimg.com/vi_webp/${v.videoId || v.id}/hq720.webp` : ''),
      duration: v.lengthSeconds
        ? `${Math.floor(v.lengthSeconds / 60)}:${(v.lengthSeconds % 60).toString().padStart(2, '0')}`
        : v.duration || '',
      view_count: v.viewCount ?? v.view_count ?? 0,
      upload_date: relTime || v.publishedText || v.upload_date || '',
      publishedAt: relTime || v.publishedText || '',
      channel_id: v.authorId || v.channel_id || '',
      avatar_url: (() => {
        let a =
          v.authorThumbnails?.[0]?.url ||
          v.authorThumbnails?.[v.authorThumbnails.length - 1]?.url ||
          v.authorThumbnail ||
          v.avatar_url ||
          '';
        if (a.startsWith('//')) return 'https:' + a;
        if (a.startsWith('/ggpht') || a.startsWith('/yt')) return 'https://yt3.ggpht.com' + a;
        if (!a && (v.authorId || v.channel_id)) {
          return `/api/channel-avatar?id=${encodeURIComponent(v.authorId || v.channel_id)}`;
        }
        return a;
      })(),
    };
  });
}

// Map a trending tab to its category key in regionContent.ts so the tab uses a
// region-localized search query instead of the hardcoded English one.
const TAB_CATEGORY_KEYS: Record<string, string> = {
  music: 'Music',
  gaming: 'Gaming',
  movies: 'Movies',
  news: 'News',
  tech: 'Tech',
  coding: 'Coding',
  sports: 'Sports',
  podcasts: 'Podcasts',
  comedy: 'Comedy',
  food: 'Food',
  science: 'Science',
};

// Fetch one page of items for a tab.
async function fetchTabItems(tab: TrendingTabConfig, region: string, pageNum: number): Promise<any[]> {
  if (tab.id === 'now') {
    if (pageNum === 1) {
      const trending = await invidious.getTrending(region);
      const filtered = Array.isArray(trending) ? trending.filter(isUsableTrendingVideo) : [];
      if (filtered.length > 0) return filtered;
    }
    const rc = getRegionContent(region);
    const searchRes = await invidious.search(rc.trending, {
      page: pageNum,
      type: 'video',
      date: 'month',
      sort_by: 'view_count',
      region,
    });
    return Array.isArray(searchRes) ? searchRes.filter(isUsableFreshVideo) : [];
  }
  const categoryKey = TAB_CATEGORY_KEYS[tab.id];
  const query = categoryKey ? categoryQuery(region, categoryKey) : tab.searchQuery || tab.label;
  const searchRes = await invidious.search(query, {
    page: pageNum,
    type: 'video',
    date: 'month',
    sort_by: 'view_count',
    region,
  });
  const filtered = Array.isArray(searchRes) ? searchRes.filter(isUsableFreshVideo) : [];
  if (filtered.length > 0) return filtered;

  // Fallback to past year if monthly trending has few items
  const fallbackRes = await invidious.search(query, {
    page: pageNum,
    type: 'video',
    date: 'year',
    sort_by: 'view_count',
    region,
  });
  return Array.isArray(fallbackRes) ? fallbackRes.filter((v: any) => !v.liveNow) : [];
}

const TRENDING_TABS: TrendingTabConfig[] = [
  {
    id: 'now',
    label: 'Now',
    icon: <IoFlameOutline size={18} />,
    description: 'Discover what the world is watching right now',
  },
  {
    id: 'music',
    label: 'Music',
    icon: <IoMusicalNotesOutline size={18} />,
    searchQuery: 'official music video top hits',
    description: 'Top trending music videos and chart toppers',
  },
  {
    id: 'gaming',
    label: 'Gaming',
    icon: <IoGameControllerOutline size={18} />,
    searchQuery: 'popular gaming walkthrough highlights',
    description: 'Trending gameplay, esports and game releases',
  },
  {
    id: 'movies',
    label: 'Movies & Trailers',
    icon: <IoFilmOutline size={18} />,
    searchQuery: 'official movie trailers teaser trailers',
    description: 'Latest official movie trailers and cinematic teasers',
  },
  {
    id: 'news',
    label: 'News',
    icon: <IoNewspaperOutline size={18} />,
    searchQuery: 'daily news breaking world news',
    description: 'Breaking news and global headlines',
  },
  {
    id: 'tech',
    label: 'Tech & Gadgets',
    icon: <IoHardwareChipOutline size={18} />,
    searchQuery: 'tech gadgets smartphone review technology',
    description: 'Latest gadget reviews, unboxings and tech news',
  },
  {
    id: 'coding',
    label: 'Coding & Dev',
    icon: <IoCodeSlashOutline size={18} />,
    searchQuery: 'software programming web development tutorial',
    description: 'Developer tutorials, coding courses and tech talks',
  },
  {
    id: 'sports',
    label: 'Sports',
    icon: <IoFootballOutline size={18} />,
    searchQuery: 'sports match highlights top plays',
    description: 'Game recaps, top plays and athletic highlights',
  },
  {
    id: 'podcasts',
    label: 'Podcasts',
    icon: <IoMicOutline size={18} />,
    searchQuery: 'popular podcast full episode interview show',
    description: 'Full-length podcast conversations and interviews',
  },
  {
    id: 'comedy',
    label: 'Comedy',
    icon: <IoHappyOutline size={18} />,
    searchQuery: 'stand up comedy sketches funny',
    description: 'Stand-up specials, sketches and viral laughs',
  },
  {
    id: 'food',
    label: 'Food & Cooking',
    icon: <IoFastFoodOutline size={18} />,
    searchQuery: 'cooking recipe street food delicious',
    description: 'Delicious recipes, culinary guides and street eats',
  },
  {
    id: 'science',
    label: 'Science & Cosmos',
    icon: <IoPlanetOutline size={18} />,
    searchQuery: 'science documentary space physics nature',
    description: 'Deep dives into space, physics and the natural world',
  },
];

export default function TrendingPage() {
  const [activeTab, setActiveTab] = useState('now');
  const [regionCode, setRegionCode] = useState('VN');
  const [videos, setVideos] = useState<VideoData[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [page, setPage] = useState(1);
  const [hasMore, setHasMore] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const currentTab = TRENDING_TABS.find((t) => t.id === activeTab) || TRENDING_TABS[0];

  // Initialize and listen to region changes
  useEffect(() => {
    try {
      const saved = localStorage.getItem('kv_region');
      if (saved) setRegionCode(saved);
    } catch {}

    const handleRegionChange = (e: Event) => {
      const region = (e as CustomEvent).detail?.region;
      if (region) {
        setRegionCode(region);
      }
    };
    window.addEventListener('regionchange', handleRegionChange);
    return () => window.removeEventListener('regionchange', handleRegionChange);
  }, []);

  useEffect(() => {
    let cancelled = false;
    async function loadTrending() {
      setLoading(true);
      setError(null);
      setPage(1);
      setHasMore(false);
      try {
        const tab = TRENDING_TABS.find((t) => t.id === activeTab) || TRENDING_TABS[0];

        const items = await fetchTabItems(tab, regionCode, 1);

        if (!cancelled) {
          setVideos(mapTrendingItems(items, regionCode));
          setHasMore(items.length > 0);
        }
      } catch (err: any) {
        if (!cancelled) setError(err.message || 'Failed to load trending videos');
      } finally {
        if (!cancelled) setLoading(false);
      }
    }

    loadTrending();
    return () => {
      cancelled = true;
    };
  }, [activeTab, regionCode]);

  // Load the next page and append (deduped) to the current tab's grid.
  const loadMore = useCallback(async () => {
    if (loadingMore) return;
    setLoadingMore(true);
    try {
      const tab = TRENDING_TABS.find((t) => t.id === activeTab) || TRENDING_TABS[0];
      const nextPage = page + 1;
      const items = await fetchTabItems(tab, regionCode, nextPage);
      const mapped = mapTrendingItems(items, regionCode);
      setVideos((prev) => {
        const seen = new Set(prev.map((v) => v.id));
        return [...prev, ...mapped.filter((v) => !seen.has(v.id))];
      });
      setPage(nextPage);
      setHasMore(items.length >= 20);
    } catch (err) {
      console.error('[Trending] Failed to load more:', err);
    } finally {
      setLoadingMore(false);
    }
  }, [page, regionCode, activeTab, loadingMore]);

  return (
    <div className="kv-page trending-page-container">
      {/* Apple HIG Header */}
      <div className="kv-page-header" style={{ marginBottom: '16px', justifyContent: 'flex-start', gap: '14px' }}>
        <div
          style={{
            width: '46px',
            height: '46px',
            borderRadius: '14px',
            backgroundColor: 'var(--kv-accent-container)',
            color: 'var(--kv-accent)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            flexShrink: 0,
          }}
        >
          {currentTab.icon}
        </div>
        <div>
          <h1 className="kv-page-title">Trending · {currentTab.label}</h1>
          <p className="kv-page-subtitle">{currentTab.description}</p>
        </div>
      </div>

      {/* Apple HIG Scrollable Filter Chips Row */}
      <div className="yt-chips-container" style={{ marginBottom: '20px', top: 'calc(var(--yt-header-height) + var(--kv-safe-top))' }}>
        <div className="yt-chips-scrollable">
          {TRENDING_TABS.map((tab) => {
            const isActive = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`yt-topic-chip ${isActive ? 'active' : ''}`}
                style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}
              >
                {tab.icon}
                <span>{tab.label}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Content Grid */}
      {loading ? (
        <div className="home-video-grid" style={{ padding: 0 }}>
          {Array.from({ length: 12 }).map((_, i) => (
            <div key={i} style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
              <div
                style={{
                  width: '100%',
                  aspectRatio: '16/9',
                  borderRadius: '14px',
                  backgroundColor: 'var(--kv-surface)',
                  animation: 'skeletonPulse 1.5s ease-in-out infinite',
                }}
              />
              <div
                style={{
                  height: '14px',
                  borderRadius: '6px',
                  backgroundColor: 'var(--kv-surface)',
                  width: '80%',
                }}
              />
            </div>
          ))}
        </div>
      ) : error ? (
        <div className="kv-empty-state">
          <p style={{ margin: 0 }}>{error}</p>
          <button
            type="button"
            onClick={() => setActiveTab(activeTab)}
            className="kv-pill-primary"
          >
            Retry
          </button>
        </div>
      ) : videos.length === 0 ? (
        <div className="kv-empty-state">
          <p style={{ margin: 0 }}>No trending videos found in this category.</p>
        </div>
      ) : (
        <>
          <div className="home-video-grid" style={{ padding: 0 }}>
            {videos.map((v) => (
              <VideoCard key={v.id} video={v} />
            ))}
          </div>

          {/* Infinite Scroll Lazy Loading */}
          <InfiniteScrollTrigger
            onLoadMore={loadMore}
            hasMore={hasMore}
            isLoading={loadingMore}
            endMessage="No more trending videos"
          />
        </>
      )}
    </div>
  );
}
