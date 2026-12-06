'use client';

import { useState, useEffect, Suspense } from 'react';
import { useSearchParams } from 'next/navigation';
import Link from 'next/link';
import { invidious, InvidiousPlaylist } from '../services/invidious';
import { getLocalPlaylist } from '../storage';
import VideoCard from '../components/VideoCard';
import LoadingSpinner from '../components/LoadingSpinner';
import { VideoData } from '../constants';
import { IoListOutline, IoPlayOutline } from 'react-icons/io5';

function PlaylistContent() {
  const searchParams = useSearchParams();
  const listId = searchParams.get('list') || '';
  const [playlist, setPlaylist] = useState<InvidiousPlaylist | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    async function load() {
      if (!listId) {
        setLoading(false);
        return;
      }
      setLoading(true);

      if (listId.startsWith('local-')) {
        const local = getLocalPlaylist(listId);
        if (active && local) {
          setPlaylist({
            title: local.title,
            playlistId: local.id,
            author: 'You (Local)',
            authorId: '',
            authorUrl: '',
            authorThumbnails: [],
            description: local.description,
            videoCount: local.videos.length,
            videos: local.videos.map((v) => ({
              title: v.title,
              videoId: v.videoId,
              author: v.channelTitle || 'Creator',
              authorId: '',
              authorUrl: '',
              videoThumbnails: [{ quality: 'high', url: v.thumbnail || `https://i.ytimg.com/vi_webp/${v.videoId}/hqdefault.webp` }],
              index: 0,
              lengthSeconds: 0,
            })),
          });
        }
        if (active) setLoading(false);
        return;
      }

      try {
        const data = await invidious.getPlaylist(listId);
        if (active && data) {
          setPlaylist(data);
        }
      } catch (e) {
        console.error('[Playlist] Failed to load playlist:', e);
      } finally {
        if (active) setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
    };
  }, [listId]);

  if (loading) {
    return (
      <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
        <LoadingSpinner text="Retrieving playlist videos..." />
      </div>
    );
  }

  if (!playlist) {
    return (
      <div style={{ padding: '80px 24px', textAlign: 'center', color: 'var(--yt-text-secondary)' }}>
        <h2>Playlist Not Found</h2>
        <p>Could not fetch playlist details from Invidious.</p>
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

  const videos: VideoData[] = (playlist.videos || []).map((v) => ({
    id: v.videoId,
    title: v.title,
    uploader: v.author || playlist.author || 'Creator',
    thumbnail: v.videoThumbnails?.[0]?.url || (v.videoId ? `https://i.ytimg.com/vi_webp/${v.videoId}/hq720.webp` : ''),
    duration: v.lengthSeconds ? `${Math.floor(v.lengthSeconds / 60)}:${(v.lengthSeconds % 60).toString().padStart(2, '0')}` : '',
    view_count: 0,
    upload_date: '',
    publishedAt: '',
  }));

  const firstVideoId = videos[0]?.id;

  return (
    <div className="kv-page">
      {/* Header Info */}
      <div className="kv-page-header" style={{ paddingBottom: '20px', borderBottom: '1px solid var(--kv-separator)' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '6px' }}>
            <IoListOutline size={20} style={{ color: 'var(--kv-accent)' }} />
            <span style={{ fontSize: '13px', color: 'var(--kv-label-secondary)', fontWeight: 600 }}>Playlist</span>
          </div>
          <h1 className="kv-page-title">{playlist.title}</h1>
          <p className="kv-page-subtitle">
            {playlist.author} · {playlist.videoCount} videos
          </p>
        </div>

        {firstVideoId && (
          <Link
            href={`/watch?v=${firstVideoId}&list=${playlist.playlistId}`}
            prefetch={false}
            className="kv-pill-primary"
          >
            <IoPlayOutline size={20} />
            <span>Play All</span>
          </Link>
        )}
      </div>

      {/* Videos Grid */}
      <div className="home-video-grid" style={{ padding: 0 }}>
        {videos.map((v) => (
          <VideoCard key={v.id} video={v} />
        ))}
      </div>
    </div>
  );
}

export default function PlaylistPage() {
  return (
    <Suspense
      fallback={
        <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
          <LoadingSpinner text="Retrieving playlist videos..." />
        </div>
      }
    >
      <PlaylistContent />
    </Suspense>
  );
}
