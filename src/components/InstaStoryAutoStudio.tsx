import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Download, RefreshCw, Sparkles, X, Pencil, ChevronLeft } from 'lucide-react';

export interface AutoPhotoAsset {
  id: string;
  src: string;
  name: string;
  aspect: number;
  kind?: 'photo' | 'video';
  duration?: number;
}

function fmtDurShort(sec?: number) {
  if (!sec || !Number.isFinite(sec)) return 'VID';
  const s = Math.max(0, Math.floor(sec));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

export type FrameStyle =
  | 'none'
  | 'brackets'
  | 'l_accent'
  | 'stamp'
  | 'double_hair'
  | 'deco_corners'
  | 'ticks';

export interface AutoSlot {
  cx: number;
  cy: number;
  wFrac: number;
  hFrac: number;
  rotDeg?: number;
  assetIdx: number;
  borderPxFrac?: number;
  borderColor?: string;
  bottomPadFrac?: number;
  shadowAlpha?: number;
  offsetPlateColor?: string;
  offsetPlateDx?: number;
  offsetPlateDy?: number;
  outerKeylineColor?: string;
  frameStyle?: FrameStyle;
  frameColor?: string;
  tape?: boolean;
}

export interface DecorBlock {
  x: number;
  y: number;
  w: number;
  h: number;
  color: string;
  alpha?: number;
}

export interface AutoDesignSpec {
  id: string;
  name: string;
  tag: string;
  bgStart: string;
  bgEnd: string;
  lightCanvas?: boolean;
  accentColor: string;
  styleKind?:
    | 'clean'
    | 'film'
    | 'frame'
    | 'double_frame'
    | 'cinema'
    | 'neon'
    | 'hero'
    | 'crosshair';
  bgPhotoMode?: 'none' | 'blur_dark' | 'blur_light' | 'blur_warm' | 'mono_dark' | 'mono_blur';
  bgAssetIdx?: number;
  decorBlocks?: DecorBlock[];
  slots: AutoSlot[];
}

const ACCENT_CYCLES: [string, string, string][] = [
  ['#090A0E', '#171923', '#FFFFFF'],
  ['#F5F0E8', '#E5DDD0', '#1E1A16'],
  ['#1A1412', '#3B2821', '#E7CFAF'],
  ['#11181C', '#24363A', '#D6E8E5'],
  ['#1D1118', '#421C2C', '#F6D7DF'],
  ['#0A0F1F', '#1B1A3D', '#8CEBFF'],
  ['#EFECE6', '#DED7CA', '#8F3E28'],
];

function buildGridSlots(
  count: number,
  left: number,
  top: number,
  right: number,
  bottom: number,
  gap: number,
  borderPxFrac = 0,
  borderColor = '#FFFFFF',
  shadowAlpha = 0,
): AutoSlot[] {
  const n = Math.max(1, count);
  const areaW = Math.max(0.1, right - left);
  const areaH = Math.max(0.1, bottom - top);
  const cols = n <= 2 ? 1 : n <= 6 ? 2 : n <= 12 ? 3 : 4;
  const rows = Math.ceil(n / cols);
  const cellW = (areaW - gap * (cols - 1)) / cols;
  const cellH = (areaH - gap * (rows - 1)) / rows;
  const out: AutoSlot[] = [];
  for (let i = 0; i < n; i++) {
    const r = Math.floor(i / cols);
    const c = i % cols;
    const inRow = r === rows - 1 ? n - r * cols : cols;
    const rowW = inRow * cellW + (inRow - 1) * gap;
    const rowStart = left + (areaW - rowW) / 2;
    out.push({
      cx: rowStart + c * (cellW + gap) + cellW / 2,
      cy: top + r * (cellH + gap) + cellH / 2,
      wFrac: cellW,
      hFrac: cellH,
      rotDeg: 0,
      assetIdx: i,
      borderPxFrac,
      borderColor,
      shadowAlpha,
    });
  }
  return out;
}

function buildColumnsSlots(
  count: number,
  left: number,
  top: number,
  right: number,
  bottom: number,
  gap: number,
  borderPxFrac = 0,
  borderColor = '#FFFFFF',
  shadowAlpha = 0,
): AutoSlot[] {
  const n = Math.max(1, count);
  const areaW = Math.max(0.1, right - left);
  const areaH = Math.max(0.1, bottom - top);
  const colW = (areaW - gap * (n - 1)) / n;
  return Array.from({ length: n }).map((_, i) => ({
    cx: left + i * (colW + gap) + colW / 2,
    cy: top + areaH / 2,
    wFrac: colW,
    hFrac: areaH,
    rotDeg: 0,
    assetIdx: i,
    borderPxFrac,
    borderColor,
    shadowAlpha,
  }));
}

function generateDesigns(count: number, seed: number): AutoDesignSpec[] {
  const n = Math.max(1, count);
  const pal = (idx: number) => ACCENT_CYCLES[(idx + seed) % ACCENT_CYCLES.length];
  const shift = (i: number) => (i + seed) % n;
  const list: AutoDesignSpec[] = [];

  // 1. Blur Spotlight (Ambient dark blurred backdrop + borderless media + crisp corner brackets)
  list.push({
    id: 'blur_spotlight',
    name: 'Blur Spotlight',
    tag: 'Signature',
    bgStart: '#0B0C10',
    bgEnd: '#141722',
    accentColor: '#FFFFFF',
    bgPhotoMode: 'blur_dark',
    bgAssetIdx: shift(0),
    styleKind: 'double_frame',
    slots:
      n === 1
        ? [
            {
              cx: 0.5,
              cy: 0.5,
              wFrac: 0.78,
              hFrac: 0.62,
              assetIdx: 0,
              shadowAlpha: 0.44,
              frameStyle: 'brackets',
              frameColor: 'rgba(255,255,255,0.88)',
            },
          ]
        : buildGridSlots(Math.min(n, 6), 0.08, 0.1, 0.92, 0.9, 0.032, 0, '#FFFFFF', 0.36).map((s) => ({
            ...s,
            frameStyle: 'brackets' as FrameStyle,
            frameColor: 'rgba(255,255,255,0.75)',
          })),
  });

  // 2. Mono Pop (Grayscale dimmed full-bleed backdrop + pure borderless vivid color foreground)
  list.push({
    id: 'mono_pop',
    name: 'Mono Pop',
    tag: 'Editorial',
    bgStart: '#0A0A0D',
    bgEnd: '#0A0A0D',
    accentColor: '#F4F4F5',
    bgPhotoMode: 'mono_dark',
    bgAssetIdx: shift(0),
    styleKind: 'clean',
    slots:
      n === 1
        ? [
            {
              cx: 0.5,
              cy: 0.5,
              wFrac: 0.74,
              hFrac: 0.56,
              assetIdx: 0,
              shadowAlpha: 0.5,
            },
          ]
        : n === 2
        ? [
            { cx: 0.37, cy: 0.33, wFrac: 0.62, hFrac: 0.39, assetIdx: 0, shadowAlpha: 0.48 },
            { cx: 0.63, cy: 0.67, wFrac: 0.62, hFrac: 0.39, assetIdx: 1, shadowAlpha: 0.48 },
          ]
        : buildGridSlots(Math.min(n, 4), 0.09, 0.13, 0.91, 0.87, 0.024, 0, '#FFFFFF', 0.42),
  });

  // 3. Dual Split (Half Alabaster / Half Obsidian split + borderless media + gold opposing L-accent)
  list.push({
    id: 'dual_split',
    name: 'Dual Split',
    tag: 'Vogue',
    bgStart: '#F4EFE6',
    bgEnd: '#EFE8DC',
    lightCanvas: true,
    accentColor: '#121316',
    decorBlocks: [
      { x: 0.5, y: 0, w: 0.5, h: 1, color: '#0E0F14', alpha: 1 },
      { x: 0.05, y: 0.04, w: 0.9, h: 0.004, color: '#C8A97E', alpha: 0.85 },
      { x: 0.05, y: 0.956, w: 0.9, h: 0.004, color: '#C8A97E', alpha: 0.85 },
    ],
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.76, hFrac: 0.64, assetIdx: 0, shadowAlpha: 0.4, frameStyle: 'l_accent', frameColor: '#C8A97E' }]
        : n === 2
        ? [
            { cx: 0.36, cy: 0.31, wFrac: 0.6, hFrac: 0.38, assetIdx: 0, shadowAlpha: 0.36, frameStyle: 'l_accent', frameColor: '#C8A97E' },
            { cx: 0.64, cy: 0.68, wFrac: 0.6, hFrac: 0.38, assetIdx: 1, shadowAlpha: 0.4, frameStyle: 'l_accent', frameColor: '#C8A97E' },
          ]
        : [
            { cx: 0.5, cy: 0.31, wFrac: 0.8, hFrac: 0.42, assetIdx: 0, shadowAlpha: 0.36, frameStyle: 'l_accent', frameColor: '#C8A97E' },
            ...buildGridSlots(Math.min(n - 1, 4), 0.07, 0.56, 0.93, 0.9, 0.022, 0, '#FFFFFF', 0.32).map((s, i) => ({
              ...s,
              assetIdx: i + 1,
            })),
          ],
  });

  // 4. Champagne Atelier (Deep Espresso + borderless media + stepped Art-Deco gold corners)
  list.push({
    id: 'champagne_atelier',
    name: 'Champagne',
    tag: 'Luxury',
    bgStart: '#18120F',
    bgEnd: '#2B1E18',
    accentColor: '#DEC298',
    styleKind: 'double_frame',
    slots:
      n === 1
        ? [
            {
              cx: 0.49,
              cy: 0.49,
              wFrac: 0.74,
              hFrac: 0.6,
              assetIdx: 0,
              offsetPlateColor: 'rgba(222,194,152,0.18)',
              offsetPlateDx: 0.036,
              offsetPlateDy: 0.02,
              shadowAlpha: 0.42,
              frameStyle: 'deco_corners',
              frameColor: '#DEC298',
            },
          ]
        : buildGridSlots(Math.min(n, 4), 0.09, 0.12, 0.9, 0.88, 0.04, 0, '#DEC298', 0.34).map((s) => ({
            ...s,
            offsetPlateColor: 'rgba(222,194,152,0.16)',
            offsetPlateDx: 0.022,
            offsetPlateDy: 0.014,
            frameStyle: 'deco_corners' as FrameStyle,
            frameColor: '#DEC298',
          })),
  });

  // 5. Cinema Scope (True anamorphic matte bars + pure borderless widescreen cuts + viewfinder ticks)
  list.push({
    id: 'cinema_scope',
    name: 'Cinema Scope',
    tag: 'Film',
    bgStart: '#060709',
    bgEnd: '#0D0E13',
    accentColor: '#E5E7EB',
    styleKind: 'cinema',
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.92, hFrac: 0.36, assetIdx: 0, frameStyle: 'ticks', frameColor: 'rgba(255,255,255,0.68)' }]
        : n === 2
        ? [
            { cx: 0.5, cy: 0.32, wFrac: 0.92, hFrac: 0.3, assetIdx: 0, frameStyle: 'ticks', frameColor: 'rgba(255,255,255,0.55)' },
            { cx: 0.5, cy: 0.68, wFrac: 0.92, hFrac: 0.3, assetIdx: 1, frameStyle: 'ticks', frameColor: 'rgba(255,255,255,0.55)' },
          ]
        : n === 3
        ? [
            { cx: 0.5, cy: 0.23, wFrac: 0.96, hFrac: 0.235, assetIdx: 0 },
            { cx: 0.5, cy: 0.5, wFrac: 0.96, hFrac: 0.235, assetIdx: 1 },
            { cx: 0.5, cy: 0.77, wFrac: 0.96, hFrac: 0.235, assetIdx: 2 },
          ]
        : buildGridSlots(Math.min(n, 6), 0.03, 0.11, 0.97, 0.89, 0.014, 0, '#404452'),
  });

  // 6. Frosted Glass (Bright airy blurred backdrop + borderless media + fine floating double hairline)
  list.push({
    id: 'frosted_glass',
    name: 'Frosted Glass',
    tag: 'Modern',
    bgStart: '#ECEFF4',
    bgEnd: '#DDE3EC',
    lightCanvas: true,
    accentColor: '#1E293B',
    bgPhotoMode: 'blur_light',
    bgAssetIdx: shift(0),
    styleKind: 'frame',
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.74, hFrac: 0.58, assetIdx: 0, shadowAlpha: 0.24, frameStyle: 'double_hair', frameColor: 'rgba(30,41,59,0.55)' }]
        : buildGridSlots(Math.min(n, 6), 0.08, 0.1, 0.92, 0.9, 0.034, 0, '#FFFFFF', 0.22).map((s) => ({
            ...s,
            frameStyle: 'double_hair' as FrameStyle,
            frameColor: 'rgba(30,41,59,0.45)',
          })),
  });

  // 7. Asymmetric Vogue (Borderless editorial cuts + sleek bronze opposing L-accent)
  list.push({
    id: 'vogue_asym',
    name: 'Lookbook',
    tag: 'Fashion',
    bgStart: '#F7F4EF',
    bgEnd: '#EAE3D8',
    lightCanvas: true,
    accentColor: '#1B1917',
    decorBlocks: [
      { x: 0.0, y: 0.0, w: 0.34, h: 1, color: '#211D1A', alpha: 1 },
      { x: 0.06, y: 0.06, w: 0.88, h: 0.003, color: '#C4A484', alpha: 0.9 },
    ],
    slots:
      n === 1
        ? [{ cx: 0.54, cy: 0.5, wFrac: 0.74, hFrac: 0.66, assetIdx: 0, shadowAlpha: 0.34, frameStyle: 'l_accent', frameColor: '#C4A484' }]
        : n === 2
        ? [
            { cx: 0.58, cy: 0.43, wFrac: 0.68, hFrac: 0.56, assetIdx: 0, shadowAlpha: 0.34, frameStyle: 'l_accent', frameColor: '#C4A484' },
            { cx: 0.28, cy: 0.75, wFrac: 0.42, hFrac: 0.28, assetIdx: 1, shadowAlpha: 0.38 },
          ]
        : [
            { cx: 0.61, cy: 0.39, wFrac: 0.68, hFrac: 0.56, assetIdx: 0, shadowAlpha: 0.34, frameStyle: 'l_accent', frameColor: '#C4A484' },
            { cx: 0.26, cy: 0.72, wFrac: 0.4, hFrac: 0.28, assetIdx: 1, shadowAlpha: 0.36 },
            { cx: 0.72, cy: 0.79, wFrac: 0.44, hFrac: 0.22, assetIdx: 2, shadowAlpha: 0.34 },
          ],
  });

  // 8. Obsidian Offset (Borderless sharp cuts + terracotta offset plate + opposing L-accent)
  list.push({
    id: 'obsidian_offset',
    name: 'Studio Plate',
    tag: 'Agency',
    bgStart: '#0D0E12',
    bgEnd: '#191B24',
    accentColor: '#E07A5F',
    decorBlocks: [{ x: 0.08, y: 0.0, w: 0.012, h: 1, color: '#E07A5F', alpha: 0.7 }],
    slots:
      n === 1
        ? [
            {
              cx: 0.5,
              cy: 0.49,
              wFrac: 0.76,
              hFrac: 0.62,
              assetIdx: 0,
              offsetPlateColor: '#E07A5F',
              offsetPlateDx: 0.04,
              offsetPlateDy: 0.024,
              shadowAlpha: 0.44,
              frameStyle: 'l_accent',
              frameColor: '#FFFFFF',
            },
          ]
        : buildGridSlots(Math.min(n, 4), 0.12, 0.1, 0.88, 0.88, 0.042, 0, '#FFFFFF', 0.38).map((s) => ({
            ...s,
            offsetPlateColor: '#E07A5F',
            offsetPlateDx: 0.022,
            offsetPlateDy: 0.014,
            frameStyle: 'l_accent' as FrameStyle,
            frameColor: 'rgba(255,255,255,0.85)',
          })),
  });

  // 9. Gallery Triptych (Museum alabaster + borderless prints + fine floating double hairline)
  list.push({
    id: 'gallery_triptych',
    name: 'Museum Stack',
    tag: 'Gallery',
    bgStart: '#F8F5F0',
    bgEnd: '#EFEAE0',
    lightCanvas: true,
    accentColor: '#2B2622',
    styleKind: 'double_frame',
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.72, hFrac: 0.58, assetIdx: 0, shadowAlpha: 0.16, frameStyle: 'double_hair', frameColor: 'rgba(43,38,34,0.65)' }]
        : n === 2
        ? [
            { cx: 0.5, cy: 0.3, wFrac: 0.74, hFrac: 0.32, assetIdx: 0, shadowAlpha: 0.14, frameStyle: 'double_hair', frameColor: 'rgba(43,38,34,0.58)' },
            { cx: 0.5, cy: 0.7, wFrac: 0.74, hFrac: 0.32, assetIdx: 1, shadowAlpha: 0.14, frameStyle: 'double_hair', frameColor: 'rgba(43,38,34,0.58)' },
          ]
        : buildGridSlots(Math.min(n, 6), 0.09, 0.09, 0.91, 0.91, 0.03, 0, '#4A433C', 0.12).map((s) => ({
            ...s,
            frameStyle: 'double_hair' as FrameStyle,
            frameColor: 'rgba(74,67,60,0.48)',
          })),
  });

  // 10. Darkroom 35mm (Authentic film gate with sprocket holes + borderless frames + ticks)
  list.push({
    id: 'filmstrip_pro',
    name: 'Darkroom 35mm',
    tag: 'Analog',
    bgStart: '#08090B',
    bgEnd: '#121318',
    accentColor: '#D6D3D1',
    styleKind: 'film',
    slots: buildGridSlots(Math.min(n, 4), 0.15, 0.07, 0.85, 0.93, 0.032, 0, '#3F3F46', 0.3).map((s) => ({
      ...s,
      frameStyle: 'ticks' as FrameStyle,
      frameColor: 'rgba(214,211,209,0.58)',
    })),
  });

  // 11. Cascade Stack (Pure borderless overlapping diagonal layers over blurred ambient backdrop)
  list.push({
    id: 'cascade_stack',
    name: 'Cascade',
    tag: 'Dynamic',
    bgStart: '#12131A',
    bgEnd: '#1F2130',
    accentColor: '#FFFFFF',
    bgPhotoMode: 'blur_dark',
    bgAssetIdx: shift(Math.min(n - 1, 1)),
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.8, hFrac: 0.64, rotDeg: -2, assetIdx: 0, shadowAlpha: 0.48 }]
        : n === 2
        ? [
            { cx: 0.37, cy: 0.32, wFrac: 0.62, hFrac: 0.4, assetIdx: 0, shadowAlpha: 0.46 },
            { cx: 0.63, cy: 0.67, wFrac: 0.62, hFrac: 0.4, assetIdx: 1, shadowAlpha: 0.5 },
          ]
        : [
            { cx: 0.32, cy: 0.23, wFrac: 0.55, hFrac: 0.3, assetIdx: 0, shadowAlpha: 0.42 },
            { cx: 0.5, cy: 0.5, wFrac: 0.57, hFrac: 0.3, assetIdx: 1, shadowAlpha: 0.48 },
            { cx: 0.68, cy: 0.77, wFrac: 0.55, hFrac: 0.3, assetIdx: 2, shadowAlpha: 0.52 },
          ],
  });

  // 12. Terracotta Split (Warm sand & terracotta block + borderless media + cream brackets)
  list.push({
    id: 'terracotta_split',
    name: 'Terracotta',
    tag: 'Warm',
    bgStart: '#F2E7DC',
    bgEnd: '#E7D5C4',
    lightCanvas: true,
    accentColor: '#7C3220',
    decorBlocks: [
      { x: 0, y: 0.62, w: 1, h: 0.38, color: '#7C3220', alpha: 1 },
      { x: 0.06, y: 0.05, w: 0.88, h: 0.003, color: '#7C3220', alpha: 0.6 },
    ],
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.52, wFrac: 0.76, hFrac: 0.62, assetIdx: 0, shadowAlpha: 0.32, frameStyle: 'brackets', frameColor: '#FBF5EC' }]
        : buildGridSlots(Math.min(n, 4), 0.08, 0.1, 0.92, 0.9, 0.032, 0, '#FFFFFF', 0.28).map((s) => ({
            ...s,
            frameStyle: 'brackets' as FrameStyle,
            frameColor: '#FBF5EC',
          })),
  });

  // 13. Vertical Split Columns (Pure borderless high-fashion side-by-side vertical slices)
  list.push({
    id: 'vertical_slices',
    name: 'Vertical Slice',
    tag: 'Lookbook',
    bgStart: '#0C0D11',
    bgEnd: '#191B22',
    accentColor: '#FFFFFF',
    slots: buildColumnsSlots(Math.min(Math.max(n, 2), 4), 0.03, 0.06, 0.97, 0.94, 0.014, 0, '#FFFFFF', 0.28),
  });

  // 14. Full-Bleed Hero + Inset Strip (Edge-to-edge hero + borderless floating strip with brackets)
  const heroSlots: AutoSlot[] = [{ cx: 0.5, cy: 0.5, wFrac: 1, hFrac: 1, assetIdx: 0 }];
  if (n > 1) {
    heroSlots.push(
      ...buildGridSlots(Math.min(n - 1, 4), 0.06, 0.71, 0.94, 0.93, 0.024, 0, '#FFFFFF', 0.45).map((s, i) => ({
        ...s,
        assetIdx: i + 1,
        frameStyle: 'brackets' as FrameStyle,
        frameColor: 'rgba(255,255,255,0.88)',
      })),
    );
  }
  list.push({
    id: 'hero_pro',
    name: 'Hero Inset',
    tag: 'Pro',
    bgStart: '#09090B',
    bgEnd: '#09090B',
    accentColor: '#FFFFFF',
    styleKind: 'hero',
    slots: heroSlots,
  });

  // 15. Silver Gelatin (Monochrome blurred echo + borderless print + darkroom crop ticks)
  list.push({
    id: 'silver_gelatin',
    name: 'Silver Print',
    tag: 'B&W Tone',
    bgStart: '#111214',
    bgEnd: '#202226',
    accentColor: '#E5E7EB',
    bgPhotoMode: 'mono_blur',
    bgAssetIdx: shift(0),
    styleKind: 'crosshair',
    slots:
      n === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.74, hFrac: 0.6, assetIdx: 0, shadowAlpha: 0.45, frameStyle: 'ticks', frameColor: 'rgba(245,245,244,0.82)' }]
        : buildGridSlots(Math.min(n, 4), 0.09, 0.11, 0.91, 0.89, 0.036, 0, '#F5F5F4', 0.38).map((s) => ({
            ...s,
            frameStyle: 'ticks' as FrameStyle,
            frameColor: 'rgba(245,245,244,0.72)',
          })),
  });

  // 16. Ribbon Spine (Architectural band + borderless media + gold Art-Deco corners)
  list.push({
    id: 'ribbon_spine',
    name: 'Ribbon Spine',
    tag: 'Design',
    bgStart: '#F5F2EB',
    bgEnd: '#E8E1D5',
    lightCanvas: true,
    accentColor: '#1E3A34',
    decorBlocks: [
      { x: 0.18, y: 0, w: 0.22, h: 1, color: '#1E3A34', alpha: 1 },
      { x: 0.41, y: 0, w: 0.008, h: 1, color: '#C8A97E', alpha: 0.9 },
    ],
    slots:
      n === 1
        ? [{ cx: 0.53, cy: 0.5, wFrac: 0.74, hFrac: 0.6, assetIdx: 0, shadowAlpha: 0.32, frameStyle: 'deco_corners', frameColor: '#C8A97E' }]
        : buildGridSlots(Math.min(n, 4), 0.08, 0.1, 0.92, 0.9, 0.036, 0, '#FFFFFF', 0.28).map((s) => ({
            ...s,
            frameStyle: 'deco_corners' as FrameStyle,
            frameColor: '#C8A97E',
          })),
  });

  // 17. Nordic Bento (Ultra-clean borderless architectural bento grid)
  list.push({
    id: 'nordic_bento',
    name: 'Nordic Bento',
    tag: 'Minimal',
    bgStart: '#FAFAFA',
    bgEnd: '#F4F4F5',
    lightCanvas: true,
    accentColor: '#18181B',
    slots: buildGridSlots(n, 0.028, 0.032, 0.972, 0.968, 0.011, 0, '#FFFFFF', 0),
  });

  // 18. Midnight Prism (Deep indigo blur + borderless media + glowing cyan brackets)
  list.push({
    id: 'midnight_prism',
    name: 'Midnight Prism',
    tag: 'Neon',
    bgStart: '#070B18',
    bgEnd: '#141030',
    accentColor: '#67E8F9',
    bgPhotoMode: 'blur_dark',
    bgAssetIdx: shift(0),
    styleKind: 'neon',
    slots: buildGridSlots(Math.min(n, 6), 0.08, 0.1, 0.92, 0.9, 0.034, 0, '#38BDF8', 0.38).map((s) => ({
      ...s,
      frameStyle: 'brackets' as FrameStyle,
      frameColor: '#67E8F9',
    })),
  });

  // 19. Velvet Noir (Rich burgundy-black + borderless media + ivory Art-Deco corners + offset plate)
  list.push({
    id: 'velvet_noir',
    name: 'Velvet Noir',
    tag: 'Luxury',
    bgStart: '#170B10',
    bgEnd: '#32121F',
    accentColor: '#F3E3D3',
    styleKind: 'double_frame',
    slots:
      n === 1
        ? [
            {
              cx: 0.5,
              cy: 0.5,
              wFrac: 0.74,
              hFrac: 0.6,
              assetIdx: 0,
              offsetPlateColor: 'rgba(243,227,211,0.16)',
              offsetPlateDx: -0.034,
              offsetPlateDy: 0.02,
              shadowAlpha: 0.42,
              frameStyle: 'deco_corners',
              frameColor: '#F3E3D3',
            },
          ]
        : buildGridSlots(Math.min(n, 4), 0.09, 0.11, 0.91, 0.89, 0.036, 0, '#F6EFE8', 0.34).map((s) => ({
            ...s,
            frameStyle: 'deco_corners' as FrameStyle,
            frameColor: '#F3E3D3',
          })),
  });

  // 20. Warm Ambient Blur (Amber sepia blur + borderless collage + floating gold double hairline)
  list.push({
    id: 'warm_ambient',
    name: 'Amber Glow',
    tag: 'Warm',
    bgStart: '#231710',
    bgEnd: '#3C261A',
    accentColor: '#FDE6C4',
    bgPhotoMode: 'blur_warm',
    bgAssetIdx: shift(0),
    styleKind: 'frame',
    slots:
      n >= 3
        ? [
            { cx: 0.32, cy: 0.34, wFrac: 0.54, hFrac: 0.42, assetIdx: 0, shadowAlpha: 0.38, frameStyle: 'double_hair', frameColor: 'rgba(253,230,196,0.72)' },
            { cx: 0.76, cy: 0.25, wFrac: 0.32, hFrac: 0.24, assetIdx: 1, shadowAlpha: 0.36, frameStyle: 'brackets', frameColor: 'rgba(253,230,196,0.68)' },
            { cx: 0.76, cy: 0.5, wFrac: 0.32, hFrac: 0.21, assetIdx: 2, shadowAlpha: 0.36, frameStyle: 'brackets', frameColor: 'rgba(253,230,196,0.68)' },
            ...(n > 3
              ? buildGridSlots(Math.min(n - 3, 6), 0.05, 0.65, 0.95, 0.9, 0.02, 0, '#FBF5EC', 0.32).map((s, i) => ({
                  ...s,
                  assetIdx: i + 3,
                }))
              : []),
          ]
        : buildGridSlots(n, 0.09, 0.11, 0.91, 0.89, 0.036, 0, '#FBF5EC', 0.34).map((s) => ({
            ...s,
            frameStyle: 'double_hair' as FrameStyle,
            frameColor: 'rgba(253,230,196,0.7)',
          })),
  });

  // 21. Stamp Archive (Designer perforated postage-stamp archival cards over dark ambient blur!)
  const sc = Math.min(n, 4);
  const stampSlots: AutoSlot[] =
    sc === 1
      ? [{ cx: 0.5, cy: 0.49, wFrac: 0.7, hFrac: 0.56, rotDeg: -1.6, assetIdx: 0, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.45 }]
      : sc === 2
      ? [
          { cx: 0.41, cy: 0.31, wFrac: 0.58, hFrac: 0.35, rotDeg: -4.0, assetIdx: 0, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.42 },
          { cx: 0.59, cy: 0.67, wFrac: 0.58, hFrac: 0.35, rotDeg: 3.6, assetIdx: 1, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.42 },
        ]
      : sc === 3
      ? [
          { cx: 0.36, cy: 0.23, wFrac: 0.47, hFrac: 0.25, rotDeg: -4.8, assetIdx: 0, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.4 },
          { cx: 0.64, cy: 0.49, wFrac: 0.47, hFrac: 0.25, rotDeg: 4.4, assetIdx: 1, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.4 },
          { cx: 0.4, cy: 0.75, wFrac: 0.49, hFrac: 0.25, rotDeg: -2.6, assetIdx: 2, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.4 },
        ]
      : [
          { cx: 0.29, cy: 0.26, wFrac: 0.41, hFrac: 0.26, rotDeg: -4.0, assetIdx: 0, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.38 },
          { cx: 0.71, cy: 0.3, wFrac: 0.41, hFrac: 0.26, rotDeg: 3.6, assetIdx: 1, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.38 },
          { cx: 0.31, cy: 0.69, wFrac: 0.41, hFrac: 0.26, rotDeg: 2.8, assetIdx: 2, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.38 },
          { cx: 0.7, cy: 0.73, wFrac: 0.41, hFrac: 0.26, rotDeg: -3.2, assetIdx: 3, frameStyle: 'stamp', frameColor: '#FBF7F0', shadowAlpha: 0.38 },
        ];
  list.push({
    id: 'polaroid_studio',
    name: 'Stamp Archive',
    tag: 'Signature',
    bgStart: '#1D1815',
    bgEnd: '#352A24',
    accentColor: '#F5ECE1',
    bgPhotoMode: 'blur_dark',
    bgAssetIdx: shift(0),
    slots: stampSlots,
  });

  // 22. Archival Tape (Warm parchment + borderless photo + perforated stamp accents + masking tape)
  const tc = Math.min(n, 4);
  list.push({
    id: 'archival_tape',
    name: 'Archival Tape',
    tag: 'Editorial',
    bgStart: '#EDE4D4',
    bgEnd: '#D8CBB4',
    lightCanvas: true,
    accentColor: '#3D3126',
    slots:
      tc === 1
        ? [{ cx: 0.5, cy: 0.5, wFrac: 0.76, hFrac: 0.6, rotDeg: -1.4, assetIdx: 0, shadowAlpha: 0.28, tape: true, frameStyle: 'brackets', frameColor: '#3D3126' }]
        : tc === 2
        ? [
            { cx: 0.47, cy: 0.3, wFrac: 0.7, hFrac: 0.34, rotDeg: -2.4, assetIdx: 0, shadowAlpha: 0.28, tape: true, frameStyle: 'brackets', frameColor: '#3D3126' },
            { cx: 0.53, cy: 0.7, wFrac: 0.7, hFrac: 0.34, rotDeg: 2.2, assetIdx: 1, shadowAlpha: 0.28, tape: true, frameStyle: 'brackets', frameColor: '#3D3126' },
          ]
        : buildGridSlots(tc, 0.08, 0.1, 0.92, 0.9, 0.04, 0, '#FFFFFF', 0.26).map((s, i) => ({
            ...s,
            rotDeg: i % 2 === 0 ? -2.0 : 2.0,
            tape: true,
            frameStyle: 'brackets' as FrameStyle,
            frameColor: '#3D3126',
          })),
  });

  // 23. Editorial Collage (Dynamic borderless overlapping frames + sleek opposing L-accents)
  const colCount = Math.min(n, 6);
  list.push({
    id: 'art_collage_pro',
    name: 'Art Collage',
    tag: 'Creative',
    bgStart: pal(0)[0],
    bgEnd: pal(0)[1],
    accentColor: pal(0)[2],
    bgPhotoMode: 'blur_dark',
    bgAssetIdx: shift(0),
    slots: Array.from({ length: colCount }).map((_, i) => ({
      cx:
        colCount === 1
          ? 0.5
          : i % 2 === 0
          ? 0.36 + ((i * 7 + seed * 3) % 8) / 100
          : 0.64 - ((i * 5 + seed * 2) % 8) / 100,
      cy: colCount === 1 ? 0.5 : 0.19 + (i / Math.max(1, colCount - 1)) * 0.62,
      wFrac: colCount <= 2 ? 0.72 : colCount <= 4 ? 0.56 : 0.48,
      hFrac: colCount <= 2 ? 0.38 : 0.25,
      rotDeg: colCount === 1 ? 0 : ((i * 9 + seed * 5) % 11) - 5,
      assetIdx: i,
      shadowAlpha: 0.44,
      frameStyle: (i % 2 === 0 ? 'l_accent' : 'none') as FrameStyle,
      frameColor: 'rgba(255,255,255,0.88)',
    })),
  });

  // 24. Seamless Wall (Edge-to-edge precision borderless mosaic packing up to 24+ items!)
  list.push({
    id: 'seamless_wall',
    name: 'Contact Wall',
    tag: 'All Media',
    bgStart: '#08080A',
    bgEnd: '#08080A',
    accentColor: '#FFFFFF',
    slots: buildGridSlots(n, 0.018, 0.02, 0.982, 0.98, 0.008, 0, '#08080A', 0),
  });

  if (seed > 0) {
    const s = seed % list.length;
    return [...list.slice(s), ...list.slice(0, s)];
  }
  return list;
}

function drawCoverImage(
  ctx: CanvasRenderingContext2D,
  img: HTMLImageElement | HTMLVideoElement,
  dx: number,
  dy: number,
  dw: number,
  dh: number,
) {
  const sw = img instanceof HTMLVideoElement ? img.videoWidth : img.naturalWidth;
  const sh = img instanceof HTMLVideoElement ? img.videoHeight : img.naturalHeight;
  if (sw <= 0 || sh <= 0) return;
  const sAsp = sw / sh;
  const dAsp = dw / Math.max(1, dh);
  let sx = 0;
  let sy = 0;
  let sW = sw;
  let sH = sh;
  if (sAsp > dAsp) {
    sW = sh * dAsp;
    sx = (sw - sW) / 2;
  } else {
    sH = sw / dAsp;
    sy = (sh - sH) / 2;
  }
  ctx.drawImage(img, sx, sy, sW, sH, dx, dy, dw, dh);
}

function drawDesign(
  canvas: HTMLCanvasElement,
  spec: AutoDesignSpec,
  images: Array<HTMLImageElement | HTMLVideoElement>,
  outW: number,
  outH: number,
) {
  canvas.width = outW;
  canvas.height = outH;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  // 1. Rich Studio Base Gradient
  const grad = ctx.createLinearGradient(0, 0, outW, outH);
  grad.addColorStop(0, spec.bgStart);
  grad.addColorStop(1, spec.bgEnd);
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, outW, outH);

  // 2. Pro Ambient Photo Backdrop (Blur / Grayscale Echo / Frosted Glass)
  if (spec.bgPhotoMode && spec.bgPhotoMode !== 'none' && images.length > 0) {
    const bgImg = images[(spec.bgAssetIdx ?? 0) % images.length];
    const ready =
      bgImg instanceof HTMLVideoElement
        ? bgImg.readyState >= 2 && bgImg.videoWidth > 0
        : bgImg && bgImg.complete && bgImg.naturalWidth > 0;
    if (ready) {
      ctx.save();
      const pad = outW * 0.08;
      if (spec.bgPhotoMode === 'blur_dark') {
        ctx.filter = `blur(${Math.max(12, Math.round(outW * 0.036))}px) brightness(0.62) saturate(1.18)`;
        drawCoverImage(ctx, bgImg, -pad, -pad, outW + pad * 2, outH + pad * 2);
        ctx.filter = 'none';
        const veil = ctx.createLinearGradient(0, 0, 0, outH);
        veil.addColorStop(0, 'rgba(6,8,12,0.42)');
        veil.addColorStop(0.5, 'rgba(6,8,12,0.28)');
        veil.addColorStop(1, 'rgba(6,8,12,0.52)');
        ctx.fillStyle = veil;
        ctx.fillRect(0, 0, outW, outH);
      } else if (spec.bgPhotoMode === 'blur_light') {
        ctx.filter = `blur(${Math.max(14, Math.round(outW * 0.04))}px) brightness(1.12) saturate(0.75)`;
        drawCoverImage(ctx, bgImg, -pad, -pad, outW + pad * 2, outH + pad * 2);
        ctx.filter = 'none';
        ctx.fillStyle = 'rgba(248,250,252,0.58)';
        ctx.fillRect(0, 0, outW, outH);
      } else if (spec.bgPhotoMode === 'blur_warm') {
        ctx.filter = `blur(${Math.max(14, Math.round(outW * 0.038))}px) sepia(0.35) brightness(0.56)`;
        drawCoverImage(ctx, bgImg, -pad, -pad, outW + pad * 2, outH + pad * 2);
        ctx.filter = 'none';
        ctx.fillStyle = 'rgba(42,24,14,0.34)';
        ctx.fillRect(0, 0, outW, outH);
      } else if (spec.bgPhotoMode === 'mono_dark') {
        ctx.filter = 'grayscale(1) contrast(1.08) brightness(0.45)';
        drawCoverImage(ctx, bgImg, 0, 0, outW, outH);
        ctx.filter = 'none';
        ctx.fillStyle = 'rgba(0,0,0,0.28)';
        ctx.fillRect(0, 0, outW, outH);
      } else if (spec.bgPhotoMode === 'mono_blur') {
        ctx.filter = `grayscale(1) blur(${Math.max(10, Math.round(outW * 0.028))}px) brightness(0.42) contrast(1.1)`;
        drawCoverImage(ctx, bgImg, -pad, -pad, outW + pad * 2, outH + pad * 2);
        ctx.filter = 'none';
        ctx.fillStyle = 'rgba(12,13,16,0.32)';
        ctx.fillRect(0, 0, outW, outH);
      }
      ctx.restore();
    }
  }

  // 3. Architectural Color-Block Plates
  if (spec.decorBlocks) {
    for (const b of spec.decorBlocks) {
      ctx.save();
      ctx.globalAlpha = b.alpha ?? 1;
      ctx.fillStyle = b.color;
      ctx.fillRect(b.x * outW, b.y * outH, b.w * outW, b.h * outH);
      ctx.restore();
    }
  }

  // 4. Studio Framing Hairlines & Cinema Details
  if (spec.styleKind === 'frame' || spec.styleKind === 'double_frame') {
    const m = outW * 0.038;
    ctx.strokeStyle = spec.accentColor;
    ctx.globalAlpha = spec.lightCanvas ? 0.28 : 0.34;
    ctx.lineWidth = Math.max(1, outW * 0.0022);
    ctx.strokeRect(m, m * 1.15, outW - m * 2, outH - m * 2.3);
    if (spec.styleKind === 'double_frame') {
      const m2 = outW * 0.052;
      ctx.globalAlpha = spec.lightCanvas ? 0.16 : 0.2;
      ctx.strokeRect(m2, m2 * 1.15, outW - m2 * 2, outH - m2 * 2.3);
    }
    ctx.globalAlpha = 1;
  } else if (spec.styleKind === 'cinema') {
    const bar = outH * 0.075;
    ctx.fillStyle = '#040507';
    ctx.fillRect(0, 0, outW, bar);
    ctx.fillRect(0, outH - bar, outW, bar);
    ctx.fillStyle = 'rgba(255,255,255,0.22)';
    ctx.fillRect(outW * 0.05, bar - 1, outW * 0.9, 1);
    ctx.fillRect(outW * 0.05, outH - bar, outW * 0.9, 1);
  } else if (spec.styleKind === 'crosshair') {
    ctx.strokeStyle = 'rgba(255,255,255,0.35)';
    ctx.lineWidth = Math.max(1, outW * 0.002);
    const len = outW * 0.04;
    const ox = outW * 0.045;
    const oy = outH * 0.042;
    const corners: [number, number, number, number][] = [
      [ox, oy, 1, 1],
      [outW - ox, oy, -1, 1],
      [ox, outH - oy, 1, -1],
      [outW - ox, outH - oy, -1, -1],
    ];
    for (const [cx, cy, dx, dy] of corners) {
      ctx.beginPath();
      ctx.moveTo(cx, cy + dy * len);
      ctx.lineTo(cx, cy);
      ctx.lineTo(cx + dx * len, cy);
      ctx.stroke();
    }
  } else if (spec.styleKind === 'film') {
    ctx.fillStyle = '#252830';
    const hw = outW * 0.046;
    const hh = outH * 0.021;
    const step = outH * 0.052;
    for (let y = outH * 0.028; y + hh < outH * 0.972; y += step) {
      ctx.fillRect(outW * 0.032, y, hw, hh);
      ctx.fillRect(outW - outW * 0.032 - hw, y, hw, hh);
    }
    ctx.strokeStyle = 'rgba(255,255,255,0.12)';
    ctx.lineWidth = Math.max(1, outW * 0.002);
    ctx.strokeRect(outW * 0.115, outH * 0.03, outW * 0.77, outH * 0.94);
  }

  spec.slots.forEach((slot, slotIndex) => {
    if (!images.length) return;
    const img = images[slot.assetIdx % images.length];
    const ready =
      img instanceof HTMLVideoElement
        ? img.readyState >= 2 && img.videoWidth > 0
        : img && img.complete && img.naturalWidth > 0;
    if (!ready) return;

    const lw = slot.wFrac * outW;
    const lh = slot.hFrac * outH;
    const bp = (slot.borderPxFrac || 0) * outW;
    const botPad = (slot.bottomPadFrac || 0) * outH;

    ctx.save();
    ctx.translate(slot.cx * outW, slot.cy * outH);
    if (slot.rotDeg) ctx.rotate((slot.rotDeg * Math.PI) / 180);

    const cardX = -lw / 2 - bp;
    const cardY = -lh / 2 - bp;
    const cardW = lw + bp * 2;
    const cardH = lh + bp * 2 + botPad;

    // Optional architectural offset color/gold backing plate
    if (slot.offsetPlateColor) {
      ctx.fillStyle = slot.offsetPlateColor;
      ctx.fillRect(
        cardX + (slot.offsetPlateDx ?? 0.03) * outW,
        cardY + (slot.offsetPlateDy ?? 0.018) * outH,
        cardW,
        cardH,
      );
    }

    // Designer perforated postage-stamp backing (true transparent notches via even-odd fill!)
    if (slot.frameStyle === 'stamp') {
      const sp = Math.max(7, outW * 0.022);
      const step = Math.max(9, outW * 0.028);
      const r = Math.max(2.4, step * 0.27);
      const sx = -lw / 2 - sp;
      const sy = -lh / 2 - sp;
      const sw = lw + sp * 2;
      const sh = lh + sp * 2;

      const stampPath = new Path2D();
      stampPath.rect(sx, sy, sw, sh);
      const xCount = Math.max(2, Math.floor((sw - step * 0.6) / step));
      const xStep = sw / xCount;
      for (let i = 1; i < xCount; i++) {
        const cx = sx + i * xStep;
        stampPath.moveTo(cx + r, sy);
        stampPath.arc(cx, sy, r, 0, Math.PI * 2);
        stampPath.moveTo(cx + r, sy + sh);
        stampPath.arc(cx, sy + sh, r, 0, Math.PI * 2);
      }
      const yCount = Math.max(2, Math.floor((sh - step * 0.6) / step));
      const yStep = sh / yCount;
      for (let j = 1; j < yCount; j++) {
        const cy = sy + j * yStep;
        stampPath.moveTo(sx + r, cy);
        stampPath.arc(sx, cy, r, 0, Math.PI * 2);
        stampPath.moveTo(sx + sw + r, cy);
        stampPath.arc(sx + sw, cy, r, 0, Math.PI * 2);
      }

      ctx.save();
      if (slot.shadowAlpha) {
        ctx.shadowColor = `rgba(0,0,0,${Math.min(0.65, slot.shadowAlpha)})`;
        ctx.shadowBlur = Math.max(10, outW * 0.03);
        ctx.shadowOffsetX = 0;
        ctx.shadowOffsetY = Math.max(4, outW * 0.014);
      }
      ctx.fillStyle = slot.frameColor || '#FBF7F0';
      ctx.fill(stampPath, 'evenodd');
      ctx.restore();

      // Subtle archival inner hairline around the photo cutout
      ctx.save();
      ctx.strokeStyle = 'rgba(40,32,24,0.24)';
      ctx.lineWidth = Math.max(1, outW * 0.0022);
      ctx.strokeRect(-lw / 2 - sp * 0.34, -lh / 2 - sp * 0.34, lw + sp * 0.68, lh + sp * 0.68);
      ctx.restore();
    } else if (slot.shadowAlpha) {
      // Soft realistic studio drop shadow (zero rounded corners!)
      ctx.save();
      ctx.shadowColor = `rgba(0,0,0,${Math.min(0.65, slot.shadowAlpha)})`;
      ctx.shadowBlur = Math.max(10, outW * 0.032);
      ctx.shadowOffsetX = 0;
      ctx.shadowOffsetY = Math.max(4, outW * 0.015);
      ctx.fillStyle = slot.borderColor || '#000000';
      ctx.fillRect(cardX, cardY, cardW, cardH);
      ctx.restore();
    }

    // Sharp 0px border / matte / polaroid card (only when explicitly non-zero)
    if (bp > 0 || botPad > 0) {
      ctx.fillStyle = slot.borderColor || '#FFFFFF';
      ctx.fillRect(cardX, cardY, cardW, cardH);
      if (spec.styleKind === 'neon') {
        ctx.save();
        ctx.shadowColor = slot.borderColor || '#38BDF8';
        ctx.shadowBlur = Math.max(10, outW * 0.03);
        ctx.strokeStyle = slot.borderColor || '#38BDF8';
        ctx.lineWidth = Math.max(1.5, bp * 1.1);
        ctx.strokeRect(cardX, cardY, cardW, cardH);
        ctx.restore();
      }
    }

    // Optional fine outer architectural keyline
    if (slot.outerKeylineColor) {
      const gap = Math.max(4, outW * 0.012);
      ctx.strokeStyle = slot.outerKeylineColor;
      ctx.lineWidth = Math.max(1, outW * 0.002);
      ctx.strokeRect(cardX - gap, cardY - gap, cardW + gap * 2, cardH + gap * 2);
    }

    // True centerCrop strictly clipped inside a razor-sharp 0px box
    ctx.save();
    ctx.beginPath();
    ctx.rect(-lw / 2, -lh / 2, lw, lh);
    ctx.clip();
    drawCoverImage(ctx, img, -lw / 2, -lh / 2, lw, lh);
    ctx.restore();

    // Designer ornamental frame accents (floating cleanly outside the borderless photo/video!)
    const fStyle = slot.frameStyle || 'none';
    if (fStyle !== 'none' && fStyle !== 'stamp') {
      const fc = slot.frameColor || '#FFFFFF';
      const minSide = Math.min(lw, lh);
      const strokeW = Math.max(1.4, outW * 0.0038);
      ctx.save();
      ctx.strokeStyle = fc;
      ctx.lineCap = 'square';
      if (spec.styleKind === 'neon') {
        ctx.shadowColor = fc;
        ctx.shadowBlur = Math.max(8, outW * 0.024);
      }

      if (fStyle === 'brackets') {
        // Luxury floating corner L-brackets
        const g = Math.max(4, outW * 0.014);
        const len = Math.max(10, Math.min(minSide * 0.22, outW * 0.075));
        const x1 = -lw / 2 - g;
        const y1 = -lh / 2 - g;
        const x2 = lw / 2 + g;
        const y2 = lh / 2 + g;
        ctx.lineWidth = strokeW * 1.25;
        ctx.beginPath();
        // TL
        ctx.moveTo(x1, y1 + len); ctx.lineTo(x1, y1); ctx.lineTo(x1 + len, y1);
        // TR
        ctx.moveTo(x2 - len, y1); ctx.lineTo(x2, y1); ctx.lineTo(x2, y1 + len);
        // BL
        ctx.moveTo(x1, y2 - len); ctx.lineTo(x1, y2); ctx.lineTo(x1 + len, y2);
        // BR
        ctx.moveTo(x2 - len, y2); ctx.lineTo(x2, y2); ctx.lineTo(x2, y2 - len);
        ctx.stroke();
      } else if (fStyle === 'l_accent') {
        // Sleek bold opposing 2-corner lookbook L-stripes
        const g = Math.max(3, outW * 0.011);
        const len = Math.max(18, Math.min(minSide * 0.36, outW * 0.13));
        const x1 = -lw / 2 - g;
        const y1 = -lh / 2 - g;
        const x2 = lw / 2 + g;
        const y2 = lh / 2 + g;
        ctx.lineWidth = Math.max(2.6, outW * 0.0085);
        ctx.beginPath();
        // Top-Left strong L
        ctx.moveTo(x1, y1 + len); ctx.lineTo(x1, y1); ctx.lineTo(x1 + len, y1);
        // Bottom-Right strong L
        ctx.moveTo(x2 - len, y2); ctx.lineTo(x2, y2); ctx.lineTo(x2, y2 - len);
        ctx.stroke();
        // Tiny delicate opposing dots
        ctx.fillStyle = fc;
        const d = Math.max(2.5, outW * 0.007);
        ctx.fillRect(x2 - d * 0.5, y1 - d * 0.5, d, d);
        ctx.fillRect(x1 - d * 0.5, y2 - d * 0.5, d, d);
      } else if (fStyle === 'deco_corners') {
        // Stepped Art-Deco geometric double corner flourishes
        const g1 = Math.max(3, outW * 0.012);
        const g2 = g1 + Math.max(4, outW * 0.014);
        const l1 = Math.max(14, Math.min(minSide * 0.28, outW * 0.1));
        const l2 = l1 * 0.62;
        ctx.lineWidth = strokeW * 0.9;
        // Inner stepped frame lines
        for (const [sx, sy] of [[-1, -1], [1, -1], [-1, 1], [1, 1]] as [number, number][]) {
          const ix = (lw / 2 + g1) * sx;
          const iy = (lh / 2 + g1) * sy;
          ctx.beginPath();
          ctx.moveTo(ix, iy - sy * l1);
          ctx.lineTo(ix, iy);
          ctx.lineTo(ix - sx * l1, iy);
          ctx.stroke();

          const ox = (lw / 2 + g2) * sx;
          const oy = (lh / 2 + g2) * sy;
          ctx.globalAlpha = 0.7;
          ctx.beginPath();
          ctx.moveTo(ox, oy - sy * l2);
          ctx.lineTo(ox, oy);
          ctx.lineTo(ox - sx * l2, oy);
          ctx.stroke();
          ctx.globalAlpha = 1;

          // Diamond corner finial
          ctx.fillStyle = fc;
          const ds = Math.max(2, outW * 0.0055);
          ctx.fillRect(ox - ds / 2, oy - ds / 2, ds, ds);
        }
      } else if (fStyle === 'double_hair') {
        // Fine floating double-hairline box (zero thick slab!)
        const g1 = Math.max(4, outW * 0.013);
        const g2 = g1 + Math.max(3.5, outW * 0.011);
        ctx.lineWidth = Math.max(1, outW * 0.0028);
        ctx.strokeRect(-lw / 2 - g1, -lh / 2 - g1, lw + g1 * 2, lh + g1 * 2);
        ctx.globalAlpha = 0.55;
        ctx.lineWidth = Math.max(0.8, outW * 0.002);
        ctx.strokeRect(-lw / 2 - g2, -lh / 2 - g2, lw + g2 * 2, lh + g2 * 2);
        ctx.globalAlpha = 1;
      } else if (fStyle === 'ticks') {
        // Minimalist camera viewfinder / editorial crop marks
        const g = Math.max(4, outW * 0.012);
        const tick = Math.max(7, Math.min(minSide * 0.14, outW * 0.042));
        ctx.lineWidth = Math.max(1.2, outW * 0.003);
        const x1 = -lw / 2;
        const y1 = -lh / 2;
        const x2 = lw / 2;
        const y2 = lh / 2;
        ctx.beginPath();
        // Corner extended crop ticks
        ctx.moveTo(x1 - g - tick, y1); ctx.lineTo(x1 - g, y1);
        ctx.moveTo(x1, y1 - g - tick); ctx.lineTo(x1, y1 - g);
        ctx.moveTo(x2 + g, y1); ctx.lineTo(x2 + g + tick, y1);
        ctx.moveTo(x2, y1 - g - tick); ctx.lineTo(x2, y1 - g);
        ctx.moveTo(x1 - g - tick, y2); ctx.lineTo(x1 - g, y2);
        ctx.moveTo(x1, y2 + g); ctx.lineTo(x1, y2 + g + tick);
        ctx.moveTo(x2 + g, y2); ctx.lineTo(x2 + g + tick, y2);
        ctx.moveTo(x2, y2 + g); ctx.lineTo(x2, y2 + g + tick);
        // Subtle center edge ticks
        ctx.moveTo(0, y1 - g - tick * 0.55); ctx.lineTo(0, y1 - g);
        ctx.moveTo(0, y2 + g); ctx.lineTo(0, y2 + g + tick * 0.55);
        ctx.stroke();
      }
      ctx.restore();
    }

    // Subtle archival masking tape
    if (slot.tape) {
      const tw = lw * 0.34;
      const th = Math.max(6, outH * 0.021);
      ctx.save();
      ctx.translate(0, -lh / 2 - bp);
      ctx.rotate((((slot.rotDeg || 0) >= 0 ? -3.5 : 3.5) * Math.PI) / 180);
      ctx.fillStyle = 'rgba(241,233,216,0.78)';
      ctx.fillRect(-tw / 2, -th / 2, tw, th);
      ctx.restore();
    }

    ctx.restore();

    // Place hero bottom gradient scrim neatly right behind floating inset strip
    if (spec.styleKind === 'hero' && slotIndex === 0 && spec.slots.length > 1) {
      const scrim = ctx.createLinearGradient(0, outH * 0.56, 0, outH);
      scrim.addColorStop(0, 'rgba(0,0,0,0)');
      scrim.addColorStop(1, 'rgba(0,0,0,0.68)');
      ctx.fillStyle = scrim;
      ctx.fillRect(0, outH * 0.56, outW, outH * 0.44);
    }
  });
}

function DesignCard({
  spec,
  images,
  hasVideo,
  onSelect,
}: {
  spec: AutoDesignSpec;
  images: HTMLImageElement[];
  hasVideo: boolean;
  onSelect: () => void;
}) {
  const ref = useRef<HTMLCanvasElement | null>(null);
  useEffect(() => {
    if (ref.current && images.length) {
      drawDesign(ref.current, spec, images, 270, 480);
    }
  }, [spec, images]);

  return (
    <button
      type="button"
      onClick={onSelect}
      className="flex flex-col text-left active:scale-[0.98] transition-transform"
    >
      <div className="relative w-full aspect-[9/16] overflow-hidden bg-[#11131A] border border-white/10">
        <canvas ref={ref} className="h-full w-full object-cover" />
        <span className="absolute left-1.5 top-1.5 rounded-full bg-black/75 px-2 py-0.5 text-[9.5px] font-bold text-white">
          {spec.tag}
        </span>
        {hasVideo && (
          <span className="absolute right-1.5 top-1.5 rounded-full bg-orange-500/90 px-2 py-0.5 text-[9px] font-bold text-white">
            ▶ Video
          </span>
        )}
      </div>
      <div className="flex items-center justify-between pt-1.5 px-0.5">
        <span className="truncate text-[11.5px] font-bold text-white">{spec.name}</span>
        <span className="text-[10.5px] font-bold text-orange-400">Open ›</span>
      </div>
    </button>
  );
}

export function InstaStoryAutoStudio({
  assets,
  onClose,
  onApplyToEditor,
}: {
  assets: AutoPhotoAsset[];
  onClose: () => void;
  onApplyToEditor: (spec: AutoDesignSpec, chosen: AutoPhotoAsset[]) => void;
}) {
  const [selectedIds, setSelectedIds] = useState<string[]>(() =>
    assets.slice(0, Math.min(6, assets.length)).map((a) => a.id),
  );
  const [seed, setSeed] = useState(0);
  const [previewSpec, setPreviewSpec] = useState<AutoDesignSpec | null>(null);
  const [saving, setSaving] = useState(false);
  const [savedToast, setSavedToast] = useState(false);
  const [loadedMap, setLoadedMap] = useState<Record<string, HTMLImageElement>>({});
  const previewCanvasRef = useRef<HTMLCanvasElement | null>(null);

  const previewVideoRefs = useRef<Record<string, HTMLVideoElement | null>>({});

  useEffect(() => {
    let active = true;
    assets.forEach((a) => {
      if (loadedMap[a.id]) return;
      if (a.kind === 'video') {
        const vid = document.createElement('video');
        vid.muted = true;
        vid.playsInline = true;
        vid.crossOrigin = 'anonymous';
        vid.preload = 'auto';
        const capture = () => {
          if (!active || !vid.videoWidth || !vid.videoHeight) return;
          try {
            const c = document.createElement('canvas');
            const scale = Math.min(1, 540 / Math.max(vid.videoWidth, vid.videoHeight));
            c.width = Math.max(2, Math.round(vid.videoWidth * scale));
            c.height = Math.max(2, Math.round(vid.videoHeight * scale));
            const ctx = c.getContext('2d');
            if (!ctx) return;
            ctx.drawImage(vid, 0, 0, c.width, c.height);
            const img = new Image();
            img.onload = () => {
              if (!active) return;
              setLoadedMap((prev) => (prev[a.id] ? prev : { ...prev, [a.id]: img }));
            };
            img.src = c.toDataURL('image/jpeg', 0.85);
          } catch {
            // ignore frame capture errors
          }
        };
        vid.onloadeddata = () => {
          if (vid.duration && vid.duration > 0.25) {
            try {
              vid.currentTime = Math.min(0.25, vid.duration * 0.1);
            } catch {
              capture();
            }
          } else {
            capture();
          }
        };
        vid.onseeked = capture;
        vid.src = a.src;
      } else {
        const img = new Image();
        img.crossOrigin = 'anonymous';
        img.onload = () => {
          if (!active) return;
          setLoadedMap((prev) => (prev[a.id] ? prev : { ...prev, [a.id]: img }));
        };
        img.src = a.src;
      }
    });
    return () => {
      active = false;
    };
  }, [assets]);

  const chosenAssets = useMemo(
    () => selectedIds.map((id) => assets.find((a) => a.id === id)).filter(Boolean) as AutoPhotoAsset[],
    [selectedIds, assets],
  );
  const chosenImages = useMemo(
    () => chosenAssets.map((a) => loadedMap[a.id]).filter(Boolean),
    [chosenAssets, loadedMap],
  );
  const chosenHasVideo = useMemo(
    () => chosenAssets.some((a) => a.kind === 'video'),
    [chosenAssets],
  );
  const designs = useMemo(() => generateDesigns(chosenAssets.length, seed), [chosenAssets.length, seed]);

  useEffect(() => {
    if (previewSpec && previewCanvasRef.current && chosenImages.length) {
      drawDesign(previewCanvasRef.current, previewSpec, chosenImages, 540, 960);
    }
  }, [previewSpec, chosenImages]);

  const toggleAsset = (id: string) => {
    setSelectedIds((prev) => {
      if (prev.includes(id)) {
        return prev.length > 1 ? prev.filter((x) => x !== id) : prev;
      }
      return [...prev, id];
    });
  };

  const downloadHd = async () => {
    if (!previewSpec || !chosenAssets.length || saving) return;
    setSaving(true);
    setSavedToast(false);
    try {
      if (chosenHasVideo) {
        // Export real animated 9:16 video with MediaRecorder!
        const outW = 540;
        const outH = 960;
        const c = document.createElement('canvas');
        c.width = outW;
        c.height = outH;
        const stream = c.captureStream(30);
        const mime =
          MediaRecorder.isTypeSupported('video/mp4;codecs=avc1.42E01E,mp4a.40.2')
            ? 'video/mp4;codecs=avc1.42E01E,mp4a.40.2'
            : MediaRecorder.isTypeSupported('video/webm;codecs=vp9')
            ? 'video/webm;codecs=vp9'
            : 'video/webm';
        const recorder = new MediaRecorder(stream, { mimeType: mime });
        const chunks: BlobPart[] = [];
        recorder.ondataavailable = (ev) => {
          if (ev.data.size > 0) chunks.push(ev.data);
        };
        const sources: Array<HTMLImageElement | HTMLVideoElement> = chosenAssets.map((a) => {
          if (a.kind === 'video') {
            return previewVideoRefs.current[a.id] || loadedMap[a.id];
          }
          return loadedMap[a.id];
        });
        sources.forEach((el) => {
          if (el instanceof HTMLVideoElement) {
            try {
              el.currentTime = 0;
              void el.play();
            } catch {
              // ignore
            }
          }
        });
        const maxDurSec = Math.min(
          15,
          Math.max(
            4,
            ...chosenAssets
              .filter((a) => a.kind === 'video')
              .map((a) => Math.ceil(a.duration || 6)),
          ),
        );
        const done = new Promise<void>((resolve) => {
          recorder.onstop = () => resolve();
        });
        recorder.start(150);
        const start = performance.now();
        let rafId = 0;
        const tick = () => {
          drawDesign(c, previewSpec, sources, outW, outH);
          if (performance.now() - start < maxDurSec * 1000) {
            rafId = requestAnimationFrame(tick);
          } else {
            recorder.stop();
          }
        };
        rafId = requestAnimationFrame(tick);
        await done;
        cancelAnimationFrame(rafId);
        const ext = mime.includes('mp4') ? 'mp4' : 'webm';
        const blob = new Blob(chunks, { type: mime });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `OmniX_Story_${previewSpec.id}_${Date.now()}.${ext}`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 4000);
      } else {
        if (!chosenImages.length) return;
        const c = document.createElement('canvas');
        drawDesign(c, previewSpec, chosenImages, 1080, 1920);
        const a = document.createElement('a');
        a.href = c.toDataURL('image/jpeg', 0.95);
        a.download = `OmniX_Story_${previewSpec.id}_${Date.now()}.jpg`;
        a.click();
      }
      setSavedToast(true);
      setTimeout(() => setSavedToast(false), 2200);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-[120] flex flex-col bg-[#08090D] text-white">
      {/* Header */}
      <div className="flex shrink-0 items-center justify-between px-3 py-3 border-b border-white/10">
        <button
          type="button"
          onClick={onClose}
          className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 text-white"
        >
          <X className="h-4 w-4" />
        </button>
        <div className="flex-1 px-3">
          <div className="flex items-center gap-1.5 text-[15px] font-bold">
            <Sparkles className="h-4 w-4 text-orange-400" />
            <span>Auto Story Designs</span>
          </div>
          <div className="text-[11px] text-slate-400">
            {selectedIds.length} of {assets.length} selected · Photos &amp; Videos
          </div>
        </div>
        <button
          type="button"
          onClick={() => setSeed((s) => s + 1)}
          className="inline-flex items-center gap-1 rounded-full bg-gradient-to-r from-orange-500 to-pink-500 px-3.5 py-2 text-[11.5px] font-bold text-slate-950 active:scale-95"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          <span>Remix</span>
        </button>
      </div>

      {/* 16 Aesthetic Design Cards Grid */}
      <div className="min-h-0 flex-1 overflow-y-auto px-3 py-3">
        <div className="grid grid-cols-2 gap-3 pb-4">
          {designs.map((spec) => (
            <DesignCard
              key={`${spec.id}-${seed}`}
              spec={spec}
              images={chosenImages}
              hasVideo={chosenHasVideo}
              onSelect={() => setPreviewSpec(spec)}
            />
          ))}
        </div>
      </div>

      {/* Bottom Multi-Media Selector Strip (Photos & Videos) */}
      <div className="shrink-0 border-t border-white/10 bg-[#11131A] px-3 pb-4 pt-2.5">
        <div className="mb-2 flex items-center justify-between">
          <span className="text-[10.5px] font-bold uppercase tracking-wider text-slate-300">
            Select Media ({assets.length})
          </span>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setSelectedIds(assets.map((a) => a.id))}
              className="rounded-full bg-white/12 px-2.5 py-1 text-[10px] font-bold text-white"
            >
              All
            </button>
            <button
              type="button"
              onClick={() => setSelectedIds(assets.slice(0, Math.min(4, assets.length)).map((a) => a.id))}
              className="rounded-full bg-white/12 px-2.5 py-1 text-[10px] font-bold text-white"
            >
              Top 4
            </button>
            <button
              type="button"
              onClick={() => setSelectedIds(assets[0] ? [assets[0].id] : [])}
              className="rounded-full bg-white/12 px-2.5 py-1 text-[10px] font-bold text-white"
            >
              1st
            </button>
          </div>
        </div>
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          {assets.map((a) => {
            const idx = selectedIds.indexOf(a.id);
            const on = idx >= 0;
            return (
              <button
                key={a.id}
                type="button"
                onClick={() => toggleAsset(a.id)}
                className={`relative h-[58px] w-[58px] shrink-0 overflow-hidden bg-slate-800 ${
                  on ? 'ring-2 ring-orange-500' : 'opacity-50'
                }`}
              >
                {a.kind === 'video' ? (
                  <>
                    <video
                      src={a.src}
                      muted
                      playsInline
                      preload="metadata"
                      className="h-full w-full object-cover pointer-events-none"
                    />
                    <span className="absolute bottom-0.5 left-0.5 rounded bg-black/80 px-1 text-[8px] font-bold text-orange-300">
                      ▶ {fmtDurShort(a.duration)}
                    </span>
                  </>
                ) : (
                  <img src={a.src} alt="" className="h-full w-full object-cover" />
                )}
                {on && (
                  <span className="absolute right-1 top-1 flex h-4 w-4 items-center justify-center rounded-full bg-orange-500 text-[9px] font-black text-white">
                    {idx + 1}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </div>

      {/* Full-Screen Preview Sheet */}
      {previewSpec && (
        <div className="fixed inset-0 z-[130] flex flex-col bg-[#050609]/95 p-4">
          <div className="flex items-center justify-between pb-3">
            <button
              type="button"
              onClick={() => setPreviewSpec(null)}
              className="inline-flex items-center gap-1 rounded-full bg-white/15 px-3 py-1.5 text-[12.5px] font-bold text-white"
            >
              <ChevronLeft className="h-4 w-4" />
              Back
            </button>
            <div className="text-[14px] font-bold text-white">
              {previewSpec.name} · {previewSpec.tag}
            </div>
            <div className="w-16" />
          </div>
          <div className="flex min-h-0 flex-1 items-center justify-center py-2">
            <div
              className="relative h-full max-h-full aspect-[9/16] overflow-hidden border border-white/10"
              style={{ background: `linear-gradient(145deg, ${previewSpec.bgStart}, ${previewSpec.bgEnd})` }}
            >
              <canvas
                ref={previewCanvasRef}
                className="h-full w-full object-cover"
              />
              {chosenHasVideo &&
                previewSpec.slots.map((slot, i) => {
                  const media = chosenAssets[slot.assetIdx % chosenAssets.length];
                  if (!media || media.kind !== 'video') return null;
                  return (
                    <div
                      key={`${media.id}-${i}`}
                      className="pointer-events-none absolute overflow-hidden rounded-none"
                      style={{
                        left: `${slot.cx * 100}%`,
                        top: `${slot.cy * 100}%`,
                        width: `${slot.wFrac * 100}%`,
                        height: `${slot.hFrac * 100}%`,
                        transform: `translate(-50%, -50%) rotate(${slot.rotDeg ?? 0}deg)`,
                      }}
                    >
                      <video
                        ref={(el) => {
                          if (el && !previewVideoRefs.current[media.id]) {
                            previewVideoRefs.current[media.id] = el;
                          }
                        }}
                        src={media.src}
                        autoPlay
                        loop
                        muted
                        playsInline
                        className="h-full w-full object-cover"
                      />
                    </div>
                  );
                })}
            </div>
          </div>
          <div className="grid grid-cols-2 gap-2.5 pt-3">
            <button
              type="button"
              onClick={() => {
                onApplyToEditor(previewSpec, chosenAssets);
                setPreviewSpec(null);
                onClose();
              }}
              className="inline-flex items-center justify-center gap-1.5 rounded-full border border-white/25 bg-white/10 py-3.5 text-[13px] font-bold text-white"
            >
              <Pencil className="h-4 w-4" />
              Edit in Studio
            </button>
            <button
              type="button"
              onClick={downloadHd}
              className="inline-flex items-center justify-center gap-1.5 rounded-full bg-gradient-to-r from-orange-500 to-pink-500 py-3.5 text-[13px] font-bold text-white"
            >
              <Download className="h-4 w-4" />
              {savedToast
                ? chosenHasVideo
                  ? 'Video Saved!'
                  : 'Saved HD!'
                : saving
                ? chosenHasVideo
                  ? 'Recording…'
                  : 'Saving…'
                : chosenHasVideo
                ? 'Download Video'
                : 'Download HD'}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
