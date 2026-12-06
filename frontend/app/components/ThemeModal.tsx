'use client';

import React from 'react';
import { useTheme } from '../context/ThemeContext';
import { THEME_PRESETS, ThemeMode } from '../utils/materialTheme';
import {
  IoCloseOutline,
  IoColorPaletteOutline,
  IoMoonOutline,
  IoSunnyOutline,
  IoFlashOutline,
  IoCheckmark,
} from 'react-icons/io5';

interface ThemeModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export default function ThemeModal({ isOpen, onClose }: ThemeModalProps) {
  const { themeMode, setThemeMode, currentPreset, setPreset, seedColor, setCustomSeedColor } = useTheme();

  if (!isOpen) return null;

  const modes: { id: ThemeMode; label: string; desc: string; icon: React.ReactNode }[] = [
    { id: 'dark', label: 'Dark', desc: 'Cinema Obsidian', icon: <IoMoonOutline size={18} /> },
    { id: 'amoled', label: 'AMOLED', desc: 'True Black', icon: <IoFlashOutline size={18} /> },
    { id: 'light', label: 'Light', desc: 'Apple Studio', icon: <IoSunnyOutline size={18} /> },
  ];

  return (
    <div
      className="drawer-backdrop open"
      onClick={onClose}
      style={{ zIndex: 1200, display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '16px' }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Appearance and Accent"
        className="dropdown-animated lg-floating lg-modal"
        onClick={(e) => e.stopPropagation()}
        style={{
          padding: '24px',
          width: '100%',
          maxWidth: '460px',
          color: 'var(--kv-text-primary)',
        }}
      >
        {/* Header */}
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '20px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            <div
              style={{
                width: '40px',
                height: '40px',
                borderRadius: '12px',
                backgroundColor: 'var(--kv-accent-container)',
                color: 'var(--kv-accent)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <IoColorPaletteOutline size={20} />
            </div>
            <div>
              <h3 style={{ fontSize: '18px', fontWeight: 700, margin: 0 }}>Appearance & Accent</h3>
              <p style={{ fontSize: '12px', color: 'var(--kv-text-secondary)', margin: '2px 0 0' }}>
                Cinema Obsidian & Liquid Glass
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="yt-icon-btn"
            aria-label="Close appearance modal"
            title="Close"
          >
            <IoCloseOutline size={22} />
          </button>
        </div>

        {/* Mode Selector */}
        <div style={{ marginBottom: '20px' }}>
          <div
            style={{
              fontSize: '12px',
              fontWeight: 600,
              textTransform: 'uppercase',
              letterSpacing: '0.04em',
              color: 'var(--kv-text-tertiary)',
              marginBottom: '10px',
            }}
          >
            Appearance
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '8px' }}>
            {modes.map((m) => {
              const active = themeMode === m.id;
              return (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => setThemeMode(m.id)}
                  style={{
                    padding: '12px 10px',
                    borderRadius: '14px',
                    border: active
                      ? '2px solid var(--kv-accent-blue)'
                      : '1px solid var(--kv-border)',
                    backgroundColor: active ? 'var(--kv-surface-elevated)' : 'var(--kv-surface)',
                    color: 'var(--kv-text-primary)',
                    display: 'flex',
                    flexDirection: 'column',
                    alignItems: 'center',
                    gap: '4px',
                    cursor: 'pointer',
                  }}
                >
                  {m.icon}
                  <span style={{ fontSize: '13px', fontWeight: 600 }}>{m.label}</span>
                  <span style={{ fontSize: '11px', color: 'var(--kv-text-secondary)' }}>{m.desc}</span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Curated Apple Accent Presets */}
        <div style={{ marginBottom: '18px' }}>
          <div
            style={{
              fontSize: '12px',
              fontWeight: 600,
              textTransform: 'uppercase',
              letterSpacing: '0.04em',
              color: 'var(--kv-text-tertiary)',
              marginBottom: '10px',
            }}
          >
            Accent
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: '8px' }}>
            {THEME_PRESETS.map((preset) => {
              const isActive = currentPreset === preset.id;
              return (
                <button
                  key={preset.id}
                  type="button"
                  onClick={() => setPreset(preset.id)}
                  style={{
                    padding: '10px 12px',
                    borderRadius: '12px',
                    border: isActive
                      ? `1.5px solid ${preset.seedColor}`
                      : '1px solid var(--kv-border)',
                    backgroundColor: isActive ? 'var(--kv-surface-elevated)' : 'var(--kv-surface)',
                    color: 'var(--kv-text-primary)',
                    display: 'flex',
                    alignItems: 'center',
                    gap: '10px',
                    cursor: 'pointer',
                    fontSize: '13px',
                    fontWeight: isActive ? 600 : 500,
                  }}
                >
                  <span
                    style={{
                      width: '16px',
                      height: '16px',
                      borderRadius: '50%',
                      backgroundColor: preset.seedColor,
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      flexShrink: 0,
                    }}
                  >
                    {isActive && <IoCheckmark size={11} color="#FFFFFF" />}
                  </span>
                  <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {preset.name}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Custom Accent Seed */}
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            paddingTop: '14px',
            borderTop: '1px solid var(--kv-border)',
          }}
        >
          <span style={{ fontSize: '13px', color: 'var(--kv-text-secondary)' }}>Custom Accent</span>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <input
              type="color"
              aria-label="Custom accent color"
              value={seedColor.startsWith('#') ? seedColor : '#D70015'}
              onChange={(e) => setCustomSeedColor(e.target.value)}
              style={{
                width: '32px',
                height: '32px',
                borderRadius: '50%',
                border: '1px solid var(--kv-border-strong)',
                cursor: 'pointer',
                background: 'transparent',
                padding: 0,
              }}
            />
            <span style={{ fontSize: '13px', fontFamily: 'var(--kv-font-mono)', color: 'var(--kv-text-primary)' }}>
              {seedColor.toUpperCase()}
            </span>
          </div>
        </div>
      </div>
    </div>
  );
}
