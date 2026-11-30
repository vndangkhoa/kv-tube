'use client';

import { Suspense, useLayoutEffect, useEffect, useRef, useState, useCallback } from 'react';
import { usePathname } from 'next/navigation';
import { usePlayer } from '../context/PlayerContext';
import MaterialiousPlayer from '../watch/MaterialiousPlayer';

// Persistent Player Host:
// The single persistent player instance lives permanently under <body> in RootLayout.
// It is NEVER reparented or detached from the DOM tree, ensuring that the <video>
// element and its MediaSource / MSE decoder pipeline stay alive continuously across
// all route changes without resetting currentTime or re-buffering.
//
// On /watch: it is positioned over the #watch-player-slot placeholder.
// On other routes: it transitions into the floating miniplayer.
export default function PersistentPlayer() {
  const {
    currentVideo,
    isMiniPlayerOpen,
    isNavigatingToWatch,
    playNonce,
    loopMode,
    playNextInQueue,
    playPrevInQueue,
    watchHandlersRef,
  } = usePlayer();
  const pathname = usePathname();
  const hostRef = useRef<HTMLDivElement>(null);
  const [slotRect, setSlotRect] = useState<{ top: number; left: number; width: number; height: number } | null>(null);

  const isWatchPage = pathname === '/watch';
  const hasVideo = Boolean(currentVideo?.id);
  const showFull = isWatchPage && hasVideo;
  const showMini = isMiniPlayerOpen && !isWatchPage && hasVideo;
  const isTransitioning = isNavigatingToWatch && !isWatchPage && hasVideo;
  const hidden = !showMini && !showFull && !isTransitioning;

  const updateSlotRect = useCallback(() => {
    if (!showFull) {
      setSlotRect(null);
      return;
    }
    const slot = document.getElementById('watch-player-slot') || document.getElementById('watch-player-mount');
    if (slot) {
      const rect = slot.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0) {
        const newRect = {
          top: Math.round(rect.top + window.scrollY),
          left: Math.round(rect.left + window.scrollX),
          width: Math.round(rect.width),
          height: Math.round(rect.height),
        };
        setSlotRect((prev) => {
          if (
            prev &&
            prev.top === newRect.top &&
            prev.left === newRect.left &&
            prev.width === newRect.width &&
            prev.height === newRect.height
          ) {
            return prev;
          }
          return newRect;
        });
      }
    }
  }, [showFull]);

  useLayoutEffect(() => {
    if (showFull) {
      updateSlotRect();
      let count = 0;
      let rafId: number;
      const track = () => {
        updateSlotRect();
        count++;
        if (count < 30) {
          rafId = requestAnimationFrame(track);
        }
      };
      rafId = requestAnimationFrame(track);
      return () => cancelAnimationFrame(rafId);
    } else {
      setSlotRect(null);
    }
  }, [showFull, pathname, updateSlotRect]);

  useEffect(() => {
    if (!showFull) return;
    window.addEventListener('resize', updateSlotRect);
    window.addEventListener('orientationchange', updateSlotRect);
    window.addEventListener('scroll', updateSlotRect, { passive: true });

    const slot = document.getElementById('watch-player-slot') || document.getElementById('watch-player-mount');
    let ro: ResizeObserver | null = null;
    if (slot && typeof ResizeObserver !== 'undefined') {
      ro = new ResizeObserver(() => updateSlotRect());
      ro.observe(slot);
    }

    return () => {
      window.removeEventListener('resize', updateSlotRect);
      window.removeEventListener('orientationchange', updateSlotRect);
      window.removeEventListener('scroll', updateSlotRect);
      if (ro) ro.disconnect();
    };
  }, [showFull, updateSlotRect]);

  const getHostStyle = (): React.CSSProperties => {
    if (showFull && slotRect && slotRect.width > 0) {
      return {
        position: 'absolute',
        top: `${slotRect.top}px`,
        left: `${slotRect.left}px`,
        width: `${slotRect.width}px`,
        height: `${slotRect.height}px`,
        zIndex: 50,
        pointerEvents: 'auto',
        visibility: 'visible',
        opacity: 1,
        borderRadius: '16px',
        overflow: 'hidden',
        transition: 'opacity 0.15s ease',
      };
    }
    if (showFull) {
      // Non-zero, non-visibility-hidden while waiting for first slot measurement
      // so browser autoplay policies never throttle the active <video>.
      return {
        position: 'fixed',
        top: '64px',
        left: '0px',
        width: '1px',
        height: '1px',
        zIndex: -1,
        opacity: 0,
        overflow: 'hidden',
        pointerEvents: 'none',
      };
    }
    if (showMini) {
      return {
        position: 'fixed',
        zIndex: 1200,
        pointerEvents: 'auto',
        visibility: 'visible',
      };
    }
    return {
      position: 'fixed',
      left: '-9999px',
      top: '-9999px',
      width: '1px',
      height: '1px',
      opacity: 0,
      overflow: 'hidden',
      pointerEvents: 'none',
    };
  };

  return (
    <div
      ref={hostRef}
      id="persistent-player-host"
      style={getHostStyle()}
    >
      <Suspense fallback={null}>
        <MaterialiousPlayer
          videoId={currentVideo?.id || ''}
          title={currentVideo?.title}
          uploader={currentVideo?.uploader}
          thumbnail={currentVideo?.thumbnail}
          autoplay={hasVideo}
          playNonce={playNonce}
          loop={loopMode}
          compact={showMini}
          forcePaused={hidden || !hasVideo}
          onVideoEnd={() =>
            watchHandlersRef.current.onVideoEnd
              ? watchHandlersRef.current.onVideoEnd()
              : playNextInQueue(true)
          }
          onNext={() =>
            watchHandlersRef.current.onNext
              ? watchHandlersRef.current.onNext()
              : playNextInQueue(false)
          }
          onPrev={() =>
            watchHandlersRef.current.onPrev
              ? watchHandlersRef.current.onPrev()
              : playPrevInQueue()
          }
          onError={() => watchHandlersRef.current.onError?.()}
        />
      </Suspense>
    </div>
  );
}