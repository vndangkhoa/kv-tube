'use client';

import Link from 'next/link';
import { useRouter, usePathname } from 'next/navigation';
import { useState, useRef, useEffect } from 'react';
import {
  IoMenuOutline,
  IoMicOutline,
  IoCloseOutline,
  IoArrowBack,
  IoNotificationsOutline,
  IoNotifications,
  IoCheckmarkDoneOutline,
  IoMoonOutline,
  IoSunnyOutline,
  IoFlashOutline,
  IoGlobeOutline,
  IoSettingsOutline,
  IoChevronForward,
  IoCheckmark,
  IoKeypadOutline,
  IoHelpCircleOutline,
  IoColorPaletteOutline,
  IoHome,
  IoHomeOutline,
  IoFlash,
  IoPlayCircle,
  IoPlayCircleOutline,
  IoLibrary,
  IoLibraryOutline,
} from 'react-icons/io5';
import { REGIONS, getRegionCookie, setRegionCookie } from './RegionSelector';
import ThemeModal from './ThemeModal';
import { useTheme } from '../context/ThemeContext';
import { useSidebar } from '../context/SidebarContext';
import { Logo, SearchIcon } from '../icons';
import { invidious } from '../services/invidious';
import { useNotifications } from '../hooks/useNotifications';
import { getThumbnailCascade } from '../utils';

export default function Header() {
  const [searchQuery, setSearchQuery] = useState('');
  const [isMobileSearchActive, setIsMobileSearchActive] = useState(false);
  const [isFocused, setIsFocused] = useState(false);
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [showSuggestions, setShowSuggestions] = useState(false);
  const [isThemeModalOpen, setIsThemeModalOpen] = useState(false);
  const [isListening, setIsListening] = useState(false);
  const [showAccountMenu, setShowAccountMenu] = useState(false);
  const [showNotifMenu, setShowNotifMenu] = useState(false);
  const [accountMenuView, setAccountMenuView] = useState<'main' | 'appearance' | 'location'>('main');
  const [selectedRegion, setSelectedRegion] = useState('VN');
  const [showShortcutsModal, setShowShortcutsModal] = useState(false);
  const [ytAuth, setYtAuth] = useState<{
    signedIn: boolean;
    profile: { name: string; handle: string; avatar: string } | null;
  }>({ signedIn: false, profile: null });

  const { themeMode, setThemeMode } = useTheme();

  const inputRef = useRef<HTMLInputElement>(null);
  const mobileInputRef = useRef<HTMLInputElement>(null);
  const suggestionsRef = useRef<HTMLDivElement>(null);
  const accountMenuRef = useRef<HTMLDivElement>(null);
  const notifMenuRef = useRef<HTMLDivElement>(null);
  const router = useRouter();
  const pathname = usePathname();
  const { toggleMobileMenu, toggleSidebar, toggleWatchDrawer } = useSidebar();

  const {
    notifications,
    unreadCount,
    readIds,
    isLoading: isLoadingNotifs,
    markAsRead,
    markAllAsRead,
  } = useNotifications();

  const handleHamburgerClick = () => {
    if (typeof window !== 'undefined' && window.innerWidth < 1024) {
      toggleMobileMenu();
    } else if (pathname === '/watch') {
      toggleWatchDrawer();
    } else {
      toggleSidebar();
    }
  };

  // Global keyboard shortcut `/` to focus search and custom event from mobile search orb
  useEffect(() => {
    const handleGlobalKey = (e: KeyboardEvent) => {
      if (
        e.key === '/' &&
        !e.metaKey &&
        !e.ctrlKey &&
        !e.altKey &&
        document.activeElement?.tagName !== 'INPUT' &&
        document.activeElement?.tagName !== 'TEXTAREA' &&
        !(document.activeElement as HTMLElement | null)?.isContentEditable
      ) {
        e.preventDefault();
        if (window.innerWidth >= 1024) {
          inputRef.current?.focus();
        } else {
          setIsMobileSearchActive(true);
        }
      }
    };
    const handleOpenSearch = () => setIsMobileSearchActive(true);

    window.addEventListener('keydown', handleGlobalKey);
    window.addEventListener('kv:open-search', handleOpenSearch);
    return () => {
      window.removeEventListener('keydown', handleGlobalKey);
      window.removeEventListener('kv:open-search', handleOpenSearch);
    };
  }, []);

  // Close menus on outside click or Escape
  useEffect(() => {
    function handleClickOutside(e: MouseEvent) {
      if (accountMenuRef.current && !accountMenuRef.current.contains(e.target as Node)) {
        setShowAccountMenu(false);
        setAccountMenuView('main');
      }
      if (notifMenuRef.current && !notifMenuRef.current.contains(e.target as Node)) {
        setShowNotifMenu(false);
      }
    }
    function handleEsc(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        setShowAccountMenu(false);
        setShowNotifMenu(false);
        setShowShortcutsModal(false);
      }
    }
    if (showAccountMenu || showNotifMenu || showShortcutsModal) {
      document.addEventListener('mousedown', handleClickOutside);
      document.addEventListener('keydown', handleEsc);
    }
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleEsc);
    };
  }, [showAccountMenu, showNotifMenu, showShortcutsModal]);

  useEffect(() => {
    setSelectedRegion(getRegionCookie());
    const handleRegionEvent = (e: any) => {
      if (e.detail?.region) {
        setSelectedRegion(e.detail.region);
      }
    };
    window.addEventListener('regionchange', handleRegionEvent);
    return () => window.removeEventListener('regionchange', handleRegionEvent);
  }, []);

  useEffect(() => {
    let active = true;
    const loadAuth = async () => {
      try {
        const res = await fetch('/api/auth/youtube', { cache: 'no-store' });
        if (!res.ok) return;
        const d = await res.json();
        if (active) {
          setYtAuth({
            signedIn: Boolean(d?.signedIn),
            profile: d?.profile || null,
          });
        }
      } catch {}
    };
    loadAuth();
    window.addEventListener('kv:auth-changed', loadAuth);
    return () => {
      active = false;
      window.removeEventListener('kv:auth-changed', loadAuth);
    };
  }, []);

  const handleSelectRegion = (code: string) => {
    setSelectedRegion(code);
    setRegionCookie(code);
    try {
      localStorage.setItem('kv_region', code);
    } catch {}
    window.dispatchEvent(new CustomEvent('regionchange', { detail: { region: code } }));
    router.refresh();
    setAccountMenuView('main');
  };

  const currentRegion = REGIONS.find((r) => r.code === selectedRegion) || REGIONS[0];

  useEffect(() => {
    const syncFromUrl = () => {
      if (window.location.pathname === '/search') {
        const q = new URLSearchParams(window.location.search).get('q') || '';
        setSearchQuery(q);
      }
    };
    syncFromUrl();
    window.addEventListener('popstate', syncFromUrl);
    return () => window.removeEventListener('popstate', syncFromUrl);
  }, [pathname]);

  useEffect(() => {
    if (!searchQuery.trim() || (!isFocused && !isMobileSearchActive)) {
      setSuggestions([]);
      setShowSuggestions(false);
      return;
    }
    let cancelled = false;
    const timer = setTimeout(async () => {
      try {
        const res = await invidious.getSuggestions(searchQuery);
        if (!cancelled) {
          setSuggestions(res.slice(0, 8));
          setShowSuggestions(res.length > 0);
        }
      } catch {
        if (!cancelled) {
          setSuggestions([]);
          setShowSuggestions(false);
        }
      }
    }, 200);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [searchQuery, isFocused, isMobileSearchActive]);

  const handleSearch = (e?: React.FormEvent, customQuery?: string) => {
    if (e) e.preventDefault();
    const q = (customQuery !== undefined ? customQuery : searchQuery).trim();
    if (q) {
      setSearchQuery(q);
      setIsMobileSearchActive(false);
      setIsFocused(false);
      setShowSuggestions(false);
      inputRef.current?.blur();
      mobileInputRef.current?.blur();
      router.push(`/search?q=${encodeURIComponent(q)}`);
    }
  };

  const handleVoiceSearch = () => {
    if (typeof window === 'undefined') return;
    const SpeechRecognition = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRecognition) {
      return;
    }

    const recognition = new SpeechRecognition();
    recognition.lang = 'en-US';
    recognition.interimResults = false;

    recognition.onstart = () => setIsListening(true);
    recognition.onresult = (event: any) => {
      const transcript = event.results[0][0].transcript;
      setSearchQuery(transcript);
      setIsListening(false);
      handleSearch(undefined, transcript);
    };
    recognition.onerror = () => setIsListening(false);
    recognition.onend = () => setIsListening(false);

    recognition.start();
  };

  useEffect(() => {
    if (isMobileSearchActive && mobileInputRef.current) {
      mobileInputRef.current.focus();
    }
  }, [isMobileSearchActive]);

  const tabletTabs = [
    {
      label: 'Home',
      path: '/',
      active: pathname === '/',
      icon: (a: boolean) => (a ? <IoHome size={16} /> : <IoHomeOutline size={16} />),
    },
    {
      label: 'Shorts',
      path: '/shorts',
      active: pathname.startsWith('/shorts'),
      icon: (a: boolean) => (a ? <IoFlash size={16} /> : <IoFlashOutline size={16} />),
    },
    {
      label: 'Subs',
      path: '/feed/subscriptions',
      active: pathname.startsWith('/feed/subscriptions'),
      icon: (a: boolean) => (a ? <IoPlayCircle size={16} /> : <IoPlayCircleOutline size={16} />),
    },
    {
      label: 'Library',
      path: '/feed/library',
      active:
        pathname.startsWith('/feed/library') ||
        pathname.startsWith('/feed/history') ||
        pathname.startsWith('/feed/liked') ||
        pathname.startsWith('/feed/watch-later') ||
        pathname.startsWith('/playlists') ||
        pathname.startsWith('/downloads'),
      icon: (a: boolean) => (a ? <IoLibrary size={16} /> : <IoLibraryOutline size={16} />),
    },
  ];

  return (
    <>
      <header className={`yt-header ${pathname === '/shorts' ? 'shorts-chromeless' : ''}`}>
        {!isMobileSearchActive ? (
          <>
            {/* Left: Sidebar Toggle & Brand */}
            <div className="yt-header-left">
              <button
                type="button"
                className="yt-icon-btn hamburger-btn hidden-mobile"
                onClick={handleHamburgerClick}
                title="Toggle sidebar"
                aria-label="Toggle sidebar"
              >
                <IoMenuOutline size={22} />
              </button>
              <Link href="/" className="yt-logo-link" title="KV-Tube Home" aria-label="KV-Tube Home">
                <Logo size={22} showText={true} />
              </Link>
            </div>

            {/* Tablet & Foldable Inner Top Tab Bar (640px - 1023px) */}
            <nav className="yt-header-tablet-tabs" aria-label="Primary sections">
              {tabletTabs.map((tab) => (
                <Link
                  key={tab.label}
                  href={tab.path}
                  className={`yt-header-tablet-tab ${tab.active ? 'active' : ''}`}
                >
                  {tab.icon(tab.active)}
                  <span>{tab.label}</span>
                </Link>
              ))}
            </nav>

            {/* Center: Unified Pill Search & Voice Button (>=1024px) */}
            <div className="yt-header-center hidden-mobile">
              <form className="yt-compound-search-form" onSubmit={(e) => handleSearch(e)}>
                <div className="yt-search-input-box">
                  <div className="yt-search-leading-icon" aria-hidden="true">
                    <SearchIcon size={16} />
                  </div>
                  <input
                    ref={inputRef}
                    type="text"
                    enterKeyHint="search"
                    aria-label="Search videos"
                    placeholder="Search KV-Tube"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    onFocus={() => {
                      setIsFocused(true);
                      if (suggestions.length > 0) setShowSuggestions(true);
                    }}
                    onBlur={() => {
                      setTimeout(() => {
                        setIsFocused(false);
                        setShowSuggestions(false);
                      }, 120);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Escape') {
                        setShowSuggestions(false);
                        setIsFocused(false);
                        inputRef.current?.blur();
                      }
                    }}
                  />
                  {!searchQuery && !isFocused && (
                    <kbd className="yt-search-kbd-hint" aria-hidden="true">
                      /
                    </kbd>
                  )}
                  {searchQuery && (
                    <button
                      type="button"
                      className="yt-search-clear-btn"
                      onClick={() => {
                        setSearchQuery('');
                        inputRef.current?.focus();
                      }}
                      title="Clear search"
                      aria-label="Clear search"
                    >
                      <IoCloseOutline size={18} />
                    </button>
                  )}
                </div>

                <button type="submit" className="yt-search-submit-btn" title="Search" aria-label="Search">
                  <SearchIcon size={17} />
                </button>
              </form>

              <button
                type="button"
                onClick={handleVoiceSearch}
                className={`yt-voice-btn ${isListening ? 'listening' : ''}`}
                title="Voice search"
                aria-label="Voice search"
              >
                <IoMicOutline size={19} />
              </button>

              {showSuggestions && suggestions.length > 0 && (
                <div ref={suggestionsRef} className="yt-search-suggestions">
                  {suggestions.map((item, idx) => (
                    <div
                      key={idx}
                      className="yt-suggestion-item"
                      onMouseDown={(e) => {
                        e.preventDefault();
                        handleSearch(undefined, item);
                      }}
                    >
                      <SearchIcon size={15} className="yt-suggestion-icon" />
                      <span>{item}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Right: Tablet Search Trigger, Notifications, Account */}
            <div className="yt-header-right">
              <button
                type="button"
                className="yt-icon-btn visible-tablet-search"
                style={{ display: 'none' }}
                onClick={() => setIsMobileSearchActive(true)}
                title="Search"
                aria-label="Search"
              >
                <SearchIcon size={20} />
              </button>

              {/* Notifications */}
              <div className="yt-notif-container" ref={notifMenuRef}>
                <button
                  type="button"
                  className="yt-icon-btn yt-notif-btn"
                  title="Notifications"
                  aria-label="Notifications"
                  onClick={() => {
                    setShowNotifMenu(!showNotifMenu);
                    setShowAccountMenu(false);
                  }}
                >
                  {unreadCount > 0 ? <IoNotifications size={21} /> : <IoNotificationsOutline size={21} />}
                  {unreadCount > 0 && (
                    <span className="yt-notif-badge">{unreadCount > 9 ? '9+' : unreadCount}</span>
                  )}
                </button>

                {showNotifMenu && (
                  <div className="yt-notif-dropdown">
                    <div className="yt-notif-dropdown-header">
                      <span className="yt-notif-dropdown-title">Notifications</span>
                      {unreadCount > 0 && (
                        <button
                          type="button"
                          className="yt-notif-mark-all-btn"
                          onClick={(e) => {
                            e.stopPropagation();
                            markAllAsRead();
                          }}
                          title="Mark all as read"
                        >
                          <IoCheckmarkDoneOutline size={16} />
                          <span>Mark all read</span>
                        </button>
                      )}
                    </div>

                    {isLoadingNotifs && notifications.length === 0 ? (
                      <div className="yt-notif-loading">
                        <div className="yt-notif-spinner" />
                        <span>Loading notifications...</span>
                      </div>
                    ) : notifications.length === 0 ? (
                      <div className="yt-notif-empty">
                        <IoNotificationsOutline size={40} style={{ opacity: 0.55 }} />
                        <p className="yt-notif-empty-title">No new notifications</p>
                        <p className="yt-notif-empty-desc">
                          Subscribe to channels to receive updates when new videos are posted.
                        </p>
                      </div>
                    ) : (
                      <div className="yt-notif-list">
                        {notifications.map((notif) => {
                          const isUnread = !readIds.has(notif.id);
                          return (
                            <div
                              key={notif.id}
                              className={`yt-notif-item ${isUnread ? 'unread' : ''}`}
                              onClick={() => {
                                markAsRead(notif.id);
                                setShowNotifMenu(false);
                                router.push(`/watch?v=${notif.videoId}`);
                              }}
                            >
                              {isUnread && <div className="yt-notif-unread-dot" />}
                              <div className="yt-notif-avatar">
                                <img
                                  src={
                                    notif.channelAvatar ||
                                    (notif.channelId
                                      ? `/api/channel-avatar?id=${encodeURIComponent(notif.channelId)}`
                                      : '')
                                  }
                                  alt={notif.channelTitle}
                                  loading="lazy"
                                  onError={(e) => {
                                    const el = e.currentTarget;
                                    if (el.dataset.fallback !== '1' && notif.channelId) {
                                      el.dataset.fallback = '1';
                                      el.src = `/api/channel-avatar?id=${encodeURIComponent(notif.channelId)}`;
                                    } else {
                                      el.style.display = 'none';
                                    }
                                  }}
                                />
                                <span>{notif.channelTitle?.[0]?.toUpperCase() || 'C'}</span>
                              </div>
                              <div className="yt-notif-content">
                                <div className="yt-notif-text">
                                  <span className="yt-notif-author">{notif.channelTitle}</span> uploaded: {notif.title}
                                </div>
                                <div className="yt-notif-time">{notif.publishedText}</div>
                              </div>
                              {(notif.thumbnail || notif.videoId) && (
                                <div className="yt-notif-thumb">
                                  <img
                                    src={notif.thumbnail || (notif.videoId ? getThumbnailCascade(notif.videoId, 0) : '')}
                                    alt=""
                                    loading="lazy"
                                    onError={(e) => {
                                      const el = e.currentTarget;
                                      const stage = parseInt(el.dataset.stage || '0', 10);
                                      const nextStage = stage + 1;
                                      el.dataset.stage = String(nextStage);
                                      if (notif.videoId) {
                                        const nextSrc = getThumbnailCascade(notif.videoId, nextStage);
                                        if (nextSrc) {
                                          el.src = nextSrc;
                                          return;
                                        }
                                      }
                                      el.style.display = 'none';
                                    }}
                                  />
                                </div>
                              )}
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </div>
                )}
              </div>

              {/* Account Popover (visible across mobile, tablet, and desktop) */}
              <div className="yt-account-menu-container" ref={accountMenuRef}>
                <button
                  type="button"
                  className="yt-avatar-btn"
                  onClick={() => {
                    if (showAccountMenu) {
                      setShowAccountMenu(false);
                      setAccountMenuView('main');
                    } else {
                      setShowAccountMenu(true);
                      setAccountMenuView('main');
                      setShowNotifMenu(false);
                    }
                  }}
                  title="Account & preferences"
                  aria-label="Account and preferences"
                >
                  <div className="yt-avatar-circle" style={{ overflow: 'hidden' }}>
                    {ytAuth.signedIn && ytAuth.profile?.avatar ? (
                      <img
                        src={ytAuth.profile.avatar}
                        alt={ytAuth.profile.name}
                        style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                      />
                    ) : (
                      <span>{ytAuth.profile?.name?.[0]?.toUpperCase() || 'K'}</span>
                    )}
                  </div>
                </button>

                {showAccountMenu && (
                  <div className="yt-account-dropdown">
                    {accountMenuView === 'main' && (
                      <>
                        <div className="yt-account-user-row">
                          <div className="yt-avatar-circle large" style={{ overflow: 'hidden' }}>
                            {ytAuth.signedIn && ytAuth.profile?.avatar ? (
                              <img
                                src={ytAuth.profile.avatar}
                                alt={ytAuth.profile.name}
                                style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                              />
                            ) : (
                              <span>{ytAuth.profile?.name?.[0]?.toUpperCase() || 'K'}</span>
                            )}
                          </div>
                          <div className="yt-account-user-meta">
                            <div className="yt-account-name">
                              {ytAuth.signedIn ? ytAuth.profile?.name || 'YouTube Account' : 'Not signed in'}
                            </div>
                            <div className="yt-account-handle">
                              {ytAuth.signedIn
                                ? ytAuth.profile?.handle || 'Connected · Innertube v5.0'
                                : 'Sign in required'}
                            </div>
                            <Link
                              href="/settings?tab=account"
                              className="yt-account-link"
                              onClick={() => setShowAccountMenu(false)}
                            >
                              {ytAuth.signedIn ? 'Manage Google Account' : 'Sign in with Google'}
                            </Link>
                          </div>
                        </div>

                        <div className="yt-account-divider" />

                        {/* Inline Apple Appearance Quick Switcher */}
                        <div style={{ padding: '4px 6px 8px' }}>
                          <div className="yt-segmented-control" style={{ width: '100%', display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)' }}>
                            {(
                              [
                                { id: 'dark', label: 'Dark', icon: <IoMoonOutline size={14} /> },
                                { id: 'amoled', label: 'OLED', icon: <IoFlashOutline size={14} /> },
                                { id: 'light', label: 'Light', icon: <IoSunnyOutline size={14} /> },
                              ] as const
                            ).map((m) => (
                              <button
                                key={m.id}
                                type="button"
                                className={`yt-segmented-btn ${themeMode === m.id ? 'active' : ''}`}
                                style={{ justifyContent: 'center', padding: '6px 8px' }}
                                onClick={() => setThemeMode(m.id)}
                              >
                                {m.icon}
                                <span>{m.label}</span>
                              </button>
                            ))}
                          </div>
                        </div>

                        <button
                          type="button"
                          className="yt-account-item"
                          onClick={() => {
                            setShowAccountMenu(false);
                            setIsThemeModalOpen(true);
                          }}
                        >
                          <div className="yt-account-item-icon">
                            <IoColorPaletteOutline size={19} />
                          </div>
                          <span className="yt-account-item-label">Appearance & Accent</span>
                        </button>

                        <button
                          type="button"
                          className="yt-account-item"
                          onClick={() => setAccountMenuView('location')}
                        >
                          <div className="yt-account-item-icon" style={{ fontSize: '17px' }}>
                            {currentRegion.flag === '🌐' ? <IoGlobeOutline size={19} /> : currentRegion.flag}
                          </div>
                          <span className="yt-account-item-label">Region: {currentRegion.label}</span>
                          <IoChevronForward size={16} className="yt-account-item-arrow" />
                        </button>

                        <div className="yt-account-divider" />

                        <Link
                          href="/settings"
                          className="yt-account-item"
                          onClick={() => setShowAccountMenu(false)}
                        >
                          <div className="yt-account-item-icon">
                            <IoSettingsOutline size={19} />
                          </div>
                          <span className="yt-account-item-label">Settings</span>
                        </Link>

                        <button
                          type="button"
                          className="yt-account-item hidden-mobile"
                          onClick={() => {
                            setShowAccountMenu(false);
                            setShowShortcutsModal(true);
                          }}
                        >
                          <div className="yt-account-item-icon">
                            <IoKeypadOutline size={19} />
                          </div>
                          <span className="yt-account-item-label">Keyboard shortcuts</span>
                        </button>

                        <Link
                          href="/settings?tab=instance"
                          className="yt-account-item"
                          onClick={() => setShowAccountMenu(false)}
                        >
                          <div className="yt-account-item-icon">
                            <IoHelpCircleOutline size={19} />
                          </div>
                          <span className="yt-account-item-label">Server & diagnostics</span>
                        </Link>
                      </>
                    )}

                    {accountMenuView === 'location' && (
                      <div className="yt-account-submenu">
                        <div className="yt-account-submenu-header">
                          <button
                            type="button"
                            className="yt-account-back-btn"
                            onClick={() => setAccountMenuView('main')}
                            title="Back"
                            aria-label="Back"
                          >
                            <IoArrowBack size={18} />
                          </button>
                          <span className="yt-account-submenu-title">Choose region</span>
                        </div>
                        <div className="yt-account-divider" />
                        <div className="yt-account-submenu-scroll">
                          {REGIONS.map((r) => (
                            <button
                              key={r.code}
                              type="button"
                              className="yt-account-item"
                              onClick={() => handleSelectRegion(r.code)}
                            >
                              <div className="yt-account-check-icon">
                                {selectedRegion === r.code && <IoCheckmark size={18} />}
                              </div>
                              <span style={{ fontSize: '17px', marginRight: '4px' }}>{r.flag}</span>
                              <span className="yt-account-item-label">{r.label}</span>
                            </button>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                )}
              </div>
            </div>
          </>
        ) : (
          /* Mobile & Tablet Search Overlay */
          <div className="mobile-search-bar">
            <button
              type="button"
              className="mobile-search-back"
              aria-label="Close search"
              title="Back"
              onClick={() => {
                setIsMobileSearchActive(false);
                setShowSuggestions(false);
                setIsFocused(false);
              }}
            >
              <IoArrowBack size={21} />
            </button>
            <form className="search-container" onSubmit={(e) => handleSearch(e)}>
              <div className="search-input-wrapper">
                <SearchIcon size={16} className="yt-search-leading-icon" />
                <input
                  ref={mobileInputRef}
                  type="text"
                  enterKeyHint="search"
                  aria-label="Search KV-Tube"
                  placeholder="Search KV-Tube"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  onFocus={() => {
                    setIsFocused(true);
                    if (suggestions.length > 0) setShowSuggestions(true);
                  }}
                  onBlur={() => {
                    setTimeout(() => {
                      setIsFocused(false);
                      setShowSuggestions(false);
                    }, 120);
                  }}
                  onKeyDown={(e) => {
                    if (e.key === 'Escape') {
                      setShowSuggestions(false);
                      setIsFocused(false);
                      setIsMobileSearchActive(false);
                    }
                  }}
                />
                {searchQuery && (
                  <button
                    type="button"
                    className="search-btn"
                    onClick={() => {
                      setSearchQuery('');
                      mobileInputRef.current?.focus();
                    }}
                    title="Clear"
                    aria-label="Clear search"
                  >
                    <IoCloseOutline size={18} />
                  </button>
                )}
                <button type="submit" className="search-btn" title="Search" aria-label="Submit search">
                  <SearchIcon size={17} />
                </button>
              </div>
            </form>
            {showSuggestions && suggestions.length > 0 && (
              <div className="yt-search-suggestions mobile">
                {suggestions.map((item, idx) => (
                  <div
                    key={idx}
                    className="yt-suggestion-item"
                    onMouseDown={(e) => {
                      e.preventDefault();
                      handleSearch(undefined, item);
                    }}
                  >
                    <SearchIcon size={15} className="yt-suggestion-icon" />
                    <span>{item}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </header>

      <ThemeModal isOpen={isThemeModalOpen} onClose={() => setIsThemeModalOpen(false)} />

      {showShortcutsModal && (
        <div
          className="drawer-backdrop open"
          onClick={() => setShowShortcutsModal(false)}
          style={{ zIndex: 1200, display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '16px' }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-label="Keyboard shortcuts"
            className="yt-shortcuts-modal dropdown-animated"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="yt-shortcuts-header">
              <h3 className="yt-shortcuts-title">Keyboard shortcuts</h3>
              <button
                type="button"
                className="yt-icon-btn"
                onClick={() => setShowShortcutsModal(false)}
                title="Close"
                aria-label="Close shortcuts"
              >
                <IoCloseOutline size={20} />
              </button>
            </div>
            <div className="yt-shortcuts-grid">
              {[
                ['Focus search', '/'],
                ['Play / Pause', 'k / Space'],
                ['Fullscreen', 'f'],
                ['Mute / Unmute', 'm'],
                ['Theater mode', 't'],
                ['Seek 10s', 'j / l'],
                ['Seek 5s', '← / →'],
                ['Volume up / down', '↑ / ↓'],
              ].map(([desc, key]) => (
                <div key={desc} className="yt-shortcut-row">
                  <span className="yt-shortcut-desc">{desc}</span>
                  <span className="yt-shortcut-key">{key}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </>
  );
}
