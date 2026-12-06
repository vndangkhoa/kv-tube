'use client';

import { useState, useEffect, useMemo } from 'react';
import Link from 'next/link';
import VideoCard from '../../components/VideoCard';
import LoadingSpinner from '../../components/LoadingSpinner';
import { VideoData } from '../../constants';
import { getSavedVideos, unsaveVideo, clearSavedVideos, SavedVideo } from '../../storage';
import {
  IoTimeOutline,
  IoTrashOutline,
  IoPlayOutline,
  IoSearchOutline,
  IoCloseOutline,
  IoBookmarkOutline,
} from 'react-icons/io5';

export default function WatchLaterPage() {
  const [savedList, setSavedList] = useState<SavedVideo[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');

  const loadSaved = () => {
    setLoading(true);
    try {
      const items = getSavedVideos(200);
      setSavedList(items);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadSaved();
  }, []);

  const handleRemove = (e: React.MouseEvent, videoId: string) => {
    e.preventDefault();
    e.stopPropagation();
    unsaveVideo(videoId);
    setSavedList((prev) => prev.filter((item) => item.videoId !== videoId));
  };

  const handleClearAll = () => {
    if (window.confirm('Are you sure you want to remove all saved videos?')) {
      clearSavedVideos();
      setSavedList([]);
    }
  };

  const filteredVideos = useMemo(() => {
    if (!searchQuery.trim()) return savedList;
    const q = searchQuery.toLowerCase();
    return savedList.filter(
      (v) =>
        v.title.toLowerCase().includes(q) ||
        (v.channelTitle && v.channelTitle.toLowerCase().includes(q))
    );
  }, [savedList, searchQuery]);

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
        <LoadingSpinner text="Loading your Watch Later videos..." />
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
            <IoTimeOutline size={26} />
          </div>
          <div>
            <h1 className="kv-page-title">Watch Later</h1>
            <p className="kv-page-subtitle">
              {savedList.length} {savedList.length === 1 ? 'video' : 'videos'} saved to your private library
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

          {savedList.length > 0 && (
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
      {savedList.length > 0 && (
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
            placeholder="Search saved videos..."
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
          <IoBookmarkOutline size={44} style={{ opacity: 0.5 }} />
          <h2 style={{ fontSize: '18px', fontWeight: 600, color: 'var(--kv-label-primary)', margin: 0 }}>
            {searchQuery ? 'No matching saved videos found' : 'No videos in Watch Later'}
          </h2>
          <p style={{ fontSize: '14px', maxWidth: '400px', margin: 0, color: 'var(--kv-label-secondary)' }}>
            {searchQuery
              ? 'Try searching with another keyword.'
              : 'Click the "Save" bookmark button while watching any video to queue it here.'}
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
                onClick={(e) => handleRemove(e, v.id)}
                title="Remove from Watch Later"
                aria-label="Remove from Watch Later"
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
