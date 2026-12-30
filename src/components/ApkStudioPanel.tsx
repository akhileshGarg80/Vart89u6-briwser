import { useMemo, useState } from 'react';
import { Check, Copy, Download, Moon, Sun } from 'lucide-react';
import type { BrowserConfig, QuickSite, SearchEngineId } from '../types/browser';
import { ACCENT_SWATCHES, SEARCH_ENGINES } from '../lib/browserUtils';
import { generateAndroidProjectFiles, getBundledWallpaperCount } from '../lib/androidProjectGenerator';

interface ApkStudioPanelProps {
  config: BrowserConfig;
  sites: QuickSite[];
  isDark: boolean;
  onToggleTheme: () => void;
  onUpdateConfig: (patch: Partial<BrowserConfig>) => void;
  onCopyText: (text: string, label: string) => void;
  onDownloadZip: () => void;
  isExporting: boolean;
}

export function ApkStudioPanel({
  config,
  sites,
  isDark,
  onToggleTheme,
  onUpdateConfig,
  onCopyText,
  onDownloadZip,
  isExporting,
}: ApkStudioPanelProps) {
  const files = useMemo(() => generateAndroidProjectFiles(config, sites), [config, sites]);
  const [selectedPath, setSelectedPath] = useState(files[1]?.path ?? files[0].path);
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const selectedFile = files.find((f) => f.path === selectedPath) ?? files[0];

  const handleCopy = (path: string, content: string) => {
    onCopyText(content, selectedFile.label);
    setCopiedPath(path);
    setTimeout(() => setCopiedPath((prev) => (prev === path ? null : prev)), 1800);
  };

  return (
    <div className="tb-animate-in space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-zinc-200 pb-6 dark:border-white/[0.08]">
        <div>
          <p className="text-xs font-medium tracking-wide text-zinc-500 dark:text-zinc-400">
            Native Android Compiler · {files.length + getBundledWallpaperCount()} files bundled
          </p>
          <h2 className="mt-1.5 font-display text-[clamp(1.75rem,3vw,2.35rem)] font-bold leading-[1.08] tracking-[-0.03em] text-zinc-950 dark:text-white [text-wrap:balance]">
            APK Studio &amp; Kotlin Source
          </h2>
          <p className="mt-2 max-w-xl text-[14px] leading-relaxed text-zinc-600 dark:text-zinc-400">
            अपना नाम, पैकेज ID और रंग सेट करें — नीचे का असली Android Kotlin और GitHub Actions कोड तुरंत अपडेट हो जाता है।
          </p>
        </div>

        <button
          type="button"
          onClick={onToggleTheme}
          className="inline-flex h-10 shrink-0 items-center gap-2 rounded-full border border-zinc-300 bg-white px-4 text-xs font-medium text-zinc-700 transition-all duration-150 hover:border-zinc-400 hover:text-zinc-950 active:scale-[0.97] dark:border-white/[0.12] dark:bg-white/[0.04] dark:text-zinc-200 dark:hover:border-white/[0.24]"
        >
          {isDark ? <Sun className="h-3.5 w-3.5 text-amber-400" /> : <Moon className="h-3.5 w-3.5 text-zinc-600" />}
          <span>{isDark ? 'Light mode' : 'Dark mode'}</span>
        </button>
      </div>

      {/* Brand & Engine Configuration */}
      <div className="rounded-3xl border border-zinc-200 bg-white p-6 shadow-sm dark:border-white/[0.08] dark:bg-[#0C0D12]">
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
          <div>
            <label htmlFor="cfg-name" className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Android App Name
            </label>
            <input
              id="cfg-name"
              type="text"
              value={config.appName}
              onChange={(e) => onUpdateConfig({ appName: e.target.value })}
              placeholder="OmniX"
              className="h-11 w-full rounded-xl border border-zinc-200 bg-zinc-50 px-3.5 text-sm font-medium text-zinc-950 outline-none transition-colors focus:border-zinc-900 dark:border-white/[0.1] dark:bg-[#050507] dark:text-white dark:focus:border-[#FF4D2A]/70"
            />
          </div>

          <div>
            <label htmlFor="cfg-pkg" className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Package ID (applicationId)
            </label>
            <input
              id="cfg-pkg"
              type="text"
              value={config.packageId}
              onChange={(e) => onUpdateConfig({ packageId: e.target.value })}
              placeholder="com.omnix.browser"
              className="h-11 w-full rounded-xl border border-zinc-200 bg-zinc-50 px-3.5 font-mono text-xs text-zinc-950 outline-none transition-colors focus:border-zinc-900 dark:border-white/[0.1] dark:bg-[#050507] dark:text-white dark:focus:border-[#FF4D2A]/70"
            />
          </div>

          <div>
            <label htmlFor="cfg-search" className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Default Search Engine
            </label>
            <select
              id="cfg-search"
              value={config.searchEngine}
              onChange={(e) => onUpdateConfig({ searchEngine: e.target.value as SearchEngineId })}
              className="h-11 w-full rounded-xl border border-zinc-200 bg-zinc-50 px-3.5 text-sm text-zinc-950 outline-none transition-colors focus:border-zinc-900 dark:border-white/[0.1] dark:bg-[#050507] dark:text-white dark:focus:border-[#FF4D2A]/70"
            >
              {Object.entries(SEARCH_ENGINES).map(([id, engine]) => (
                <option key={id} value={id}>
                  {engine.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <span className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Brand Accent Color
            </span>
            <div className="flex h-11 items-center gap-3">
              {ACCENT_SWATCHES.map((sw) => {
                const active = config.accentColor === sw.value;
                return (
                  <button
                    key={sw.value}
                    type="button"
                    title={sw.name}
                    onClick={() => onUpdateConfig({ accentColor: sw.value })}
                    className={`h-8 w-8 rounded-full transition-all duration-150 ${
                      active
                        ? 'scale-110 ring-2 ring-zinc-900 ring-offset-2 dark:ring-white dark:ring-offset-[#0C0D12]'
                        : 'opacity-80 hover:scale-105 hover:opacity-100'
                    }`}
                    style={{ backgroundColor: sw.value }}
                  />
                );
              })}
            </div>
          </div>
        </div>

        <div className="mt-6 grid grid-cols-1 gap-3 border-t border-zinc-200/80 pt-5 sm:grid-cols-2 dark:border-white/[0.07]">
          {[
            {
              key: 'adBlockEnabled' as const,
              checked: config.adBlockEnabled,
              label: 'Ad & tracker shield (70+ networks + CSS)',
            },
            {
              key: 'popupBlockEnabled' as const,
              checked: config.popupBlockEnabled,
              label: 'Block auto pop-up tabs',
            },
            {
              key: 'backgroundPlayEnabled' as const,
              checked: config.backgroundPlayEnabled,
              label: 'Background audio playback',
            },
            {
              key: 'desktopModeDefault' as const,
              checked: config.desktopModeDefault,
              label: 'Default to Desktop User-Agent',
            },
          ].map((opt) => (
            <label
              key={opt.key}
              className="flex min-h-[42px] cursor-pointer items-center gap-3 rounded-xl px-2.5 text-xs font-medium text-zinc-700 transition-colors hover:bg-zinc-100/80 dark:text-zinc-300 dark:hover:bg-white/[0.04]"
            >
              <input
                type="checkbox"
                checked={opt.checked}
                onChange={(e) => onUpdateConfig({ [opt.key]: e.target.checked })}
                style={{ accentColor: config.accentColor }}
                className="h-4 w-4 rounded"
              />
              <span>{opt.label}</span>
            </label>
          ))}
        </div>
      </div>

      {/* Live Generated Source Inspector */}
      <div className="overflow-hidden rounded-3xl border border-zinc-200 bg-white shadow-sm dark:border-white/[0.08] dark:bg-[#050608]">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-4 py-3 dark:border-white/[0.08]">
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1 sm:pb-0 no-scrollbar">
            {files.slice(0, 6).map((file) => {
              const active = file.path === selectedFile.path;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`rounded-lg px-3 py-1.5 font-mono text-[11.5px] whitespace-nowrap shrink-0 transition-all duration-150 ${
                    active
                      ? 'bg-zinc-950 text-white dark:bg-white dark:text-zinc-950'
                      : 'text-zinc-600 hover:bg-zinc-100 dark:text-zinc-400 dark:hover:bg-white/[0.06] dark:hover:text-white'
                  }`}
                >
                  {file.label}
                </button>
              );
            })}
            <select
              aria-label="Inspect more Android files"
              value={selectedFile.path}
              onChange={(e) => setSelectedPath(e.target.value)}
              className="h-8 rounded-lg border border-zinc-200 bg-zinc-50 px-2.5 text-xs text-zinc-700 outline-none dark:border-white/[0.1] dark:bg-[#0D1017] dark:text-zinc-200"
            >
              {files.map((file) => (
                <option key={file.path} value={file.path}>
                  {file.label} ({file.language})
                </option>
              ))}
            </select>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => handleCopy(selectedFile.path, selectedFile.content)}
              className="inline-flex h-8 items-center gap-1.5 rounded-full border border-zinc-200 px-3.5 text-xs font-medium text-zinc-700 transition-colors hover:bg-zinc-100 dark:border-white/[0.12] dark:text-zinc-200 dark:hover:bg-white/[0.06]"
            >
              {copiedPath === selectedFile.path ? (
                <>
                  <Check className="h-3.5 w-3.5 text-emerald-500" />
                  <span>Copied</span>
                </>
              ) : (
                <>
                  <Copy className="h-3.5 w-3.5" />
                  <span>Copy</span>
                </>
              )}
            </button>
            <button
              type="button"
              onClick={onDownloadZip}
              disabled={isExporting}
              style={{ backgroundColor: config.accentColor }}
              className="inline-flex h-8 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold text-white transition-all hover:brightness-110 active:scale-[0.97] disabled:opacity-60 whitespace-nowrap"
            >
              <Download className="h-3.5 w-3.5" />
              <span>Export ZIP</span>
            </button>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 border-b border-zinc-200 bg-zinc-50 px-5 py-2.5 text-xs text-zinc-600 dark:border-white/[0.06] dark:bg-[#090B10] dark:text-zinc-400">
          <span className="font-mono text-[11px] font-medium text-zinc-900 dark:text-zinc-200">
            {selectedFile.path}
          </span>
          <span aria-hidden="true">·</span>
          <span>{selectedFile.summary}</span>
        </div>

        <pre className="max-h-[400px] overflow-auto bg-[#050608] p-5 font-mono text-[12px] leading-[1.65] text-zinc-200">
          <code>{selectedFile.content}</code>
        </pre>
      </div>
    </div>
  );
}
