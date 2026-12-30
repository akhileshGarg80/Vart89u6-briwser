import { useState } from 'react';
import { Download } from 'lucide-react';
import type { StudioView } from '../types/browser';

const NEXORA_LOGO_SRC = '/src/assets/images/nexora_app_logo_1798519316617.jpg';

interface HeaderProps {
  appName: string;
  activeView: StudioView;
  onChangeView: (view: StudioView) => void;
  onDownloadZip: () => void;
  accentColor: string;
  isExporting: boolean;
}

const NAV_ITEMS: { id: StudioView; label: string }[] = [
  { id: 'browser', label: 'Browser' },
  { id: 'sites', label: 'Quick Sites' },
  { id: 'studio', label: 'APK Studio' },
  { id: 'guide', label: 'Build Guide' },
];

export function Header({
  appName,
  activeView,
  onChangeView,
  onDownloadZip,
  accentColor,
  isExporting,
}: HeaderProps) {
  const [logoFailed, setLogoFailed] = useState(false);
  const displayName = appName.trim() || 'OmniX';

  return (
    <header className="sticky top-0 z-40 h-16 border-b border-zinc-200/80 bg-[#F5F5F7]/80 backdrop-blur-2xl dark:border-white/[0.06] dark:bg-[#050507]/80">
      <div className="mx-auto flex h-full max-w-[1440px] items-center justify-between gap-8 px-4 sm:px-6 lg:px-8">
        {/* Zone 1: Brand mark & single-line wordmark */}
        <button
          type="button"
          onClick={() => onChangeView('browser')}
          className="inline-flex items-center gap-2.5 whitespace-nowrap shrink-0 rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 transition-opacity hover:opacity-85"
        >
          <span className="flex h-8 w-8 items-center justify-center overflow-hidden rounded-[10px] ring-1 ring-black/10 dark:ring-white/15 bg-[#07080B] shrink-0">
            {!logoFailed ? (
              <img
                src={NEXORA_LOGO_SRC}
                alt={`${displayName} logo`}
                referrerPolicy="no-referrer"
                onError={() => setLogoFailed(true)}
                className="h-full w-full scale-[1.08] object-cover"
              />
            ) : (
              <span
                className="font-display text-sm font-extrabold text-white"
                style={{ color: accentColor }}
              >
                {displayName[0]?.toUpperCase() || 'I'}
              </span>
            )}
          </span>
          <span className="font-display text-[20px] font-extrabold tracking-[-0.045em] text-zinc-950 dark:text-white whitespace-nowrap">
            {displayName}
          </span>
        </button>

        {/* Zone 2: 4 clean single-line navigation links */}
        <nav
          aria-label="Primary navigation"
          className="hidden md:flex items-center gap-8 text-[13.5px] font-medium"
        >
          {NAV_ITEMS.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onChangeView(item.id)}
                className={`relative py-5 whitespace-nowrap shrink-0 transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-orange-500 rounded-sm ${
                  active
                    ? 'text-zinc-950 dark:text-white'
                    : 'text-zinc-500 hover:text-zinc-950 dark:text-zinc-400 dark:hover:text-white'
                }`}
              >
                {item.label}
                <span
                  aria-hidden="true"
                  className={`absolute bottom-0 left-0 right-0 h-[2px] origin-center rounded-full transition-transform duration-200 ${
                    active ? 'scale-x-100 opacity-100' : 'scale-x-0 opacity-0'
                  }`}
                  style={{ backgroundColor: accentColor }}
                />
              </button>
            );
          })}
        </nav>

        {/* Zone 3: 1 primary action */}
        <div className="flex items-center shrink-0">
          <button
            type="button"
            onClick={onDownloadZip}
            disabled={isExporting}
            style={{ backgroundColor: accentColor }}
            className="inline-flex h-10 items-center gap-2 rounded-full px-5 text-xs font-semibold tracking-tight text-white shadow-[0_8px_24px_-10px_rgba(255,77,42,0.7)] transition-all duration-150 hover:brightness-110 active:scale-[0.97] disabled:opacity-60 whitespace-nowrap shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-orange-500"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{isExporting ? 'Preparing...' : 'Download APK'}</span>
          </button>
        </div>
      </div>
    </header>
  );
}
