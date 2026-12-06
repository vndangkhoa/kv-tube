'use client';

import React, { createContext, useContext, useEffect, useState, useCallback } from 'react';
import {
  ThemeMode,
  THEME_PRESETS,
  generateMaterial3Theme,
  applyMaterial3Theme,
  extractDominantColor,
  ThemeColors,
} from '../utils/materialTheme';

interface ThemeContextType {
  theme: 'light' | 'dark';
  themeMode: ThemeMode;
  currentPreset: string;
  seedColor: string;
  colors: ThemeColors;
  toggleTheme: () => void;
  setThemeMode: (mode: ThemeMode) => void;
  setPreset: (presetId: string) => void;
  setCustomSeedColor: (hex: string) => void;
  adaptToThumbnail: (thumbnailUrl: string) => Promise<void>;
  resetDynamicColor: () => void;
}

const ThemeContext = createContext<ThemeContextType | undefined>(undefined);

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [themeMode, setThemeModeState] = useState<ThemeMode>('dark');
  const [currentPreset, setCurrentPreset] = useState<string>('cinema-crimson');
  const [seedColor, setSeedColor] = useState<string>('#D70015');
  const [ambientColor, setAmbientColor] = useState<string | null>(null);

  const colors = generateMaterial3Theme(seedColor, themeMode);

  useEffect(() => {
    try {
      const urlTheme =
        typeof window !== 'undefined'
          ? (new URLSearchParams(window.location.search).get('theme') as ThemeMode | null)
          : null;

      const savedMode =
        urlTheme ||
        (localStorage.getItem('kv_theme_mode') as ThemeMode | null) ||
        (localStorage.getItem('theme') as ThemeMode | null) ||
        'dark';

      // Migrate legacy M3 default seed (#3880ff / dynamic) to Cinema Crimson
      let savedPreset = localStorage.getItem('kv_theme_preset') || 'cinema-crimson';
      let savedSeed = localStorage.getItem('kv_theme_seed') || '#D70015';
      const migratedV3 = localStorage.getItem('kv_apple_hig_v1') === 'true';
      if (!migratedV3) {
        if (savedSeed.toLowerCase() === '#3880ff' || savedPreset === 'dynamic') {
          savedPreset = 'cinema-crimson';
          savedSeed = '#D70015';
        }
        localStorage.setItem('kv_apple_hig_v1', 'true');
      }

      if (savedMode) setThemeModeState(savedMode);
      setCurrentPreset(savedPreset);
      setSeedColor(savedSeed);

      const initialColors = generateMaterial3Theme(savedSeed, savedMode);
      applyMaterial3Theme(initialColors, savedMode);
    } catch (e) {
      console.error('Failed to load theme preference', e);
    }
  }, []);

  useEffect(() => {
    applyMaterial3Theme(colors, themeMode);
    if (ambientColor && typeof document !== 'undefined') {
      document.documentElement.style.setProperty('--ambient-glow', ambientColor);
    }
    try {
      localStorage.setItem('kv_theme_mode', themeMode);
      localStorage.setItem('theme', themeMode === 'light' ? 'light' : 'dark');
      localStorage.setItem('kv_theme_preset', currentPreset);
      localStorage.setItem('kv_theme_seed', seedColor);
    } catch {
      // ignore storage errors
    }
  }, [colors, themeMode, currentPreset, seedColor, ambientColor]);

  const setThemeMode = useCallback((mode: ThemeMode) => {
    setThemeModeState(mode);
  }, []);

  const toggleTheme = useCallback(() => {
    setThemeModeState((prev) => (prev === 'light' ? 'dark' : 'light'));
  }, []);

  const setPreset = useCallback((presetId: string) => {
    setCurrentPreset(presetId);
    setAmbientColor(null);
    const found = THEME_PRESETS.find((p) => p.id === presetId);
    if (found) {
      setSeedColor(found.seedColor);
    }
  }, []);

  const setCustomSeedColor = useCallback((hex: string) => {
    setCurrentPreset('custom');
    setAmbientColor(null);
    setSeedColor(hex);
  }, []);

  // Only adapts subtle theater ambient glow without mutating chrome/control colors
  const adaptToThumbnail = useCallback(
    async (thumbnailUrl: string) => {
      if (currentPreset !== 'dynamic' && currentPreset !== 'cinema-crimson') return;
      try {
        const dominant = await extractDominantColor(thumbnailUrl);
        if (dominant) {
          const isLight = themeMode === 'light';
          const c = dominant.replace('#', '');
          const num = parseInt(c, 16);
          if (!Number.isNaN(num)) {
            const r = (num >> 16) & 255;
            const g = (num >> 8) & 255;
            const b = num & 255;
            const glow = `rgba(${r}, ${g}, ${b}, ${isLight ? '0.10' : '0.24'})`;
            setAmbientColor(glow);
          }
        }
      } catch {
        // fallback silently
      }
    },
    [currentPreset, themeMode]
  );

  const resetDynamicColor = useCallback(() => {
    setAmbientColor(null);
  }, []);

  return (
    <ThemeContext.Provider
      value={{
        theme: themeMode === 'light' ? 'light' : 'dark',
        themeMode,
        currentPreset,
        seedColor,
        colors,
        toggleTheme,
        setThemeMode,
        setPreset,
        setCustomSeedColor,
        adaptToThumbnail,
        resetDynamicColor,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  const context = useContext(ThemeContext);
  if (context === undefined) {
    throw new Error('useTheme must be used within a ThemeProvider');
  }
  return context;
}
