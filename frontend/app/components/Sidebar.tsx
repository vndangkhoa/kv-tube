'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useState, useEffect } from 'react';
import { useSidebar } from '../context/SidebarContext';
import { Logo } from '../icons';
import { getSubscriptions, Subscription } from '../storage';
import { useNotifications } from '../hooks/useNotifications';
import {
  IoHome,
  IoHomeOutline,
  IoFlash,
  IoFlashOutline,
  IoPlayCircle,
  IoPlayCircleOutline,
  IoLibrary,
  IoLibraryOutline,
  IoTimeOutline,
  IoListOutline,
  IoBookmarkOutline,
  IoThumbsUpOutline,
  IoDownloadOutline,
  IoMusicalNotesOutline,
  IoGameControllerOutline,
  IoNewspaperOutline,
  IoFlameOutline,
  IoMicOutline,
  IoSettingsOutline,
  IoChevronDownOutline,
  IoChevronForwardOutline,
  IoMenuOutline,
} from 'react-icons/io5';

export default function Sidebar() {
  const pathname = usePathname();
  const { isSidebarOpen, isWatchDrawerOpen, closeWatchDrawer } = useSidebar();
  const [subscriptions, setSubscriptions] = useState<Subscription[]>([]);
  const [showAllSubs, setShowAllSubs] = useState(false);
  const [showAllExplore, setShowAllExplore] = useState(false);
  const isWatchPage = pathname === '/watch';
  const { notifications, readIds } = useNotifications();

  const unreadChannelIds = new Set(
    notifications.filter((n) => !readIds.has(n.id)).map((n) => n.channelId)
  );

  useEffect(() => {
    closeWatchDrawer();
  }, [pathname, closeWatchDrawer]);

  useEffect(() => {
    try {
      setSubscriptions(getSubscriptions());
    } catch {}
  }, [pathname]);

  const miniNavItems = [
    {
      icon: (a: boolean) => (a ? <IoHome size={22} /> : <IoHomeOutline size={22} />),
      label: 'Home',
      path: '/',
    },
    {
      icon: (a: boolean) => (a ? <IoFlash size={22} /> : <IoFlashOutline size={22} />),
      label: 'Shorts',
      path: '/shorts',
    },
    {
      icon: (a: boolean) => (a ? <IoPlayCircle size={22} /> : <IoPlayCircleOutline size={22} />),
      label: 'Subs',
      path: '/feed/subscriptions',
    },
    {
      icon: (a: boolean) => (a ? <IoLibrary size={22} /> : <IoLibraryOutline size={22} />),
      label: 'Library',
      path: '/feed/library',
    },
    {
      icon: () => <IoSettingsOutline size={22} />,
      label: 'Settings',
      path: '/settings',
    },
  ];

  const mainNavItems = [
    { icon: (a: boolean) => (a ? <IoHome size={20} /> : <IoHomeOutline size={20} />), label: 'Home', path: '/' },
    { icon: (a: boolean) => (a ? <IoFlash size={20} /> : <IoFlashOutline size={20} />), label: 'Shorts', path: '/shorts' },
    { icon: (a: boolean) => (a ? <IoPlayCircle size={20} /> : <IoPlayCircleOutline size={20} />), label: 'Subscriptions', path: '/feed/subscriptions' },
  ];

  const youNavItems = [
    { icon: <IoLibraryOutline size={20} />, label: 'Library', path: '/feed/library' },
    { icon: <IoTimeOutline size={20} />, label: 'History', path: '/feed/history' },
    { icon: <IoListOutline size={20} />, label: 'Playlists', path: '/playlists' },
    { icon: <IoBookmarkOutline size={20} />, label: 'Watch later', path: '/feed/watch-later' },
    { icon: <IoThumbsUpOutline size={20} />, label: 'Liked videos', path: '/feed/liked' },
    { icon: <IoDownloadOutline size={20} />, label: 'Downloads', path: '/downloads' },
  ];

  const baseExploreItems = [
    { icon: <IoFlameOutline size={20} />, label: 'Trending', path: '/feed/trending' },
    { icon: <IoMusicalNotesOutline size={20} />, label: 'Music', path: '/?category=Music' },
    { icon: <IoGameControllerOutline size={20} />, label: 'Gaming', path: '/?category=Gaming' },
  ];

  const extraExploreItems = [
    { icon: <IoNewspaperOutline size={20} />, label: 'News', path: '/?category=News' },
    { icon: <IoMicOutline size={20} />, label: 'Podcasts', path: '/?category=Podcasts' },
  ];

  const exploreNavItems = showAllExplore ? [...baseExploreItems, ...extraExploreItems] : baseExploreItems;
  const displayedSubs = showAllSubs ? subscriptions : subscriptions.slice(0, 6);

  const renderFullContent = (onItemClick?: () => void) => (
    <div className="yt-sidebar-scrollable">
      <div className="yt-sidebar-section">
        {mainNavItems.map((item) => {
          const isActive = pathname === item.path;
          return (
            <Link
              key={item.label}
              href={item.path}
              onClick={onItemClick}
              className={`yt-sidebar-item ${isActive ? 'active' : ''}`}
            >
              <div className="yt-sidebar-item-icon">{item.icon(isActive)}</div>
              <span className="yt-sidebar-item-text">{item.label}</span>
            </Link>
          );
        })}
      </div>

      <div className="yt-sidebar-divider" />

      {/* Library */}
      <div className="yt-sidebar-section">
        <Link href="/feed/library" onClick={onItemClick} className="yt-sidebar-section-header">
          <span>Library</span>
          <IoChevronForwardOutline size={13} />
        </Link>

        {youNavItems.map((item) => {
          const isActive = pathname === item.path;
          return (
            <Link
              key={item.label}
              href={item.path}
              onClick={onItemClick}
              className={`yt-sidebar-item ${isActive ? 'active' : ''}`}
            >
              <div className="yt-sidebar-item-icon">{item.icon}</div>
              <span className="yt-sidebar-item-text">{item.label}</span>
            </Link>
          );
        })}
      </div>

      <div className="yt-sidebar-divider" />

      {/* Subscriptions */}
      <div className="yt-sidebar-section">
        <Link href="/feed/subscriptions" onClick={onItemClick} className="yt-sidebar-section-header">
          <span>Subscriptions</span>
          <IoChevronForwardOutline size={13} />
        </Link>

        {subscriptions.length === 0 ? (
          <div className="yt-sidebar-empty-subs">No subscriptions yet</div>
        ) : (
          <div>
            {displayedSubs.map((sub) => {
              const isSubActive = pathname === `/channel/${sub.channelId}`;
              const hasNewUpload = unreadChannelIds.has(sub.channelId);
              return (
                <Link
                  key={sub.channelId}
                  href={`/channel/${sub.channelId}`}
                  onClick={onItemClick}
                  className={`yt-sidebar-sub-item ${isSubActive ? 'active' : ''}`}
                  title={sub.channelName}
                >
                  <div className="yt-sidebar-sub-avatar">
                    <img
                      src={sub.channelAvatar || `/api/channel-avatar?id=${encodeURIComponent(sub.channelId)}`}
                      alt={sub.channelName}
                      onError={(e) => {
                        (e.currentTarget as HTMLImageElement).style.display = 'none';
                      }}
                    />
                    <span>{sub.channelName?.[0]?.toUpperCase() || 'C'}</span>
                  </div>
                  <span className="yt-sidebar-sub-name">{sub.channelName}</span>
                  {hasNewUpload && <div className="yt-sub-active-dot" />}
                </Link>
              );
            })}

            {subscriptions.length > 6 && (
              <button
                type="button"
                className="yt-sidebar-item"
                onClick={() => setShowAllSubs(!showAllSubs)}
              >
                <div className="yt-sidebar-item-icon">
                  <IoChevronDownOutline
                    size={17}
                    style={{ transform: showAllSubs ? 'rotate(180deg)' : 'none', transition: 'transform 0.2s' }}
                  />
                </div>
                <span className="yt-sidebar-item-text">
                  {showAllSubs ? 'Show fewer' : 'Show more'}
                </span>
              </button>
            )}
          </div>
        )}
      </div>

      <div className="yt-sidebar-divider" />

      {/* Explore */}
      <div className="yt-sidebar-section">
        <div className="yt-sidebar-section-header plain">
          <span>Explore</span>
        </div>

        {exploreNavItems.map((item) => {
          const isActive = pathname === item.path;
          return (
            <Link
              key={item.label}
              href={item.path}
              onClick={onItemClick}
              className={`yt-sidebar-item ${isActive ? 'active' : ''}`}
            >
              <div className="yt-sidebar-item-icon">{item.icon}</div>
              <span className="yt-sidebar-item-text">{item.label}</span>
            </Link>
          );
        })}

        <button
          type="button"
          className="yt-sidebar-item"
          onClick={() => setShowAllExplore(!showAllExplore)}
        >
          <div className="yt-sidebar-item-icon">
            <IoChevronDownOutline
              size={17}
              style={{ transform: showAllExplore ? 'rotate(180deg)' : 'none', transition: 'transform 0.2s' }}
            />
          </div>
          <span className="yt-sidebar-item-text">
            {showAllExplore ? 'Show fewer' : 'Show more'}
          </span>
        </button>
      </div>

      <div className="yt-sidebar-divider" />

      <div className="yt-sidebar-section">
        <Link
          href="/settings"
          onClick={onItemClick}
          className={`yt-sidebar-item ${pathname === '/settings' ? 'active' : ''}`}
        >
          <div className="yt-sidebar-item-icon">
            <IoSettingsOutline size={20} />
          </div>
          <span className="yt-sidebar-item-text">Settings</span>
        </Link>
      </div>

      <div className="yt-sidebar-footer">
        <div className="yt-footer-links">
          <span>Ad-Free</span>
          <span>SponsorBlock</span>
          <span>Zero Telemetry</span>
        </div>
        <div className="yt-footer-copy">© 2026 KV-Tube</div>
      </div>
    </div>
  );

  // On /watch: floating overlay drawer when user opens Guide
  if (isWatchPage) {
    if (!isWatchDrawerOpen) return null;
    return (
      <div style={{ position: 'fixed', inset: 0, zIndex: 1100, display: 'flex' }}>
        <div className="drawer-backdrop open" onClick={closeWatchDrawer} />
        <aside
          className="hamburger-drawer open lg-floating"
          aria-label="Watch guide drawer"
          style={{ zIndex: 1150 }}
        >
          <div className="drawer-header">
            <button
              type="button"
              className="yt-icon-btn"
              onClick={closeWatchDrawer}
              title="Close guide"
              aria-label="Close guide"
            >
              <IoMenuOutline size={22} />
            </button>
            <Logo size={22} />
          </div>
          <div style={{ flex: 1, overflowY: 'auto' }}>{renderFullContent(closeWatchDrawer)}</div>
        </aside>
      </div>
    );
  }

  return (
    <aside
      className={`yt-sidebar-container ${isSidebarOpen ? 'expanded' : 'collapsed'}`}
      aria-label="Sidebar navigation"
    >
      {isSidebarOpen ? (
        renderFullContent()
      ) : (
        <div className="yt-sidebar-mini">
          {miniNavItems.map((item) => {
            const isActive =
              item.path === '/' ? pathname === '/' : pathname.startsWith(item.path);
            return (
              <Link
                key={item.label}
                href={item.path}
                className={`yt-sidebar-mini-item ${isActive ? 'active' : ''}`}
                title={item.label}
                aria-label={item.label}
              >
                <div className="yt-sidebar-mini-icon">{item.icon(isActive)}</div>
                <span className="yt-sidebar-mini-label">{item.label}</span>
              </Link>
            );
          })}
        </div>
      )}
    </aside>
  );
}
