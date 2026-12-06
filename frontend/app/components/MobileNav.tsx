'use client';

import { useState, useEffect, useRef } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import {
  IoHome,
  IoHomeOutline,
  IoFlash,
  IoFlashOutline,
  IoPlayCircle,
  IoPlayCircleOutline,
  IoLibrary,
  IoLibraryOutline,
  IoSearch,
} from 'react-icons/io5';
import { triggerHapticSelection } from '../utils/nativeBridge';
import { usePlayer } from '../context/PlayerContext';

export default function MobileNav() {
  const pathname = usePathname();
  const router = useRouter();
  const { isMiniPlayerOpen } = usePlayer();
  const trackRef = useRef<HTMLDivElement>(null);
  const [showDock, setShowDock] = useState(false);
  const [hoveredIndex, setHoveredIndex] = useState<number | null>(null);
  const [dragIndex, setDragIndex] = useState<number | null>(null);

  useEffect(() => {
    const updateVisibility = () => {
      const w = window.innerWidth;
      const h = window.innerHeight;
      const isCompactPhone = w < 640;
      const isCompactLandscape = h <= 520 && w > h;
      setShowDock(isCompactPhone || isCompactLandscape);
    };
    updateVisibility();
    window.addEventListener('resize', updateVisibility);
    return () => window.removeEventListener('resize', updateVisibility);
  }, []);

  if (!showDock || pathname === '/watch' || isMiniPlayerOpen) {
    return null;
  }

  const navItems = [
    {
      label: 'Home',
      path: '/',
      icon: (active: boolean) =>
        active ? <IoHome size={20} /> : <IoHomeOutline size={20} />,
    },
    {
      label: 'Shorts',
      path: '/shorts',
      icon: (active: boolean) =>
        active ? <IoFlash size={20} /> : <IoFlashOutline size={20} />,
    },
    {
      label: 'Subs',
      path: '/feed/subscriptions',
      icon: (active: boolean) =>
        active ? <IoPlayCircle size={20} /> : <IoPlayCircleOutline size={20} />,
    },
    {
      label: 'Library',
      path: '/feed/library',
      icon: (active: boolean) =>
        active ? <IoLibrary size={20} /> : <IoLibraryOutline size={20} />,
    },
  ];

  const activeIndex = pathname.startsWith('/shorts')
    ? 1
    : pathname.startsWith('/feed/subscriptions')
      ? 2
      : pathname.startsWith('/feed') ||
          pathname.startsWith('/settings') ||
          pathname.startsWith('/downloads') ||
          pathname.startsWith('/playlists') ||
          pathname.startsWith('/playlist')
        ? 3
        : 0;

  const displayIndex = dragIndex ?? hoveredIndex ?? activeIndex;

  const indexFromClientX = (clientX: number): number | null => {
    const rect = trackRef.current?.getBoundingClientRect();
    if (!rect || rect.width <= 0) return null;
    const raw = Math.floor(((clientX - rect.left) / rect.width) * navItems.length);
    return Math.max(0, Math.min(navItems.length - 1, raw));
  };

  const handleTabClick = (isActive: boolean) => {
    triggerHapticSelection();
    if (isActive && typeof window !== 'undefined') {
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  };

  return (
    <div className="kv-mobile-dock-wrap">
      <nav
        className="mobile-nav lg-floating lg-capsule"
        aria-label="Primary navigation"
        onPointerLeave={() => {
          setHoveredIndex(null);
          setDragIndex(null);
        }}
        onTouchStart={(e) => {
          if (e.touches.length === 1 && window.innerHeight > 520) {
            const idx = indexFromClientX(e.touches[0].clientX);
            if (idx !== null) setDragIndex(idx);
          }
        }}
        onTouchMove={(e) => {
          if (e.touches.length === 1 && window.innerHeight > 520) {
            const idx = indexFromClientX(e.touches[0].clientX);
            if (idx !== null) setDragIndex(idx);
          }
        }}
        onTouchEnd={() => {
          if (dragIndex !== null && dragIndex !== activeIndex) {
            triggerHapticSelection();
            router.push(navItems[dragIndex].path);
          }
          setDragIndex(null);
        }}
        onTouchCancel={() => setDragIndex(null)}
      >
        <div className="mobile-nav-track" ref={trackRef}>
          <div
            className={`mobile-nav-slider ${hoveredIndex !== null || dragIndex !== null ? 'is-interactive' : ''}`}
            style={{ transform: `translate3d(${displayIndex * 100}%, 0, 0)` }}
            aria-hidden="true"
          />
          {navItems.map((item, idx) => {
            const isActive = idx === activeIndex;
            const isHighlighted = idx === displayIndex;
            const itemColor = isHighlighted
              ? 'var(--kv-text-primary)'
              : 'var(--kv-text-secondary)';

            return (
              <Link
                key={item.label}
                href={item.path}
                onPointerEnter={() => setHoveredIndex(idx)}
                onClick={() => handleTabClick(isActive)}
                className={`mobile-nav-item ${isActive ? 'active' : ''}`}
                aria-label={item.label}
                style={{ color: itemColor }}
              >
                <div
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    height: '22px',
                    color: isHighlighted && isActive ? 'var(--kv-accent)' : itemColor,
                  }}
                >
                  {item.icon(isHighlighted)}
                </div>
                <span
                  className="mobile-nav-label"
                  style={{
                    fontWeight: isHighlighted ? 600 : 500,
                    color: isHighlighted && isActive ? 'var(--kv-accent)' : itemColor,
                  }}
                >
                  {item.label}
                </span>
              </Link>
            );
          })}
        </div>
      </nav>

      {/* Detached Liquid Glass Search Orb (Apple iOS 26 tab bar pattern) */}
      <button
        type="button"
        className="kv-mobile-search-orb lg-floating"
        aria-label="Search"
        title="Search"
        onClick={() => {
          triggerHapticSelection();
          window.dispatchEvent(new CustomEvent('kv:open-search'));
        }}
      >
        <IoSearch size={21} />
      </button>
    </div>
  );
}
