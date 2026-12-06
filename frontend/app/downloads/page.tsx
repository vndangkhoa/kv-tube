'use client';

import { useState, useEffect } from 'react';
import Link from 'next/link';
import LoadingSpinner from '../components/LoadingSpinner';
import { getDownloads, removeDownload, clearDownloads, DownloadItem } from '../storage';
import {
  IoDownloadOutline,
  IoTrashOutline,
  IoPlayOutline,
  IoCloudDownloadOutline,
  IoVideocamOutline,
  IoMusicalNotesOutline,
} from 'react-icons/io5';

function formatDownloadDate(timestamp: number): string {
  const date = new Date(timestamp);
  return date.toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function DownloadsPage() {
  const [downloads, setDownloads] = useState<DownloadItem[]>([]);
  const [loading, setLoading] = useState(true);

  const loadDownloads = () => {
    setLoading(true);
    try {
      setDownloads(getDownloads(100));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDownloads();
  }, []);

  const handleRemove = (id: string) => {
    removeDownload(id);
    setDownloads((prev) => prev.filter((d) => d.id !== id));
  };

  const handleClearAll = () => {
    if (window.confirm('Clear all recorded downloads history?')) {
      clearDownloads();
      setDownloads([]);
    }
  };

  if (loading) {
    return (
      <div style={{ padding: '80px 0', display: 'flex', justifyContent: 'center' }}>
        <LoadingSpinner text="Scanning downloaded videos..." />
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
            <IoDownloadOutline size={26} />
          </div>
          <div>
            <h1 className="kv-page-title">Downloads</h1>
            <p className="kv-page-subtitle">
              {downloads.length} {downloads.length === 1 ? 'file' : 'files'} downloaded for offline playback
            </p>
          </div>
        </div>

        {downloads.length > 0 && (
          <button
            type="button"
            onClick={handleClearAll}
            className="kv-pill-btn"
          >
            <IoTrashOutline size={16} />
            <span>Clear History</span>
          </button>
        )}
      </div>

      {downloads.length === 0 ? (
        <div className="kv-empty-state">
          <IoCloudDownloadOutline size={48} style={{ opacity: 0.5 }} />
          <h2 style={{ fontSize: '18px', fontWeight: 600, color: 'var(--kv-label-primary)', margin: 0 }}>
            No downloads yet
          </h2>
          <p style={{ fontSize: '14px', maxWidth: '440px', margin: 0, color: 'var(--kv-label-secondary)' }}>
            You can download high-definition MP4 videos or audio-only streams directly to your device from the watch page.
          </p>
          <Link href="/" className="kv-pill-primary" style={{ marginTop: '8px' }}>
            Find Videos to Download
          </Link>
        </div>
      ) : (
        <div className="kv-grouped-card">
          {downloads.map((item) => (
            <div
              key={item.id}
              className="kv-grouped-row"
              style={{
                flexWrap: 'wrap',
                justifyContent: 'space-between',
                gap: '16px',
              }}
            >
              <div style={{ display: 'flex', gap: '16px', alignItems: 'center', flex: 1, minWidth: '240px' }}>
                <Link href={`/watch?v=${item.videoId}`} prefetch={false} style={{ flexShrink: 0, position: 'relative' }}>
                  <img
                    src={item.thumbnail || `https://i.ytimg.com/vi/${item.videoId}/mqdefault.jpg`}
                    alt={item.title}
                    style={{
                      width: '120px',
                      height: '68px',
                      objectFit: 'cover',
                      borderRadius: '10px',
                    }}
                  />
                  <div
                    style={{
                      position: 'absolute',
                      bottom: '4px',
                      right: '4px',
                      backgroundColor: 'rgba(11,11,13,0.82)',
                      padding: '2px 5px',
                      borderRadius: '4px',
                      display: 'flex',
                      alignItems: 'center',
                      gap: '3px',
                      fontSize: '11px',
                      color: '#fff',
                    }}
                  >
                    {item.type === 'audio' ? <IoMusicalNotesOutline size={12} /> : <IoVideocamOutline size={12} />}
                    <span>{item.container.toUpperCase()}</span>
                  </div>
                </Link>

                <div style={{ flex: 1, minWidth: 0 }}>
                  <Link
                    href={`/watch?v=${item.videoId}`}
                    prefetch={false}
                    style={{
                      textDecoration: 'none',
                      color: 'var(--kv-label-primary)',
                      fontSize: '15px',
                      fontWeight: 600,
                      display: '-webkit-box',
                      WebkitLineClamp: 2,
                      WebkitBoxOrient: 'vertical',
                      overflow: 'hidden',
                      marginBottom: '4px',
                    }}
                  >
                    {item.title}
                  </Link>
                  <div style={{ fontSize: '13px', color: 'var(--kv-label-secondary)', display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center' }}>
                    <span>{item.channelTitle || 'Creator'}</span>
                    <span>•</span>
                    <span
                      style={{
                        padding: '2px 7px',
                        borderRadius: '6px',
                        backgroundColor: 'var(--kv-accent-container)',
                        color: 'var(--kv-accent)',
                        fontWeight: 600,
                        fontSize: '11px',
                      }}
                    >
                      {item.quality}
                    </span>
                    <span>•</span>
                    <span>{formatDownloadDate(item.timestamp)}</span>
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                <Link href={`/watch?v=${item.videoId}`} prefetch={false} className="kv-pill-primary">
                  <IoPlayOutline size={16} />
                  <span>Watch</span>
                </Link>

                <button
                  type="button"
                  onClick={() => handleRemove(item.id)}
                  title="Remove from download history"
                  aria-label="Remove from download history"
                  style={{
                    background: 'none',
                    border: 'none',
                    color: 'var(--kv-label-secondary)',
                    cursor: 'pointer',
                    padding: '8px',
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  <IoTrashOutline size={18} />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
