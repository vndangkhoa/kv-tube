'use client';

import { useState, useEffect } from 'react';
import Link from 'next/link';
import VideoCard from '../../components/VideoCard';
import LoadingSpinner from '../../components/LoadingSpinner';
import { VideoData } from '../../constants';
import {
  getHistory,
  getSavedVideos,
  getLikedVideos,
  getDownloads,
  getLocalPlaylists,
  HistoryItem,
  SavedVideo,
  LikedVideo,
  DownloadItem,
  LocalPlaylist,
} from '../../storage';
import {
  IoTimeOutline,
  IoBookmarkOutline,
  IoThumbsUpOutline,
  IoDownloadOutline,
  IoListOutline,
  IoChevronForwardOutline,
  IoPersonCircleOutline,
  IoPerson,
  IoSettingsOutline,
  IoNotificationsOutline,
  IoChevronForward,
} from 'react-icons/io5';

export default function LibraryPage() {
  const [history, setHistory] = useState<HistoryItem[]>([]);
  const [saved, setSaved] = useState<SavedVideo[]>([]);
  const [liked, setLiked] = useState<LikedVideo[]>([]);
  const [downloads, setDownloads] = useState<DownloadItem[]>([]);
  const [playlists, setPlaylists] = useState<LocalPlaylist[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    try {
      setHistory(getHistory(8));
      setSaved(getSavedVideos(8));
      setLiked(getLikedVideos(8));
      setDownloads(getDownloads(8));
      setPlaylists(getLocalPlaylists().slice(0, 8));
    } finally {
      setLoading(false);
    }
  }, []);

  if (loading) {
    return (
      <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
        <LoadingSpinner text="Preparing your library..." />
      </div>
    );
  }

  const mapVideo = (v: { videoId: string; title: string; thumbnail: string; channelTitle?: string; channelId?: string; duration?: string }): VideoData => ({
    id: v.videoId,
    title: v.title,
    thumbnail: v.thumbnail || `https://i.ytimg.com/vi_webp/${v.videoId}/hqdefault.webp`,
    uploader: v.channelTitle || 'Creator',
    channelTitle: v.channelTitle || 'Creator',
    channelId: v.channelId || '',
    duration: v.duration || '',
    viewCount: '',
  });

  return (
    <div className="kv-page">
      {/* Profile & Account Header matching Apple HIG Library */}
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: '16px',
          paddingBottom: '20px',
          borderBottom: '1px solid var(--kv-separator)',
          marginBottom: '24px',
        }}
      >
        <div
          style={{
            width: '56px',
            height: '56px',
            borderRadius: '18px',
            backgroundColor: 'var(--kv-accent-crimson)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: '#FFFFFF',
            flexShrink: 0,
            boxShadow: '0 8px 20px rgba(215, 0, 21, 0.28)',
          }}
        >
          <IoPerson size={28} />
        </div>
        <div>
          <h1 className="kv-page-title" style={{ fontSize: '20px', marginBottom: '2px' }}>
            KV-Tube User
          </h1>
          <div className="kv-page-subtitle">
            Connected to KV-Tube Server
          </div>
        </div>
      </div>

      {/* 4 Primary Account Action Cards — responsive Apple HIG grouped grid */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))',
          gap: '12px',
          marginBottom: '36px',
        }}
      >
        <Link
          href="/feed/history"
          className="kv-grouped-card"
          style={{
            padding: '14px 16px',
            display: 'flex',
            alignItems: 'center',
            textDecoration: 'none',
            color: 'inherit',
          }}
        >
          <div
            style={{
              width: '40px',
              height: '40px',
              borderRadius: '12px',
              backgroundColor: 'var(--kv-accent-container)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--kv-accent)',
              marginRight: '14px',
              flexShrink: 0,
            }}
          >
            <IoTimeOutline size={22} />
          </div>
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--kv-label-primary)' }}>
              History
            </div>
            <div style={{ fontSize: '12px', color: 'var(--kv-label-secondary)' }}>
              {history.length === 0 ? 'Videos you watch will appear here' : `${history.length} watched video${history.length === 1 ? '' : 's'}`}
            </div>
          </div>
          <IoChevronForward size={18} style={{ color: 'var(--kv-label-tertiary)' }} />
        </Link>

        <Link
          href="/feed/subscriptions"
          className="kv-grouped-card"
          style={{
            padding: '14px 16px',
            display: 'flex',
            alignItems: 'center',
            textDecoration: 'none',
            color: 'inherit',
          }}
        >
          <div
            style={{
              width: '40px',
              height: '40px',
              borderRadius: '12px',
              backgroundColor: 'var(--kv-accent-container)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--kv-accent)',
              marginRight: '14px',
              flexShrink: 0,
            }}
          >
            <IoNotificationsOutline size={22} />
          </div>
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--kv-label-primary)' }}>
              Subscriptions
            </div>
            <div style={{ fontSize: '12px', color: 'var(--kv-label-secondary)' }}>
              Latest videos from your channels
            </div>
          </div>
          <IoChevronForward size={18} style={{ color: 'var(--kv-label-tertiary)' }} />
        </Link>

        <Link
          href="/downloads"
          className="kv-grouped-card"
          style={{
            padding: '14px 16px',
            display: 'flex',
            alignItems: 'center',
            textDecoration: 'none',
            color: 'inherit',
          }}
        >
          <div
            style={{
              width: '40px',
              height: '40px',
              borderRadius: '12px',
              backgroundColor: 'var(--kv-accent-container)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--kv-accent)',
              marginRight: '14px',
              flexShrink: 0,
            }}
          >
            <IoDownloadOutline size={22} />
          </div>
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--kv-label-primary)' }}>
              Downloads
            </div>
            <div style={{ fontSize: '12px', color: 'var(--kv-label-secondary)' }}>
              Watch downloaded videos offline
            </div>
          </div>
          <IoChevronForward size={18} style={{ color: 'var(--kv-label-tertiary)' }} />
        </Link>

        <Link
          href="/settings"
          className="kv-grouped-card"
          style={{
            padding: '14px 16px',
            display: 'flex',
            alignItems: 'center',
            textDecoration: 'none',
            color: 'inherit',
          }}
        >
          <div
            style={{
              width: '40px',
              height: '40px',
              borderRadius: '12px',
              backgroundColor: 'var(--kv-accent-container)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--kv-accent)',
              marginRight: '14px',
              flexShrink: 0,
            }}
          >
            <IoSettingsOutline size={22} />
          </div>
          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--kv-label-primary)' }}>
              Settings
            </div>
            <div style={{ fontSize: '12px', color: 'var(--kv-label-secondary)' }}>
              Server, Invidious token, region, theme &amp; updates
            </div>
          </div>
          <IoChevronForward size={18} style={{ color: 'var(--kv-label-tertiary)' }} />
        </Link>
      </div>

      {/* 1. History Shelf */}
      <div style={{ marginBottom: '40px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <Link
            href="/feed/history"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              textDecoration: 'none',
              color: 'var(--kv-label-primary)',
            }}
          >
            <IoTimeOutline size={22} style={{ color: 'var(--kv-accent)' }} />
            <span style={{ fontSize: '18px', fontWeight: 700 }}>History</span>
            <IoChevronForwardOutline size={16} style={{ opacity: 0.6 }} />
          </Link>
          <Link
            href="/feed/history"
            style={{
              fontSize: '13px',
              fontWeight: 600,
              color: 'var(--kv-accent)',
              textDecoration: 'none',
            }}
          >
            See all
          </Link>
        </div>

        {history.length === 0 ? (
          <p style={{ color: 'var(--kv-label-secondary)', fontSize: '14px', margin: 0 }}>No watch history recorded yet.</p>
        ) : (
          <div className="home-video-grid" style={{ padding: 0 }}>
            {history.slice(0, 4).map((h) => (
              <VideoCard key={h.videoId} video={mapVideo(h)} />
            ))}
          </div>
        )}
      </div>

      {/* 2. Watch Later Shelf */}
      <div style={{ marginBottom: '40px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <Link
            href="/feed/watch-later"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              textDecoration: 'none',
              color: 'var(--kv-label-primary)',
            }}
          >
            <IoBookmarkOutline size={22} style={{ color: 'var(--kv-accent)' }} />
            <span style={{ fontSize: '18px', fontWeight: 700 }}>Watch Later</span>
            <IoChevronForwardOutline size={16} style={{ opacity: 0.6 }} />
          </Link>
          <Link
            href="/feed/watch-later"
            style={{
              fontSize: '13px',
              fontWeight: 600,
              color: 'var(--kv-accent)',
              textDecoration: 'none',
            }}
          >
            See all
          </Link>
        </div>

        {saved.length === 0 ? (
          <p style={{ color: 'var(--kv-label-secondary)', fontSize: '14px', margin: 0 }}>No saved videos yet.</p>
        ) : (
          <div className="home-video-grid" style={{ padding: 0 }}>
            {saved.slice(0, 4).map((s) => (
              <VideoCard key={s.videoId} video={mapVideo(s)} />
            ))}
          </div>
        )}
      </div>

      {/* 3. Liked Videos Shelf */}
      <div style={{ marginBottom: '40px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <Link
            href="/feed/liked"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              textDecoration: 'none',
              color: 'var(--kv-label-primary)',
            }}
          >
            <IoThumbsUpOutline size={22} style={{ color: 'var(--kv-accent)' }} />
            <span style={{ fontSize: '18px', fontWeight: 700 }}>Liked Videos</span>
            <IoChevronForwardOutline size={16} style={{ opacity: 0.6 }} />
          </Link>
          <Link
            href="/feed/liked"
            style={{
              fontSize: '13px',
              fontWeight: 600,
              color: 'var(--kv-accent)',
              textDecoration: 'none',
            }}
          >
            See all
          </Link>
        </div>

        {liked.length === 0 ? (
          <p style={{ color: 'var(--kv-label-secondary)', fontSize: '14px', margin: 0 }}>No liked videos yet.</p>
        ) : (
          <div className="home-video-grid" style={{ padding: 0 }}>
            {liked.slice(0, 4).map((l) => (
              <VideoCard key={l.videoId} video={mapVideo(l)} />
            ))}
          </div>
        )}
      </div>

      {/* 4. Playlists Shelf */}
      <div style={{ marginBottom: '40px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <Link
            href="/playlists"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              textDecoration: 'none',
              color: 'var(--kv-label-primary)',
            }}
          >
            <IoListOutline size={22} style={{ color: 'var(--kv-accent)' }} />
            <span style={{ fontSize: '18px', fontWeight: 700 }}>Playlists</span>
            <IoChevronForwardOutline size={16} style={{ opacity: 0.6 }} />
          </Link>
          <Link
            href="/playlists"
            style={{
              fontSize: '13px',
              fontWeight: 600,
              color: 'var(--kv-accent)',
              textDecoration: 'none',
            }}
          >
            See all
          </Link>
        </div>

        {playlists.length === 0 ? (
          <p style={{ color: 'var(--kv-label-secondary)', fontSize: '14px', margin: 0 }}>No playlists created yet.</p>
        ) : (
          <div className="home-video-grid" style={{ padding: 0 }}>
            {playlists.slice(0, 4).map((p) => (
              <Link
                key={p.id}
                href={`/playlist?list=${p.id}`}
                className="kv-grouped-card"
                style={{
                  textDecoration: 'none',
                  padding: '12px',
                  display: 'flex',
                  gap: '12px',
                  alignItems: 'center',
                }}
              >
                <div
                  style={{
                    width: '56px',
                    height: '56px',
                    borderRadius: '12px',
                    backgroundColor: 'var(--kv-surface-elevated)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    flexShrink: 0,
                  }}
                >
                  <IoListOutline size={24} style={{ color: 'var(--kv-accent)' }} />
                </div>
                <div style={{ minWidth: 0 }}>
                  <h3 style={{ fontSize: '14px', fontWeight: 600, margin: '0 0 4px', color: 'var(--kv-label-primary)' }}>
                    {p.title}
                  </h3>
                  <span style={{ fontSize: '12px', color: 'var(--kv-label-secondary)' }}>
                    {p.videos.length} videos
                  </span>
                </div>
              </Link>
            ))}
          </div>
        )}
      </div>

      {/* 5. Downloads Shelf */}
      {downloads.length > 0 && (
        <div style={{ marginBottom: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
            <Link
              href="/downloads"
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '8px',
                textDecoration: 'none',
                color: 'var(--kv-label-primary)',
              }}
            >
              <IoDownloadOutline size={22} style={{ color: 'var(--kv-accent)' }} />
              <span style={{ fontSize: '18px', fontWeight: 700 }}>Downloads</span>
              <IoChevronForwardOutline size={16} style={{ opacity: 0.6 }} />
            </Link>
            <Link
              href="/downloads"
              style={{
                fontSize: '13px',
                fontWeight: 600,
                color: 'var(--kv-accent)',
                textDecoration: 'none',
              }}
            >
              See all
            </Link>
          </div>

          <div className="home-video-grid" style={{ padding: 0 }}>
            {downloads.slice(0, 4).map((d) => (
              <VideoCard
                key={d.id}
                video={{
                  id: d.videoId,
                  title: d.title,
                  thumbnail: d.thumbnail || `https://i.ytimg.com/vi_webp/${d.videoId}/hqdefault.webp`,
                  uploader: d.channelTitle || 'Creator',
                  channelTitle: d.channelTitle || 'Creator',
                  duration: d.quality,
                  viewCount: '',
                }}
              />
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
