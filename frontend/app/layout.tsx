import type { Metadata, Viewport } from 'next';
import './globals.css';

import Header from './components/Header';
import Sidebar from './components/Sidebar';
import MobileNav from './components/MobileNav';
import HamburgerMenu from './components/HamburgerMenu';
import MainContent from './components/MainContent';
import OrientationGuard from './components/OrientationGuard';
import PersistentPlayer from './components/PersistentPlayer';
import AuthGate from './components/AuthGate';
import { PlayerProvider } from './context/PlayerContext';
import { ThemeProvider } from './context/ThemeContext';
import { SidebarProvider } from './context/SidebarContext';

export const metadata: Metadata = {
  metadataBase: new URL(process.env.NEXT_PUBLIC_SITE_URL || 'https://u.khoavo.vndns.net'),
  title: 'KV-Tube',
  description: 'Ad-free self-hosted video streaming platform with background playback',
  manifest: '/manifest.json',
  icons: {
    icon: [
      { url: '/favicon.ico', sizes: 'any' },
      { url: '/icon.svg', type: 'image/svg+xml' },
      { url: '/icons/icon-192x192.png', sizes: '192x192', type: 'image/png' },
      { url: '/icons/icon-512x512.png', sizes: '512x512', type: 'image/png' },
    ],
    shortcut: ['/favicon.ico'],
    apple: [
      { url: '/apple-touch-icon.png', sizes: '180x180', type: 'image/png' },
      { url: '/icons/icon-192x192.png', sizes: '192x192', type: 'image/png' },
    ],
  },
  appleWebApp: {
    capable: true,
    statusBarStyle: 'black-translucent',
    title: 'KV-Tube',
    startupImage: [
      {
        url: '/apple-touch-icon.png',
        media: '(device-width: 1024px)',
      },
    ],
  },
  other: {
    'mobile-web-app-capable': 'yes',
    'apple-mobile-web-app-capable': 'yes',
    'apple-mobile-web-app-status-bar-style': 'black-translucent',
    'apple-mobile-web-app-title': 'KV-Tube',
    'application-name': 'KV-Tube',
    'theme-color': '#0B0B0D',
    'msapplication-TileColor': '#D70015',
  },
};

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  viewportFit: 'cover',
  themeColor: [
    { media: '(prefers-color-scheme: dark)', color: '#0B0B0D' },
    { media: '(prefers-color-scheme: light)', color: '#F2F2F7' },
  ],
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en" suppressHydrationWarning>
      <head>
        <meta name="color-scheme" content="dark light" />
        <link rel="preconnect" href="https://i.ytimg.com" crossOrigin="" />
        <link rel="preconnect" href="https://yt3.ggpht.com" crossOrigin="" />
        <link rel="dns-prefetch" href="https://i.ytimg.com" />
        <link rel="dns-prefetch" href="https://yt3.ggpht.com" />
        <script
          dangerouslySetInnerHTML={{
            __html: `
              (function() {
                try {
                  var params = new URLSearchParams(window.location.search);
                  var urlTheme = params.get('theme');
                  var stored = localStorage.getItem('kv_theme_mode') || localStorage.getItem('theme');
                  var theme = urlTheme || stored || 'dark';
                  if (urlTheme) {
                    localStorage.setItem('kv_theme_mode', urlTheme);
                    localStorage.setItem('theme', urlTheme === 'light' ? 'light' : 'dark');
                  }
                  document.documentElement.setAttribute('data-theme', theme);
                  document.documentElement.style.colorScheme = theme === 'light' ? 'light' : 'dark';
                  var tc = theme === 'light' ? '#F2F2F7' : (theme === 'amoled' ? '#000000' : '#0B0B0D');
                  var meta = document.querySelector('meta[name="theme-color"]:not([media])');
                  if (meta) meta.setAttribute('content', tc);
                } catch (e) {}
              })();
            `,
          }}
        />
        <script
          dangerouslySetInnerHTML={{
            __html: `
              if ('serviceWorker' in navigator) {
                window.addEventListener('load', function() {
                  navigator.serviceWorker.register('/sw.js');
                });
              }
            `,
          }}
        />
      </head>
      <body>
        <ThemeProvider>
          <SidebarProvider>
            <PlayerProvider>
              <Header />
              <Sidebar />
              <HamburgerMenu />
              <MainContent>
                <AuthGate>{children}</AuthGate>
              </MainContent>
              <div id="mini-player-mount" />
              <PersistentPlayer />
              <MobileNav />
              <OrientationGuard />
            </PlayerProvider>
          </SidebarProvider>
        </ThemeProvider>
      </body>
    </html>
  );
}
