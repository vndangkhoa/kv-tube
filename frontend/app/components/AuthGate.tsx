'use client';

import { useEffect, useState, useCallback } from 'react';
import { usePathname, useRouter } from 'next/navigation';

interface AuthGateState {
  checked: boolean;
  signedIn: boolean;
  requireLogin: boolean;
}

export default function AuthGate({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const [state, setState] = useState<AuthGateState>({
    checked: false,
    signedIn: true,
    requireLogin: false,
  });

  const checkAuth = useCallback(async () => {
    try {
      const res = await fetch('/api/auth/youtube', { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      setState({
        checked: true,
        signedIn: Boolean(data?.signedIn),
        requireLogin: Boolean(data?.requireLogin),
      });
    } catch {
      setState((prev) => ({ ...prev, checked: true }));
    }
  }, []);

  useEffect(() => {
    checkAuth();
    const onAuthChanged = () => {
      checkAuth();
    };
    window.addEventListener('kv:auth-changed', onAuthChanged);
    return () => window.removeEventListener('kv:auth-changed', onAuthChanged);
  }, [checkAuth]);

  const mustRedirect =
    state.checked && state.requireLogin && !state.signedIn && pathname !== '/settings';

  useEffect(() => {
    if (mustRedirect) {
      router.replace('/settings?tab=account&setup=1');
    }
  }, [mustRedirect, router]);

  if (mustRedirect) {
    return (
      <div
        style={{
          minHeight: '60vh',
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          gap: '12px',
          padding: '48px 24px',
          color: 'var(--yt-text-secondary)',
          textAlign: 'center',
        }}
      >
        <div
          style={{
            fontSize: '18px',
            fontWeight: 600,
            color: 'var(--yt-text-primary)',
          }}
        >
          Google sign-in required
        </div>
        <div style={{ fontSize: '14px', maxWidth: '420px' }}>
          Redirecting to Settings to connect your Google / YouTube account and activate this KV-Tube instance...
        </div>
      </div>
    );
  }

  return <>{children}</>;
}
