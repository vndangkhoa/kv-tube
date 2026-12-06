'use client';

import { useState, useEffect, useMemo } from 'react';
import Link from 'next/link';
import VideoCard from '../../components/VideoCard';
import LoadingSpinner from '../../components/LoadingSpinner';
import { VideoData } from '../../constants';
import { getLikedVideos, unlikeVideo, clearLikedVideos, LikedVideo } from '../../storage';
import {
  IoThumbsUp,
  IoThumbsUpOutline,
  IoTrashOutline,
  IoPlayOutline,
  IoSearchOutline,
  IoCloseOutline,
} from 'react-icons/io5';

export default function LikedVideosPage() {
  const [likedList, setLikedList] = useState<LikedVideo[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');

  const loadLiked = () => {
    setLoading(true);
    try {
      const items = getLikedVideos(200);
      setLikedList(items);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadLiked();
  }, []);

  const handleUnlike = (e: React.MouseEvent, videoId: string) => {
    e.preventDefault();
    e.stopPropagation();
    unlikeVideo(videoId);
    setLikedList((prev) => prev.filter((item) => item.videoId !== videoId));
  };

  const handleClearAll = () => {
    if (window.confirm('Are you sure you want to remove all liked videos?')) {
      clearLikedVideos();
      setLikedList([]);
    }
  };

  const filteredVideos = useMemo(() => {
    if (!searchQuery.trim()) return likedList;
    const q = searchQuery.toLowerCase();
    return likedList.filter(
      (v) =>
        v.title.toLowerCase().includes(q) ||
        (v.channelTitle && v.channelTitle.toLowerCase().includes(q))
    );
  }, [likedList, searchQuery]);

  const mappedVideos: VideoData[] = useMemo(() => {
    return filteredVideos.map((v) => ({
      id: v.videoId,
      title: v.title,
      thumbnail: v.thumbnail || `https://i.ytimg.com/vi_webp/${v.videoId}/hqdefault.webp`,
      uploader: v.channelTitle || 'Creator',
      channelTitle: v.channelTitle || 'Creator',
      channelId: v.channelId || '',
      duration: v.duration || '',
      viewCount: '',
    }));
  }, [filteredVideos]);

  const firstVideoId = mappedVideos[0]?.id;

  if (loading) {
    return (
      <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
        <LoadingSpinner text="Loading your liked videos..." />
      </div>
    );
  }

  return (
    <div className="kv-page">
      {/* Header Banner */}
      <div className="kv-page-header" style={{ paddingBottom: '20px', borderBottom: '1px solid var(--kv-separator)' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
          <div
            style={{
              width: '48px',
              height: '48px',
              borderRadius: '14px',
              backgroundColor: 'var(--kv-accent-container)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--kv-accent)',
            }}
          >
            <IoThumbsUp size={24} />
          </div>
          <div>
            <h1 className="kv-page-title">Liked Videos</h1>
            <p className="kv-page-subtitle">
              {likedList.length} {likedList.length === 1 ? 'video' : 'videos'} you liked
            </p>
          </div>
        </div>

        {/* Action Controls */}
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          {firstVideoId && (
            <Link href={`/watch?v=${firstVideoId}`} prefetch={false} className="kv-pill-primary">
              <IoPlayOutline size={18} />
              <span>Play All</span>
            </Link>
          )}

          {likedList.length > 0 && (
            <button
              type="button"
              onClick={handleClearAll}
              className="kv-pill-btn"
            >
              <IoTrashOutline size={16} />
              <span>Clear All</span>
            </button>
          )}
        </div>
      </div>

      {/* Search Filter Strip */}
      {likedList.length > 0 && (
        <div style={{ marginBottom: '24px', maxWidth: '450px', position: 'relative' }}>
          <IoSearchOutline
            size={18}
            style={{
              position: 'absolute',
              left: '14px',
              top: '50%',
              transform: 'translateY(-50%)',
              color: 'var(--kv-label-secondary)',
            }}
          />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search liked videos..."
            style={{
              width: '100%',
              padding: '10px 36px 10px 40px',
              borderRadius: '9999px',
              border: '1px solid var(--kv-separator)',
              backgroundColor: 'var(--kv-surface)',
              color: 'var(--kv-label-primary)',
              fontSize: '14px',
              outline: 'none',
            }}
          />
          {searchQuery && (
            <button
              type="button"
              aria-label="Clear search"
              onClick={() => setSearchQuery('')}
              style={{
                position: 'absolute',
                right: '10px',
                top: '50%',
                transform: 'translateY(-50%)',
                background: 'none',
                border: 'none',
                color: 'var(--kv-label-secondary)',
                cursor: 'pointer',
              }}
            >
              <IoCloseOutline size={18} />
            </button>
          )}
        </div>
      )}

      {/* Grid or Empty State */}
      {mappedVideos.length === 0 ? (
        <div className="kv-empty-state">
          <IoThumbsUpOutline size={44} style={{ opacity: 0.5 }} />
          <h2 style={{ fontSize: '18px', fontWeight: 600, color: 'var(--kv-label-primary)', margin: 0 }}>
            {searchQuery ? 'No matching liked videos found' : 'No liked videos yet'}
          </h2>
          <p style={{ fontSize: '14px', maxWidth: '400px', margin: 0, color: 'var(--kv-label-secondary)' }}>
            {searchQuery
              ? 'Try searching with another keyword.'
              : 'Click the thumbs up button on any video you enjoy to add it to your favorites.'}
          </p>
          <Link href="/" className="kv-pill-primary" style={{ marginTop: '8px' }}>
            Explore Videos
          </Link>
        </div>
      ) : (
        <div className="home-video-grid" style={{ padding: 0 }}>
          {mappedVideos.map((v) => (
            <div key={v.id} style={{ position: 'relative' }}>
              <VideoCard video={v} />
              <button
                type="button"
                onClick={(e) => handleUnlike(e, v.id)}
                title="Remove from Liked Videos"
                aria-label="Remove from Liked Videos"
                style={{
                  position: 'absolute',
                  top: '8px',
                  right: '8px',
                  background: 'rgba(11,11,13,0.78)',
                  backdropFilter: 'blur(8px)',
                  border: '1px solid rgba(255,255,255,0.14)',
                  borderRadius: '50%',
                  width: '32px',
                  height: '32px',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  color: '#fff',
                  cursor: 'pointer',
                  zIndex: 10,
                }}
              >
                <IoTrashOutline size={16} />
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
