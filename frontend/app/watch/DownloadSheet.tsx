'use client';

import { useState, useEffect } from 'react';
import { invidious } from '../services/invidious';
import { addDownload } from '../storage';
import { IoDownloadOutline, IoCheckmarkCircle, IoAlertCircle, IoMusicalNotesOutline, IoVideocamOutline, IoClose } from 'react-icons/io5';

interface DownloadOption {
    id: string;
    label: string;
    resolution?: string;
    container: string;
    type: 'video' | 'audio';
    url?: string;
    videoUrl?: string;
    audioUrl?: string;
    size?: string;
    note?: string;
    order: number;
}

const QUALITY_ORDER: Record<string, number> = {
    '2160p': 100,
    '1440p': 90,
    '1080p': 80,
    '720p': 70,
    '480p': 60,
    '360p': 50,
    '240p': 40,
    '144p': 30,
};

function getQualityOrder(label: string): number {
    for (const [k, v] of Object.entries(QUALITY_ORDER)) {
        if (label.includes(k)) return v;
    }
    const num = parseInt(label.replace(/\D/g, ''), 10);
    return isNaN(num) ? 0 : num;
}

export default function DownloadSheet({
    videoId,
    title,
    onClose,
}: {
    videoId: string;
    title?: string;
    onClose: () => void;
}) {
    const [loading, setLoading] = useState(true);
    const [options, setOptions] = useState<DownloadOption[]>([]);
    const [selectedTab, setSelectedTab] = useState<'video' | 'audio'>('video');
    const [downloadingId, setDownloadingId] = useState<string | null>(null);
    const [downloadSuccess, setDownloadSuccess] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let isCancelled = false;
        setLoading(true);
        setError(null);

        async function fetchFormats() {
            try {
                const videoData: any = await invidious.getVideo(videoId);
                if (isCancelled) return;

                const opts: DownloadOption[] = [];
                const formatStreams = Array.isArray(videoData?.formatStreams) ? videoData.formatStreams : [];
                const adaptiveFormats = Array.isArray(videoData?.adaptiveFormats) ? videoData.adaptiveFormats : [];

                // 1. Find Best Audio stream (prefer AAC/M4A, then WebM)
                let bestAudioUrl: string | undefined;
                const audioFormats = adaptiveFormats.filter((f: any) => {
                    return (f.type && f.type.includes('audio')) || (f.mimeType && f.mimeType.includes('audio'));
                });

                const m4aAudio = audioFormats.find((f: any) => f.container === 'm4a' || f.type?.includes('audio/mp4'));
                const anyAudio = audioFormats[0];
                bestAudioUrl = m4aAudio?.url || anyAudio?.url;

                // 2. Audio-only download options
                audioFormats.forEach((f: any, idx: number) => {
                    if (f.url) {
                        const isM4A = f.container === 'm4a' || f.type?.includes('audio/mp4');
                        const container = isM4A ? 'M4A' : (f.container?.toUpperCase() || 'WEBM');
                        const quality = f.audioQuality ? f.audioQuality.replace('AUDIO_QUALITY_', '').toLowerCase() : 'standard';
                        opts.push({
                            id: `audio-${idx}`,
                            label: `Audio (${container})`,
                            resolution: quality.toUpperCase(),
                            container: container,
                            type: 'audio',
                            url: f.url,
                            size: f.size || undefined,
                            note: isM4A ? 'Âm thanh chất lượng cao (AAC)' : 'Âm thanh Opus',
                            order: isM4A ? 100 : 50,
                        });
                    }
                });

                // 3. Process video formats (both progressive and adaptive)
                const seenResolutions = new Set<string>();

                // A. Adaptive video streams (1080p, 720p, 480p, etc.) merged with best audio
                // Sort by preference: MP4/H264 first
                const sortedAdaptiveVideos = [...adaptiveFormats.filter((f: any) => {
                    return (f.type && f.type.includes('video')) || (f.mimeType && f.mimeType.includes('video'));
                })].sort((a: any, b: any) => {
                    const aIsMp4 = (a.container === 'mp4' || a.type?.includes('mp4')) ? 1 : 0;
                    const bIsMp4 = (b.container === 'mp4' || b.type?.includes('mp4')) ? 1 : 0;
                    return bIsMp4 - aIsMp4;
                });

                sortedAdaptiveVideos.forEach((f: any, idx: number) => {
                    if (f.url) {
                        const qLabel = f.qualityLabel || f.resolution || `${f.quality || ''}`;
                        const cleanLabel = qLabel.trim();
                        if (!cleanLabel || seenResolutions.has(cleanLabel)) return;
                        seenResolutions.add(cleanLabel);

                        const order = getQualityOrder(cleanLabel);
                        let subNote = 'Video + Âm thanh (HD Remux)';
                        if (order >= 100) subNote = 'Video 4K Siêu nét + Âm thanh';
                        else if (order >= 90) subNote = 'Video 2K Siêu nét + Âm thanh';
                        else if (order >= 80) subNote = 'Video 1080p Full HD + Âm thanh';
                        else if (order >= 70) subNote = 'Video 720p HD + Âm thanh';
                        else if (order >= 60) subNote = 'Video 480p SD + Âm thanh';

                        opts.push({
                            id: `adapt-${idx}`,
                            label: cleanLabel,
                            resolution: f.resolution || cleanLabel,
                            container: 'MP4',
                            type: 'video',
                            videoUrl: f.url,
                            audioUrl: bestAudioUrl,
                            size: f.size || undefined,
                            note: subNote,
                            order: order,
                        });
                    }
                });

                // B. Progressive combined streams as backup if not already covered
                formatStreams.forEach((f: any, idx: number) => {
                    if (f.url) {
                        const qLabel = f.qualityLabel || f.resolution || `${f.quality || '360p'}`;
                        const cleanLabel = qLabel.trim();
                        if (!seenResolutions.has(cleanLabel)) {
                            seenResolutions.add(cleanLabel);
                            opts.push({
                                id: `prog-${idx}`,
                                label: cleanLabel,
                                resolution: f.resolution || cleanLabel,
                                container: (f.container || 'mp4').toUpperCase(),
                                type: 'video',
                                url: f.url,
                                size: f.size || undefined,
                                note: 'Video + Âm thanh',
                                order: getQualityOrder(cleanLabel),
                            });
                        }
                    }
                });

                // Sort all options descending by quality order
                opts.sort((a, b) => b.order - a.order);

                const videoOpts = opts.filter(o => o.type === 'video');
                const audioOpts = opts.filter(o => o.type === 'audio');

                if (videoOpts.length === 0 && audioOpts.length === 0) {
                    setError('Không tìm thấy định dạng tải khả dụng cho video này.');
                } else {
                    setOptions(opts);
                    if (videoOpts.length === 0 && audioOpts.length > 0) {
                        setSelectedTab('audio');
                    }
                }
            } catch (err: any) {
                if (!isCancelled) {
                    console.error('[DownloadSheet] Error fetching formats:', err);
                    setError('Không thể tải danh sách định dạng. Vui lòng thử lại.');
                }
            } finally {
                if (!isCancelled) setLoading(false);
            }
        }

        fetchFormats();
        return () => { isCancelled = true; };
    }, [videoId]);

    const handleDownload = (opt: DownloadOption) => {
        setDownloadingId(opt.id);
        const ext = opt.container.toLowerCase();
        const cleanTitle = (title || 'video').trim();

        let downloadUrl = '';
        if (opt.videoUrl && opt.audioUrl) {
            downloadUrl = `/api/download?videoUrl=${encodeURIComponent(opt.videoUrl)}&audioUrl=${encodeURIComponent(opt.audioUrl)}&title=${encodeURIComponent(cleanTitle)}&ext=mp4`;
        } else if (opt.url) {
            downloadUrl = `/api/download?url=${encodeURIComponent(opt.url)}&title=${encodeURIComponent(cleanTitle)}&ext=${ext}`;
        } else {
            return;
        }

        const a = document.createElement('a');
        a.href = downloadUrl;
        a.download = `${cleanTitle}.${ext}`;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);

        try {
            addDownload({
                videoId,
                title: cleanTitle,
                quality: opt.label,
                type: opt.type,
                container: ext,
            });
        } catch {}

        setDownloadSuccess(opt.label);
        setTimeout(() => {
            setDownloadingId(null);
        }, 2500);
    };

    const currentList = options.filter(o => o.type === selectedTab);

    return (
        <div
            role="dialog"
            aria-modal="true"
            aria-label="Download Video and Audio"
            onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
            style={{
                position: 'fixed',
                inset: 0,
                zIndex: 9999,
                backgroundColor: 'var(--kv-scrim)',
                backdropFilter: 'blur(8px)',
                WebkitBackdropFilter: 'blur(8px)',
                display: 'flex',
                alignItems: 'flex-end',
                justifyContent: 'center',
            }}
        >
            <div
                className="lg-floating"
                style={{
                    width: 'min(42rem, 100%)',
                    maxHeight: '85dvh',
                    borderTopLeftRadius: '28px',
                    borderTopRightRadius: '28px',
                    borderBottom: 'none',
                    overflow: 'hidden',
                    display: 'flex',
                    flexDirection: 'column',
                    paddingBottom: 'env(safe-area-inset-bottom, 0px)',
                    animation: 'slideUp 0.25s cubic-bezier(0.16, 1, 0.3, 1)',
                }}
            >
                {/* Grab handle */}
                <div style={{ display: 'flex', justifyContent: 'center', padding: '10px 0 4px' }}>
                    <div style={{ width: '36px', height: '4px', borderRadius: '9999px', background: 'var(--kv-border-strong)' }} />
                </div>

                {/* Header */}
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 20px 14px', borderBottom: '1px solid var(--kv-border)' }}>
                    <div style={{ minWidth: 0, flex: 1 }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <IoDownloadOutline size={20} color="var(--kv-accent-blue)" />
                            <p style={{ fontSize: '17px', fontWeight: 700, color: 'var(--kv-text-primary)', margin: 0 }}>Download Media</p>
                        </div>
                        <p style={{ fontSize: '13px', color: 'var(--kv-text-secondary)', margin: '3px 0 0 0', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {title || 'Loading video...'}
                        </p>
                    </div>
                    <button
                        type="button"
                        onClick={onClose}
                        className="yt-icon-btn"
                        aria-label="Close download sheet"
                        title="Close"
                    >
                        <IoClose size={20} />
                    </button>
                </div>

                {/* Segmented Tabs */}
                <div style={{ padding: '14px 20px 6px' }}>
                    <div className="kv-segmented" style={{ width: '100%', display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)' }}>
                        <button
                            type="button"
                            onClick={() => setSelectedTab('video')}
                            className={`kv-segmented-btn ${selectedTab === 'video' ? 'active' : ''}`}
                            style={{ height: '36px' }}
                        >
                            <IoVideocamOutline size={17} />
                            <span>Video (MP4)</span>
                        </button>
                        <button
                            type="button"
                            onClick={() => setSelectedTab('audio')}
                            className={`kv-segmented-btn ${selectedTab === 'audio' ? 'active' : ''}`}
                            style={{ height: '36px' }}
                        >
                            <IoMusicalNotesOutline size={17} />
                            <span>Audio Only</span>
                        </button>
                    </div>
                </div>

                {/* Body */}
                <div style={{ flex: 1, overflowY: 'auto', padding: '12px 20px 24px' }}>
                    {loading && (
                        <div style={{ textAlign: 'center', padding: '32px 0', color: 'var(--kv-text-secondary)' }}>
                            <div className="download-spinner" />
                            <p style={{ fontSize: '13px', marginTop: '12px' }}>Finding available streams...</p>
                        </div>
                    )}

                    {error && !loading && (
                        <div style={{ textAlign: 'center', padding: '24px 0', color: 'var(--kv-accent-crimson-tint)' }}>
                            <IoAlertCircle size={36} />
                            <p style={{ fontSize: '13px', marginTop: '8px', color: 'var(--kv-text-primary)' }}>{error}</p>
                        </div>
                    )}

                    {!loading && !error && currentList.length === 0 && (
                        <div style={{ textAlign: 'center', padding: '24px 0', color: 'var(--kv-text-secondary)' }}>
                            <p style={{ fontSize: '14px' }}>No {selectedTab === 'video' ? 'video' : 'audio'} formats available.</p>
                        </div>
                    )}

                    {!loading && !error && currentList.length > 0 && (
                        <div className="kv-grouped-card">
                            {currentList.map((opt) => (
                                <button
                                    key={opt.id}
                                    type="button"
                                    onClick={() => handleDownload(opt)}
                                    disabled={downloadingId === opt.id}
                                    className="kv-grouped-row"
                                    style={{
                                        width: '100%',
                                        borderLeft: 'none',
                                        borderRight: 'none',
                                        borderTop: 'none',
                                        background: downloadingId === opt.id ? 'var(--kv-accent-container)' : 'transparent',
                                        cursor: downloadingId === opt.id ? 'default' : 'pointer',
                                        justifyContent: 'space-between',
                                        textAlign: 'left',
                                    }}
                                >
                                    <div>
                                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '2px' }}>
                                            <span style={{ fontWeight: 600, fontSize: '15px', color: 'var(--kv-text-primary)' }}>{opt.label}</span>
                                            <span style={{
                                                fontSize: '11px',
                                                padding: '2px 7px',
                                                borderRadius: '6px',
                                                background: 'var(--kv-surface-elevated)',
                                                color: 'var(--kv-accent-blue)',
                                                fontWeight: 700,
                                            }}>
                                                {opt.container}
                                            </span>
                                            {opt.order >= 80 && (
                                                <span style={{
                                                    fontSize: '11px',
                                                    padding: '2px 7px',
                                                    borderRadius: '6px',
                                                    background: 'rgba(48, 209, 88, 0.16)',
                                                    color: '#30D158',
                                                    fontWeight: 700,
                                                }}>
                                                    HD
                                                </span>
                                            )}
                                        </div>
                                        <div style={{ fontSize: '12px', color: 'var(--kv-text-secondary)' }}>
                                            {opt.note || opt.resolution}
                                            {opt.size ? ` · ${opt.size}` : ''}
                                        </div>
                                    </div>
                                    <div style={{
                                        display: 'flex',
                                        alignItems: 'center',
                                        gap: '6px',
                                        color: 'var(--kv-accent-blue)',
                                        fontWeight: 600,
                                        fontSize: '13px',
                                        flexShrink: 0,
                                    }}>
                                        {downloadingId === opt.id ? (
                                            <span style={{ color: '#30D158', display: 'flex', alignItems: 'center', gap: '4px' }}>
                                                <IoCheckmarkCircle size={18} /> Starting...
                                            </span>
                                        ) : (
                                            <>
                                                <span>Download</span>
                                                <IoDownloadOutline size={16} />
                                            </>
                                        )}
                                    </div>
                                </button>
                            ))}
                        </div>
                    )}

                    {downloadSuccess && (
                        <div style={{
                            marginTop: '16px',
                            padding: '12px 16px',
                            borderRadius: '12px',
                            background: 'rgba(48, 209, 88, 0.14)',
                            border: '1px solid rgba(48, 209, 88, 0.30)',
                            display: 'flex',
                            alignItems: 'center',
                            gap: '10px',
                            fontSize: '13px',
                            color: '#30D158',
                        }}>
                            <IoCheckmarkCircle size={20} style={{ flexShrink: 0 }} />
                            <span>Download started ({downloadSuccess}).</span>
                        </div>
                    )}
                </div>
            </div>

            <style jsx>{`
                @keyframes slideUp {
                    from { transform: translateY(100%); opacity: 0; }
                    to { transform: translateY(0); opacity: 1; }
                }
                .download-spinner {
                    width: 28px;
                    height: 28px;
                    border: 3px solid var(--kv-border);
                    border-top-color: var(--kv-accent-blue);
                    border-radius: 50%;
                    margin: 0 auto;
                    animation: spin 0.8s linear infinite;
                }
                @keyframes spin {
                    to { transform: rotate(360deg); }
                }
            `}</style>
        </div>
    );
}
