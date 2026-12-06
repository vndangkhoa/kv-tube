'use client';

import { useState, useEffect, useCallback, use } from 'react';
import Link from 'next/link';
import { invidious, InvidiousChannel } from '../../services/invidious';
import VideoCard from '../../components/VideoCard';
import LoadingSpinner from '../../components/LoadingSpinner';
import { VideoData } from '../../constants';
import { formatRelativeTime } from '../../utils';
import { isSubscribed, toggleSubscription } from '../../storage';
import {
  IoVideocamOutline,
  IoFlashOutline,
  IoRadioOutline,
  IoListOutline,
  IoChatbubblesOutline,
  IoSearchOutline,
  IoCheckmarkCircle,
  IoPersonAddOutline,
  IoCheckmark,
} from 'react-icons/io5';

type ChannelTab = 'videos' | 'shorts' | 'streams' | 'playlists' | 'community' | 'search';

function formatSubscribers(count: number): string {
  if (!count) return '';
  if (count >= 1000000) return (count / 1000000).toFixed(2) + 'M subscribers';
  if (count >= 1000) return (count / 1000).toFixed(1) + 'K subscribers';
  return count + ' subscribers';
}

function mapInvidiousVideo(v: any, authorName: string): VideoData {
  const vidId = v.videoId || v.id || '';
  const thumbs = v.videoThumbnails;
  let thumbUrl = vidId ? `https://i.ytimg.com/vi_webp/${vidId}/hq720.webp` : '';
  if (Array.isArray(thumbs) && thumbs.length > 0) {
    const best = thumbs.find((t: any) =>
      t.quality === 'high' || t.quality === 'maxres' || t.url?.includes('hq720') || t.url?.includes('hqdefault')
    );
    thumbUrl = best?.url || thumbs[0]?.url || thumbUrl;
  }

  let dur = '';
  if (typeof v.lengthSeconds === 'number' && v.lengthSeconds > 0) {
    const mins = Math.floor(v.lengthSeconds / 60);
    const secs = v.lengthSeconds % 60;
    dur = `${mins}:${secs.toString().padStart(2, '0')}`;
  }

  const relTime = formatRelativeTime(v.publishedText, v.published);

  return {
    id: vidId,
    title: v.title || 'Untitled',
    uploader: v.author || authorName || 'Creator',
    channel_id: v.authorId || '',
    thumbnail: thumbUrl,
    duration: dur,
    view_count: v.viewCount ?? v.view_count ?? 0,
    upload_date: relTime || v.publishedText || '',
    publishedAt: relTime || v.publishedText || '',
  };
}

export default function ChannelPage({ params }: { params: Promise<{ id: string }> }) {
  const resolvedParams = use(params);
  const channelId = decodeURIComponent(resolvedParams.id);

  const [channel, setChannel] = useState<InvidiousChannel | null>(null);
  const [activeTab, setActiveTab] = useState<ChannelTab>('videos');
  const [tabItems, setTabItems] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [tabLoading, setTabLoading] = useState(false);
  const [subscribed, setSubscribed] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [sortVideos, setSortVideos] = useState<'newest' | 'popular' | 'oldest'>('newest');

  // Load Channel Details
  useEffect(() => {
    let active = true;
    async function load() {
      setLoading(true);
      try {
        const info = await invidious.getChannel(channelId);
        if (active && info) {
          setChannel(info);
          setSubscribed(isSubscribed(channelId));
        }
      } catch (e) {
        console.error('[Channel] Failed to load channel:', e);
      } finally {
        if (active) setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
    };
  }, [channelId]);

  // Load Tab Content
  const loadTabContent = useCallback(async (tab: ChannelTab, sort: 'newest' | 'popular' | 'oldest', query?: string) => {
    setTabLoading(true);
    try {
      if (tab === 'videos') {
        const res = await invidious.getChannelVideos(channelId, undefined, sort);
        const list = Array.isArray(res) ? res : res?.videos || [];
        setTabItems(list);
      } else if (tab === 'shorts') {
        const res = await invidious.getChannelShorts(channelId);
        const list = Array.isArray(res) ? res : res?.videos || [];
        setTabItems(list);
      } else if (tab === 'streams') {
        const res = await invidious.getChannelStreams(channelId);
        const list = Array.isArray(res) ? res : res?.videos || [];
        setTabItems(list);
      } else if (tab === 'playlists') {
        const res = await invidious.getChannelPlaylists(channelId);
        const list = Array.isArray(res) ? res : res?.playlists || [];
        setTabItems(list);
      } else if (tab === 'community') {
        const res = await invidious.getChannelCommunity(channelId);
        const list = Array.isArray(res) ? res : res?.comments || [];
        setTabItems(list);
      } else if (tab === 'search' && query) {
        const res = await invidious.searchChannel(channelId, query);
        const list = Array.isArray(res) ? res : res?.videos || [];
        setTabItems(list);
      }
    } catch (e) {
      console.warn(`[Channel] Tab ${tab} load error:`, e);
      setTabItems([]);
    } finally {
      setTabLoading(false);
    }
  }, [channelId]);

  useEffect(() => {
    if (activeTab !== 'search') {
      loadTabContent(activeTab, sortVideos);
    }
  }, [activeTab, sortVideos, loadTabContent]);

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (searchQuery.trim()) {
      setActiveTab('search');
      loadTabContent('search', sortVideos, searchQuery.trim());
    }
  };

  const handleSubscribeToggle = () => {
    if (!channel) return;
    const next = toggleSubscription({
      channelId,
      channelName: channel.author,
      channelAvatar: channel.authorThumbnails?.[channel.authorThumbnails.length - 1]?.url || '',
    });
    setSubscribed(next);
    if (next) {
      invidious.pushSubscriptionToInvidious(channelId).catch(() => {});
    }
  };

  if (loading) {
    return (
      <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
        <LoadingSpinner text="Loading channel & uploads..." />
      </div>
    );
  }

  if (!channel) {
    return (
      <div style={{ padding: '80px 24px', textAlign: 'center', color: 'var(--yt-text-secondary)' }}>
        <h2>Channel Not Found</h2>
        <p>Could not load channel details from Invidious instance.</p>
        <Link
          href="/"
          style={{
            display: 'inline-block',
            marginTop: '16px',
            padding: '10px 20px',
            borderRadius: '20px',
            backgroundColor: 'var(--md-sys-color-primary, var(--yt-blue))',
            color: '#fff',
            textDecoration: 'none',
            fontWeight: 600,
          }}
        >
          Return Home
        </Link>
      </div>
    );
  }

  const bannerUrl = channel.authorBanners?.[channel.authorBanners.length - 1]?.url;
  const rawAvatar =
    channel.authorThumbnails?.[channel.authorThumbnails.length - 1]?.url ||
    channel.authorThumbnails?.[0]?.url ||
    (channelId ? `/api/channel-avatar?id=${encodeURIComponent(channelId)}` : '');
  const avatarUrl = rawAvatar
    ? rawAvatar.includes('googleusercontent.com') || rawAvatar.includes('ggpht.com')
      ? rawAvatar.startsWith('//')
        ? 'https:' + rawAvatar
        : rawAvatar
      : rawAvatar.startsWith('http')
        ? `/api/proxy?url=${encodeURIComponent(rawAvatar)}`
        : rawAvatar
    : '';

  return (
    <div style={{ maxWidth: '1760px', margin: '0 auto', paddingBottom: '72px' }}>
      {/* Banner */}
      {bannerUrl && (
        <div className="channel-banner" style={{ position: 'relative' }}>
          <div
            style={{
              width: '100%',
              height: 'clamp(120px, 17vw, 220px)',
              backgroundImage: `linear-gradient(to top, rgba(11,11,13,0.45), transparent 60%), url(${bannerUrl})`,
              backgroundSize: 'cover',
              backgroundPosition: 'center',
              backgroundColor: 'var(--kv-surface)',
              borderRadius: 'var(--kv-radius-card)',
              border: '1px solid var(--kv-border)',
            }}
          />
        </div>
      )}

      {/* Channel Header Info */}
      <div className="channel-header" style={{ maxWidth: '1440px', margin: '20px auto 0', padding: '0 24px' }}>
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: '20px',
            width: '100%',
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '18px', minWidth: 0 }}>
            <div
              className="channel-avatar"
              style={{
                width: '84px',
                height: '84px',
                backgroundColor: 'var(--kv-surface-elevated)',
                color: 'var(--kv-text-primary)',
                fontWeight: 700,
                fontSize: '30px',
                position: 'relative',
                flexShrink: 0,
                border: '2px solid var(--kv-border-strong)',
              }}
            >
              <span>{channel.author[0]?.toUpperCase() || 'C'}</span>
              {avatarUrl && (
                <img
                  src={avatarUrl}
                  alt={channel.author}
                  loading="lazy"
                  decoding="async"
                  onError={(e) => {
                    const img = e.currentTarget as HTMLImageElement;
                    if (channelId && !img.src.includes('/api/channel-avatar?id=')) {
                      img.src = `/api/channel-avatar?id=${encodeURIComponent(channelId)}`;
                    } else {
                      img.style.display = 'none';
                    }
                  }}
                  style={{
                    position: 'absolute',
                    inset: 0,
                    width: '100%',
                    height: '100%',
                    objectFit: 'cover',
                    borderRadius: '50%',
                  }}
                />
              )}
            </div>

            <div style={{ minWidth: 0 }}>
              <h1 className="channel-name" style={{ fontSize: 'clamp(22px, 2.5vw, 30px)', margin: '0 0 6px' }}>
                {channel.author}
              </h1>
              <div className="channel-stats" style={{ marginBottom: 0 }}>
                <span>{formatSubscribers(channel.subCount)}</span>
                {channel.totalViews > 0 && (
                  <>
                    <span>•</span>
                    <span>{channel.totalViews.toLocaleString()} views</span>
                  </>
                )}
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={handleSubscribeToggle}
            className={subscribed ? 'kv-pill-btn' : 'kv-pill-primary'}
          >
            {subscribed ? (
              <>
                <IoCheckmark size={17} />
                <span>Subscribed</span>
              </>
            ) : (
              <>
                <IoPersonAddOutline size={16} />
                <span>Subscribe</span>
              </>
            )}
          </button>
        </div>

        {channel.description && (
          <p
            style={{
              fontSize: '14px',
              color: 'var(--kv-text-secondary)',
              marginTop: '14px',
              maxWidth: '820px',
              lineHeight: '1.5',
              whiteSpace: 'pre-line',
            }}
          >
            {channel.description.slice(0, 300)}
            {channel.description.length > 300 ? '...' : ''}
          </p>
        )}
      </div>

      {/* Tabs Navigation Rail */}
      <div className="channel-tabs">
        <div
          className="channel-tabs-inner"
          style={{ alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}
        >
          <div style={{ display: 'flex', gap: '4px' }}>
            {(
              [
                { id: 'videos', label: 'Videos', icon: <IoVideocamOutline size={17} /> },
                { id: 'shorts', label: 'Shorts', icon: <IoFlashOutline size={17} /> },
                { id: 'streams', label: 'Live', icon: <IoRadioOutline size={17} /> },
                { id: 'playlists', label: 'Playlists', icon: <IoListOutline size={17} /> },
                { id: 'community', label: 'Community', icon: <IoChatbubblesOutline size={17} /> },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`channel-tab ${activeTab === tab.id ? 'active' : ''}`}
                style={{
                  background: 'none',
                  border: 'none',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '6px',
                }}
              >
                {tab.icon}
                <span>{tab.label}</span>
              </button>
            ))}
          </div>

          <form onSubmit={handleSearchSubmit} style={{ display: 'flex', alignItems: 'center', flexShrink: 0 }}>
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                backgroundColor: 'var(--kv-surface)',
                border: '1px solid var(--kv-border)',
                borderRadius: '9999px',
                padding: '6px 12px',
              }}
            >
              <IoSearchOutline size={14} color="var(--kv-text-secondary)" />
              <input
                type="text"
                aria-label={`Search ${channel.author}`}
                placeholder={`Search ${channel.author}...`}
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'var(--kv-text-primary)',
                  fontSize: '13px',
                  outline: 'none',
                  width: '136px',
                }}
              />
            </div>
          </form>
        </div>
      </div>

      {/* Tab Content Display */}
      <div style={{ maxWidth: '1440px', margin: '0 auto', padding: '20px 24px 0' }}>
        {tabLoading ? (
          <div style={{ padding: '40px 0', display: 'flex', justifyContent: 'center' }}>
            <LoadingSpinner text={`Fetching ${activeTab}...`} />
          </div>
        ) : activeTab === 'videos' || activeTab === 'shorts' || activeTab === 'streams' || activeTab === 'search' ? (
          tabItems.length === 0 ? (
            <div className="kv-empty-state">
              <p>No {activeTab} available for this creator.</p>
            </div>
          ) : (
            <div className="channel-video-grid" style={{ padding: 0, maxWidth: 'none' }}>
              {tabItems.map((v) => {
                const mapped = mapInvidiousVideo(v, channel.author);
                return <VideoCard key={mapped.id} video={mapped} hideChannelAvatar={true} />;
              })}
            </div>
          )
        ) : activeTab === 'playlists' ? (
          tabItems.length === 0 ? (
            <div className="kv-empty-state">
              <p>No playlists found.</p>
            </div>
          ) : (
            <div className="channel-video-grid" style={{ padding: 0, maxWidth: 'none' }}>
              {tabItems.map((pl) => (
                <Link
                  key={pl.playlistId}
                  href={`/playlist?list=${pl.playlistId}`}
                  className="kv-grouped-card"
                  style={{ display: 'flex', flexDirection: 'column', textDecoration: 'none' }}
                >
                  <div style={{ aspectRatio: '16/9', position: 'relative', backgroundColor: 'var(--kv-surface-elevated)' }}>
                    {pl.playlistThumbnail && (
                      <img src={pl.playlistThumbnail} alt={pl.title} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                    )}
                    <div className="yt-card-duration-badge">
                      {pl.videoCount || 0} videos
                    </div>
                  </div>
                  <div style={{ padding: '12px 14px' }}>
                    <h3 style={{ fontSize: '15px', fontWeight: 600, color: 'var(--kv-text-primary)', margin: 0 }}>
                      {pl.title}
                    </h3>
                  </div>
                </Link>
              ))}
            </div>
          )
        ) : activeTab === 'community' ? (
          tabItems.length === 0 ? (
            <div className="kv-empty-state">
              <p>No community posts available.</p>
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', maxWidth: '780px', margin: '0 auto' }}>
              {tabItems.map((post) => (
                <div key={post.commentId || post.id} className="kv-grouped-card" style={{ padding: '18px 20px' }}>
                  <div style={{ display: 'flex', gap: '12px', alignItems: 'center', marginBottom: '12px' }}>
                    <div
                      style={{
                        width: '36px',
                        height: '36px',
                        borderRadius: '50%',
                        backgroundColor: 'var(--kv-surface-elevated)',
                        color: 'var(--kv-text-primary)',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        fontWeight: 700,
                        overflow: 'hidden',
                      }}
                    >
                      {avatarUrl ? <img src={avatarUrl} alt={channel.author} style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : 'C'}
                    </div>
                    <div>
                      <div style={{ fontSize: '14px', fontWeight: 600, color: 'var(--kv-text-primary)' }}>{channel.author}</div>
                      <div style={{ fontSize: '12px', color: 'var(--kv-text-secondary)' }}>
                        {formatRelativeTime(post.publishedText, post.published) || post.publishedText || ''}
                      </div>
                    </div>
                  </div>
                  <div
                    style={{ fontSize: '14px', color: 'var(--kv-text-primary)', lineHeight: '1.6' }}
                    dangerouslySetInnerHTML={{ __html: post.contentHtml || post.content }}
                  />
                </div>
              ))}
            </div>
          )
        ) : null}
      </div>
    </div>
  );
}
