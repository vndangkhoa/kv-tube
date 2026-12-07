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
  const observedSlotRef = useRef<HTMLElement | null>(null);
  const [slotRect, setSlotRect] = useState<{ top: number; left: number; width: number; height: number } | null>(null);
  const [isTheaterSlot, setIsTheaterSlot] = useState(false);

  const isWatchPage = pathname === '/watch';
  const hasVideo = Boolean(currentVideo?.id);
  const showFull = isWatchPage && hasVideo;
  const showMini = isMiniPlayerOpen && !isWatchPage && hasVideo;
  const isTransitioning = isNavigatingToWatch && !isWatchPage && hasVideo;
  const hidden = !showMini && !showFull && !isTransitioning;

  const updateSlotRect = useCallback(() => {
    if (!showFull) {
      setSlotRect(null);
      setIsTheaterSlot(false);
      return;
    }
    const slot = document.getElementById('watch-player-slot') || document.getElementById('watch-player-mount');
    if (slot) {
      setIsTheaterSlot(slot.dataset.theater === 'true');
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
      observedSlotRef.current = null;
      setSlotRect(null);
      setIsTheaterSlot(false);
    }
  }, [showFull, pathname, updateSlotRect]);

  useEffect(() => {
    if (!showFull) return;

    let ro: ResizeObserver | null = null;
    let slotSyncRaf = 0;

    const bindSlotObserver = () => {
      const slot = document.getElementById('watch-player-slot') || document.getElementById('watch-player-mount');
      if (slot && slot !== observedSlotRef.current) {
        if (ro) {
          ro.disconnect();
          ro = null;
        }
        observedSlotRef.current = slot;
        if (typeof ResizeObserver !== 'undefined') {
          ro = new ResizeObserver(() => updateSlotRect());
          ro.observe(slot);
          const container = slot.closest('.watch-page-container');
          if (container) ro.observe(container);
        }
      }
      if (slot) updateSlotRect();
    };

    const startSyncBurst = () => {
      if (slotSyncRaf) cancelAnimationFrame(slotSyncRaf);
      const start = performance.now();
      const step = () => {
        bindSlotObserver();
        updateSlotRect();
        if (performance.now() - start < 320) {
          slotSyncRaf = requestAnimationFrame(step);
        } else {
          slotSyncRaf = 0;
        }
      };
      slotSyncRaf = requestAnimationFrame(step);
    };

    bindSlotObserver();

    let mo: MutationObserver | null = null;
    if (typeof MutationObserver !== 'undefined') {
      mo = new MutationObserver(() => {
        bindSlotObserver();
      });
      mo.observe(document.body, { childList: true, subtree: true });
    }

    window.addEventListener('resize', updateSlotRect);
    window.addEventListener('orientationchange', updateSlotRect);
    window.addEventListener('scroll', updateSlotRect, { passive: true });
    window.addEventListener('kv-player-slot-change', startSyncBurst);
    document.addEventListener('transitionend', updateSlotRect, true);

    return () => {
      window.removeEventListener('resize', updateSlotRect);
      window.removeEventListener('orientationchange', updateSlotRect);
      window.removeEventListener('scroll', updateSlotRect);
      window.removeEventListener('kv-player-slot-change', startSyncBurst);
      document.removeEventListener('transitionend', updateSlotRect, true);
      if (slotSyncRaf) cancelAnimationFrame(slotSyncRaf);
      if (mo) mo.disconnect();
      if (ro) ro.disconnect();
      observedSlotRef.current = null;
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
        borderRadius: isTheaterSlot ? '0px' : '16px',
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