'use client';

import { useState, useEffect } from 'react';

export interface ResponsiveGridCols {
  videoCols: number;
  shortsCols: number;
}

export function getGridColsForWidth(w: number): ResponsiveGridCols {
  if (w >= 2800) return { videoCols: 7, shortsCols: 8 };
  if (w >= 2240) return { videoCols: 6, shortsCols: 7 };
  if (w >= 1800) return { videoCols: 5, shortsCols: 6 };
  if (w >= 1360) return { videoCols: 4, shortsCols: 5 };
  if (w >= 1024) return { videoCols: 3, shortsCols: 5 };
  if (w >= 640) return { videoCols: 2, shortsCols: 4 };
  return { videoCols: 3, shortsCols: 4 };
}

export function useResponsiveGridCols(): ResponsiveGridCols {
  const [cols, setCols] = useState<ResponsiveGridCols>({ videoCols: 4, shortsCols: 5 });

  useEffect(() => {
    const sync = () => {
      const next = getGridColsForWidth(window.innerWidth);
      setCols((prev) =>
        prev.videoCols === next.videoCols && prev.shortsCols === next.shortsCols ? prev : next
      );
    };
    sync();
    window.addEventListener('resize', sync);
    return () => window.removeEventListener('resize', sync);
  }, []);

  return cols;
}
