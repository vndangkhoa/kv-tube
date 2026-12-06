// Apple HIG + Cinema Obsidian Design Token & Dynamic Accent Engine
// Maintains exported symbol compatibility while delivering Apple two-tier semantic surfaces
// and WCAG AA/AAA calibrated contrast roles across Dark, AMOLED, and Light modes.

import { proxiedImageUrl } from '../utils';

export interface ThemeColors {
  primary: string;
  onPrimary: string;
  primaryContainer: string;
  onPrimaryContainer: string;

  secondary: string;
  onSecondary: string;
  secondaryContainer: string;
  onSecondaryContainer: string;

  tertiary: string;
  onTertiary: string;
  tertiaryContainer: string;
  onTertiaryContainer: string;

  surface: string;
  onSurface: string;
  surfaceVariant: string;
  onSurfaceVariant: string;

  surfaceContainerLowest: string;
  surfaceContainerLow: string;
  surfaceContainer: string;
  surfaceContainerHigh: string;
  surfaceContainerHighest: string;

  outline: string;
  outlineVariant: string;
  inverseSurface: string;
  inverseOnSurface: string;
  inversePrimary: string;

  // Apple HIG + Cinema Obsidian semantics
  brandRed: string;
  accentTint: string;
  accentBlue: string;
  textTertiary: string;
  ambientGlow: string;
  scrim: string;
}

export type ThemeMode = 'dark' | 'light' | 'amoled';

export interface ThemePreset {
  id: string;
  name: string;
  seedColor: string;
  type: 'dynamic' | 'preset';
}

export const THEME_PRESETS: ThemePreset[] = [
  { id: 'cinema-crimson', name: 'Cinema Crimson', seedColor: '#D70015', type: 'preset' },
  { id: 'apple-blue', name: 'Apple Blue', seedColor: '#0071E3', type: 'preset' },
  { id: 'graphite', name: 'Studio Graphite', seedColor: '#6E6E73', type: 'preset' },
  { id: 'emerald', name: 'Emerald', seedColor: '#1E8E3E', type: 'preset' },
  { id: 'amber', name: 'Warm Amber', seedColor: '#C97A00', type: 'preset' },
  { id: 'indigo', name: 'Midnight Indigo', seedColor: '#5856D6', type: 'preset' },
  { id: 'dynamic', name: 'Adaptive Glow', seedColor: '#D70015', type: 'dynamic' },
];

export function hexToRgb(hex: string): { r: number; g: number; b: number } {
  let c = hex.replace('#', '');
  if (c.length === 3) {
    c = c.split('').map((x) => x + x).join('');
  }
  const num = parseInt(c, 16);
  if (Number.isNaN(num)) return { r: 215, g: 0, b: 21 };
  return {
    r: (num >> 16) & 255,
    g: (num >> 8) & 255,
    b: num & 255,
  };
}

export function rgbToHex(r: number, g: number, b: number): string {
  const clamp = (v: number) => Math.max(0, Math.min(255, Math.round(v)));
  return '#' + [clamp(r), clamp(g), clamp(b)].map((x) => x.toString(16).padStart(2, '0')).join('');
}

export function rgbToHsl(r: number, g: number, b: number): { h: number; s: number; l: number } {
  r /= 255;
  g /= 255;
  b /= 255;
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  let h = 0;
  let s = 0;
  const l = (max + min) / 2;

  if (max !== min) {
    const d = max - min;
    s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    switch (max) {
      case r:
        h = (g - b) / d + (g < b ? 6 : 0);
        break;
      case g:
        h = (b - r) / d + 2;
        break;
      case b:
        h = (r - g) / d + 4;
        break;
    }
    h /= 6;
  }
  return { h: h * 360, s, l };
}

export function hslToRgb(h: number, s: number, l: number): { r: number; g: number; b: number } {
  h = ((h % 360) + 360) % 360;
  h /= 360;
  let r: number, g: number, b: number;

  if (s === 0) {
    r = g = b = l;
  } else {
    const hue2rgb = (p: number, q: number, t: number) => {
      if (t < 0) t += 1;
      if (t > 1) t -= 1;
      if (t < 1 / 6) return p + (q - p) * 6 * t;
      if (t < 1 / 2) return q;
      if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
      return p;
    };
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
    const p = 2 * l - q;
    r = hue2rgb(p, q, h + 1 / 3);
    g = hue2rgb(p, q, h);
    b = hue2rgb(p, q, h - 1 / 3);
  }
  return { r: r * 255, g: g * 255, b: b * 255 };
}

function resolveLightTint(seedHex: string): string {
  const { r, g, b } = hexToRgb(seedHex);
  const hsl = rgbToHsl(r, g, b);
  // Ensure accessible >= 4.5:1 on light surfaces
  const lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
  if (lum > 0.36) {
    const adjusted = hslToRgb(hsl.h, Math.min(0.85, Math.max(0.45, hsl.s)), 0.38);
    return rgbToHex(adjusted.r, adjusted.g, adjusted.b);
  }
  return seedHex;
}

function resolveDarkTint(seedHex: string): string {
  const normalized = seedHex.toUpperCase();
  if (normalized === '#D70015') return '#FF453A';
  if (normalized === '#0071E3') return '#0A84FF';
  if (normalized === '#6E6E73') return '#AEAEB2';
  if (normalized === '#1E8E3E') return '#30D158';
  if (normalized === '#C97A00') return '#FF9F0A';
  if (normalized === '#5856D6') return '#7D7AFF';
  const { r, g, b } = hexToRgb(seedHex);
  const hsl = rgbToHsl(r, g, b);
  const adjusted = hslToRgb(hsl.h, Math.min(0.9, Math.max(0.45, hsl.s)), 0.64);
  return rgbToHex(adjusted.r, adjusted.g, adjusted.b);
}

export function generateMaterial3Theme(seedHex: string = '#D70015', mode: ThemeMode = 'dark'): ThemeColors {
  const safeSeed = seedHex || '#D70015';
  const rgb = hexToRgb(safeSeed);
  const isDark = mode === 'dark' || mode === 'amoled';
  const isAmoled = mode === 'amoled';

  if (isDark) {
    const accentTint = resolveDarkTint(safeSeed);
    const tintRgb = hexToRgb(accentTint);
    const bg = isAmoled ? '#000000' : '#0B0B0D';
    const surface = isAmoled ? '#111113' : '#161619';
    const surfaceElevated = isAmoled ? '#1C1C1F' : '#222226';
    const surfaceHighest = isAmoled ? '#28282C' : '#2C2C30';

    return {
      primary: accentTint,
      onPrimary: '#FFFFFF',
      primaryContainer: `rgba(${tintRgb.r}, ${tintRgb.g}, ${tintRgb.b}, 0.18)`,
      onPrimaryContainer: accentTint,

      secondary: '#A1A1A6',
      onSecondary: '#0B0B0D',
      secondaryContainer: surfaceElevated,
      onSecondaryContainer: isAmoled ? '#FFFFFF' : '#F5F5F7',

      tertiary: '#0A84FF',
      onTertiary: '#FFFFFF',
      tertiaryContainer: 'rgba(10, 132, 255, 0.16)',
      onTertiaryContainer: '#64D2FF',

      surface,
      onSurface: isAmoled ? '#FFFFFF' : '#F5F5F7',
      surfaceVariant: surfaceElevated,
      onSurfaceVariant: '#A1A1A6',

      surfaceContainerLowest: bg,
      surfaceContainerLow: isAmoled ? '#0A0A0C' : '#121215',
      surfaceContainer: surface,
      surfaceContainerHigh: surfaceElevated,
      surfaceContainerHighest: surfaceHighest,

      outline: 'rgba(255, 255, 255, 0.18)',
      outlineVariant: 'rgba(255, 255, 255, 0.10)',
      inverseSurface: '#F5F5F7',
      inverseOnSurface: '#1D1D1F',
      inversePrimary: '#D70015',

      brandRed: '#D70015',
      accentTint,
      accentBlue: '#0A84FF',
      textTertiary: '#8E8E93',
      ambientGlow: `rgba(${rgb.r}, ${rgb.g}, ${rgb.b}, 0.24)`,
      scrim: 'rgba(0, 0, 0, 0.72)',
    };
  }

  const lightTint = resolveLightTint(safeSeed);
  const tintRgb = hexToRgb(lightTint);

  return {
    primary: lightTint,
    onPrimary: '#FFFFFF',
    primaryContainer: `rgba(${tintRgb.r}, ${tintRgb.g}, ${tintRgb.b}, 0.12)`,
    onPrimaryContainer: lightTint,

    secondary: '#515154',
    onSecondary: '#FFFFFF',
    secondaryContainer: '#E5E5EA',
    onSecondaryContainer: '#1D1D1F',

    tertiary: '#0071E3',
    onTertiary: '#FFFFFF',
    tertiaryContainer: 'rgba(0, 113, 227, 0.12)',
    onTertiaryContainer: '#0071E3',

    surface: '#FFFFFF',
    onSurface: '#1D1D1F',
    surfaceVariant: '#E5E5EA',
    onSurfaceVariant: '#515154',

    surfaceContainerLowest: '#F2F2F7',
    surfaceContainerLow: '#F9F9FB',
    surfaceContainer: '#FFFFFF',
    surfaceContainerHigh: '#E5E5EA',
    surfaceContainerHighest: '#D2D2D7',

    outline: 'rgba(0, 0, 0, 0.16)',
    outlineVariant: 'rgba(0, 0, 0, 0.09)',
    inverseSurface: '#1D1D1F',
    inverseOnSurface: '#F5F5F7',
    inversePrimary: '#FF453A',

    brandRed: '#D70015',
    accentTint: lightTint,
    accentBlue: '#0071E3',
    textTertiary: '#636366',
    ambientGlow: `rgba(${rgb.r}, ${rgb.g}, ${rgb.b}, 0.10)`,
    scrim: 'rgba(0, 0, 0, 0.36)',
  };
}

export function applyMaterial3Theme(colors: ThemeColors, mode: ThemeMode) {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  const isLight = mode === 'light';
  const isAmoled = mode === 'amoled';

  // Apple HIG + Cinema Obsidian CSS variables
  root.style.setProperty('--kv-bg', colors.surfaceContainerLowest);
  root.style.setProperty('--kv-surface', colors.surfaceContainer);
  root.style.setProperty('--kv-surface-elevated', colors.surfaceContainerHigh);
  root.style.setProperty('--kv-surface-highest', colors.surfaceContainerHighest);
  root.style.setProperty('--kv-text-primary', colors.onSurface);
  root.style.setProperty('--kv-text-secondary', colors.onSurfaceVariant);
  root.style.setProperty('--kv-text-tertiary', colors.textTertiary);
  root.style.setProperty('--kv-accent-crimson', colors.brandRed);
  root.style.setProperty('--kv-accent-crimson-tint', isLight ? '#D70015' : '#FF453A');
  root.style.setProperty('--kv-accent', colors.primary);
  root.style.setProperty('--kv-accent-container', colors.primaryContainer);
  root.style.setProperty('--kv-accent-blue', colors.accentBlue);
  root.style.setProperty('--kv-border', colors.outlineVariant);
  root.style.setProperty('--kv-border-strong', colors.outline);
  root.style.setProperty('--kv-scrim', colors.scrim);

  // Semantic M3 compatibility tokens mapped cleanly to Apple HIG tokens
  root.style.setProperty('--md-sys-color-primary', colors.primary);
  root.style.setProperty('--md-sys-color-on-primary', colors.onPrimary);
  root.style.setProperty('--md-sys-color-primary-container', colors.primaryContainer);
  root.style.setProperty('--md-sys-color-on-primary-container', colors.onPrimaryContainer);
  root.style.setProperty('--md-sys-color-secondary', colors.secondary);
  root.style.setProperty('--md-sys-color-on-secondary', colors.onSecondary);
  root.style.setProperty('--md-sys-color-secondary-container', colors.secondaryContainer);
  root.style.setProperty('--md-sys-color-on-secondary-container', colors.onSecondaryContainer);
  root.style.setProperty('--md-sys-color-tertiary', colors.tertiary);
  root.style.setProperty('--md-sys-color-on-tertiary', colors.onTertiary);
  root.style.setProperty('--md-sys-color-surface', colors.surface);
  root.style.setProperty('--md-sys-color-on-surface', colors.onSurface);
  root.style.setProperty('--md-sys-color-surface-variant', colors.surfaceVariant);
  root.style.setProperty('--md-sys-color-on-surface-variant', colors.onSurfaceVariant);
  root.style.setProperty('--md-sys-color-surface-container-lowest', colors.surfaceContainerLowest);
  root.style.setProperty('--md-sys-color-surface-container-low', colors.surfaceContainerLow);
  root.style.setProperty('--md-sys-color-surface-container', colors.surfaceContainer);
  root.style.setProperty('--md-sys-color-surface-container-high', colors.surfaceContainerHigh);
  root.style.setProperty('--md-sys-color-surface-container-highest', colors.surfaceContainerHighest);
  root.style.setProperty('--md-sys-color-outline', colors.outline);
  root.style.setProperty('--md-sys-color-outline-variant', colors.outlineVariant);
  root.style.setProperty('--md-sys-color-inverse-surface', colors.inverseSurface);
  root.style.setProperty('--md-sys-color-inverse-on-surface', colors.inverseOnSurface);

  // Legacy --yt-* mappings routed to Apple HIG semantic tokens
  root.style.setProperty('--yt-background', colors.surfaceContainerLowest);
  root.style.setProperty('--yt-surface', colors.surfaceContainer);
  root.style.setProperty('--yt-hover', colors.surfaceContainerHigh);
  root.style.setProperty('--yt-active', colors.surfaceContainerHighest);
  root.style.setProperty('--yt-border', colors.outlineVariant);
  root.style.setProperty('--yt-text-primary', colors.onSurface);
  root.style.setProperty('--yt-text-secondary', colors.onSurfaceVariant);
  root.style.setProperty('--yt-brand-red', colors.brandRed);
  root.style.setProperty('--yt-blue', colors.accentBlue);
  root.style.setProperty('--ambient-glow', colors.ambientGlow);
  root.style.setProperty('--background', colors.surfaceContainerLowest);
  root.style.setProperty('--foreground', colors.onSurface);

  root.style.setProperty(
    '--yt-shadow',
    isLight ? '0 4px 16px rgba(0, 0, 0, 0.08)' : isAmoled ? '0 6px 20px rgba(0, 0, 0, 0.9)' : '0 6px 20px rgba(0, 0, 0, 0.45)'
  );
  root.style.setProperty(
    '--yt-shadow-lg',
    isLight ? '0 12px 32px rgba(0, 0, 0, 0.12)' : isAmoled ? '0 14px 36px rgba(0, 0, 0, 0.96)' : '0 14px 36px rgba(0, 0, 0, 0.56)'
  );
  root.style.setProperty(
    '--yt-card-hover-shadow',
    isLight ? '0 8px 24px rgba(0, 0, 0, 0.08)' : '0 8px 24px rgba(0, 0, 0, 0.42)'
  );
  root.style.setProperty('--yt-thumb-placeholder', isLight ? '#E5E5EA' : isAmoled ? '#111113' : '#161619');

  root.setAttribute('data-theme', mode);
  root.style.colorScheme = isLight ? 'light' : 'dark';

  // Keep PWA status bar / browser chrome theme-color in sync
  const metaThemeColor = isLight ? '#F2F2F7' : isAmoled ? '#000000' : '#0B0B0D';
  const metas = document.querySelectorAll('meta[name="theme-color"]');
  if (metas.length > 0) {
    metas.forEach((m) => {
      if (!m.hasAttribute('media')) {
        m.setAttribute('content', metaThemeColor);
      }
    });
  }
}

export async function extractDominantColor(imageUrl: string): Promise<string> {
  if (typeof window === 'undefined' || !imageUrl) return '#D70015';

  const rawSanitizedUrl = proxiedImageUrl(imageUrl);
  const sanitizedUrl = /^https?:\/\//i.test(rawSanitizedUrl)
    ? `/api/proxy?url=${encodeURIComponent(rawSanitizedUrl)}`
    : rawSanitizedUrl;

  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = 'Anonymous';
    img.referrerPolicy = 'no-referrer';

    let resolved = false;
    const safeResolve = (color: string) => {
      if (!resolved) {
        resolved = true;
        resolve(color);
      }
    };

    const timer = setTimeout(() => safeResolve('#D70015'), 3000);

    img.onload = () => {
      clearTimeout(timer);
      try {
        const canvas = document.createElement('canvas');
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          safeResolve('#D70015');
          return;
        }

        canvas.width = 32;
        canvas.height = 32;
        ctx.drawImage(img, 0, 0, 32, 32);

        const data = ctx.getImageData(0, 0, 32, 32).data;
        let rTotal = 0;
        let gTotal = 0;
        let bTotal = 0;
        let count = 0;

        for (let i = 0; i < data.length; i += 16) {
          const r = data[i];
          const g = data[i + 1];
          const b = data[i + 2];
          const a = data[i + 3];

          if (a < 128) continue;
          const brightness = (r * 299 + g * 587 + b * 114) / 1000;
          if (brightness < 30 || brightness > 230) continue;

          rTotal += r;
          gTotal += g;
          bTotal += b;
          count++;
        }

        if (count > 0) {
          safeResolve(rgbToHex(rTotal / count, gTotal / count, bTotal / count));
        } else {
          safeResolve('#D70015');
        }
      } catch {
        safeResolve('#D70015');
      }
    };

    img.onerror = () => {
      clearTimeout(timer);
      safeResolve('#D70015');
    };

    img.src = sanitizedUrl;
  });
}
