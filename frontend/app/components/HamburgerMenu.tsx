'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import {
  IoHomeOutline,
  IoHome,
  IoFlameOutline,
  IoFlame,
  IoFlashOutline,
  IoFlash,
  IoPlayCircleOutline,
  IoPlayCircle,
  IoTimeOutline,
  IoBookmarkOutline,
  IoListOutline,
  IoDownloadOutline,
  IoSettingsOutline,
  IoCloseOutline,
  IoLibraryOutline,
} from 'react-icons/io5';
import { useSidebar } from '../context/SidebarContext';
import { useEffect } from 'react';
import { Logo } from '../icons';

export default function HamburgerMenu() {
  const pathname = usePathname();
  const { isMobileMenuOpen, closeMobileMenu } = useSidebar();

  const primaryItems = [
    {
      icon: (active: boolean) => (active ? <IoHome size={20} /> : <IoHomeOutline size={20} />),
      label: 'Home',
      path: '/',
    },
    {
      icon: (active: boolean) => (active ? <IoFlash size={20} /> : <IoFlashOutline size={20} />),
      label: 'Shorts',
      path: '/shorts',
    },
    {
      icon: (active: boolean) =>
        active ? <IoPlayCircle size={20} /> : <IoPlayCircleOutline size={20} />,
      label: 'Subscriptions',
      path: '/feed/subscriptions',
    },
    {
      icon: (active: boolean) => (active ? <IoFlame size={20} /> : <IoFlameOutline size={20} />),
      label: 'Trending',
      path: '/feed/trending',
    },
  ];

  const libraryItems = [
    { icon: () => <IoLibraryOutline size={20} />, label: 'Library', path: '/feed/library' },
    { icon: () => <IoTimeOutline size={20} />, label: 'History', path: '/feed/history' },
    { icon: () => <IoListOutline size={20} />, label: 'Playlists', path: '/playlists' },
    { icon: () => <IoBookmarkOutline size={20} />, label: 'Watch Later', path: '/feed/watch-later' },
    { icon: () => <IoDownloadOutline size={20} />, label: 'Downloads', path: '/downloads' },
    { icon: () => <IoSettingsOutline size={20} />, label: 'Settings', path: '/settings' },
  ];

  useEffect(() => {
    closeMobileMenu();
  }, [pathname, closeMobileMenu]);

  return (
    <>
      <div
        className={`drawer-backdrop ${isMobileMenuOpen ? 'open' : ''}`}
        onClick={closeMobileMenu}
        aria-hidden={!isMobileMenuOpen}
      />

      <aside
        className={`hamburger-drawer lg-floating ${isMobileMenuOpen ? 'open' : ''}`}
        aria-label="Navigation menu"
        aria-hidden={!isMobileMenuOpen}
      >
        <div className="drawer-header">
          <button
            type="button"
            className="yt-icon-btn"
            onClick={closeMobileMenu}
            title="Close Menu"
            aria-label="Close menu"
          >
            <IoCloseOutline size={22} />
          </button>
          <Link
            href="/"
            style={{ display: 'flex', alignItems: 'center' }}
            onClick={closeMobileMenu}
          >
            <Logo size={22} showText />
          </Link>
        </div>

        <div className="drawer-content">
          {primaryItems.map((item) => {
            const isActive = pathname === item.path;
            return (
              <Link
                key={item.label}
                href={item.path}
                className={`drawer-nav-item ${isActive ? 'active' : ''}`}
                onClick={closeMobileMenu}
              >
                <div className="drawer-nav-icon">{item.icon(isActive)}</div>
                <span className="drawer-nav-label">{item.label}</span>
              </Link>
            );
          })}

          <div className="drawer-divider" />

          {libraryItems.map((item) => {
            const isActive = pathname === item.path;
            return (
              <Link
                key={item.label}
                href={item.path}
                className={`drawer-nav-item ${isActive ? 'active' : ''}`}
                onClick={closeMobileMenu}
              >
                <div className="drawer-nav-icon">{item.icon()}</div>
                <span className="drawer-nav-label">{item.label}</span>
              </Link>
            );
          })}

          <div className="drawer-divider" />

          <div
            style={{
              padding: '10px 14px',
              fontSize: '12px',
              color: 'var(--kv-text-tertiary)',
              lineHeight: 1.5,
            }}
          >
            <p style={{ margin: 0, fontWeight: 600, color: 'var(--kv-text-primary)' }}>
              KV-Tube
            </p>
            <p style={{ margin: '2px 0 0' }}>Ad-free · SponsorBlock · Self-hosted</p>
          </div>
        </div>
      </aside>
    </>
  );
}
