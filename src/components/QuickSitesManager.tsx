import React, { useMemo, useState } from 'react';
import { ExternalLink, Plus, RotateCcw, Search, Trash2 } from 'lucide-react';
import type { AccountGroup, QuickSite, SiteCategory } from '../types/browser';
import { ACCENT_SWATCHES, getDisplayHost } from '../lib/browserUtils';
import { SiteIcon } from './SiteIcon';

const CATEGORIES: SiteCategory[] = ['All', 'Search', 'Video', 'Social', 'News', 'Tools'];

interface QuickSitesManagerProps {
  sites: QuickSite[];
  groups: AccountGroup[];
  accentColor: string;
  onAddSite: (
    name: string,
    url: string,
    category: Exclude<SiteCategory, 'All'>,
    accent: string,
    groupId?: string
  ) => void;
  onRemoveSite: (id: string) => void;
  onOpenSite: (url: string) => void;
  onResetDefaults: () => void;
}

export function QuickSitesManager({
  sites,
  groups,
  accentColor,
  onAddSite,
  onRemoveSite,
  onOpenSite,
  onResetDefaults,
}: QuickSitesManagerProps) {
  const [name, setName] = useState('');
  const [url, setUrl] = useState('');
  const [category, setCategory] = useState<Exclude<SiteCategory, 'All'>>('Tools');
  const [groupId, setGroupId] = useState<string>(() => groups[0]?.id || 'grp-other');
  const [siteAccent, setSiteAccent] = useState(accentColor);
  const [filterCategory, setFilterCategory] = useState<SiteCategory>('All');
  const [searchQuery, setSearchQuery] = useState('');

  const filtered = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return sites.filter((s) => {
      const catOk = filterCategory === 'All' || s.category === filterCategory;
      const qOk =
        !q ||
        s.name.toLowerCase().includes(q) ||
        s.url.toLowerCase().includes(q);
      return catOk && qOk;
    });
  }, [sites, filterCategory, searchQuery]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !url.trim()) return;
    onAddSite(name.trim(), url.trim(), category, siteAccent, groupId);
    setName('');
    setUrl('');
  };

  return (
    <div className="tb-animate-in space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-zinc-200 pb-6 dark:border-white/[0.08]">
        <div>
          <p className="text-xs font-medium tracking-wide text-zinc-500 dark:text-zinc-400">
            Speed Dial Library · {sites.length} bundled shortcuts
          </p>
          <h2 className="mt-1.5 font-display text-[clamp(1.75rem,3vw,2.35rem)] font-bold leading-[1.08] tracking-[-0.03em] text-zinc-950 dark:text-white [text-wrap:balance]">
            Quick Sites &amp; Speed Dial
          </h2>
          <p className="mt-2 max-w-xl text-[14px] leading-relaxed text-zinc-600 dark:text-zinc-400">
            यहाँ जितनी चाहें वेबसाइटों के URL जोड़ें। ये सभी शॉर्टकट लाइव प्रीव्यू और डाउनलोड होने वाले Android APK के{' '}
            <code className="font-mono text-xs text-zinc-900 dark:text-zinc-200">BrowserStore.kt</code> में अपने आप जुड़ जाते हैं।
          </p>
        </div>
        <button
          type="button"
          onClick={onResetDefaults}
          className="inline-flex h-10 shrink-0 items-center gap-2 rounded-full border border-zinc-300 bg-white px-4 text-xs font-medium text-zinc-700 transition-all duration-150 hover:border-zinc-400 hover:text-zinc-950 active:scale-[0.97] dark:border-white/[0.12] dark:bg-white/[0.04] dark:text-zinc-300 dark:hover:border-white/[0.24] dark:hover:text-white"
        >
          <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Reset defaults</span>
        </button>
      </div>

      {/* Add Site Surface */}
      <form
        onSubmit={handleSubmit}
        className="rounded-3xl border border-zinc-200 bg-white p-6 shadow-sm dark:border-white/[0.08] dark:bg-[#0C0D12]"
      >
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="qs-name" className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Website Name
            </label>
            <input
              id="qs-name"
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. Cricbuzz"
              className="h-11 w-full rounded-xl border border-zinc-200 bg-zinc-50 px-3.5 text-sm text-zinc-950 outline-none transition-colors focus:border-zinc-900 dark:border-white/[0.1] dark:bg-[#050507] dark:text-white dark:focus:border-[#FF4D2A]/70"
            />
          </div>
          <div>
            <label htmlFor="qs-url" className="mb-2 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Website URL
            </label>
            <input
              id="qs-url"
              type="text"
              required
              value={url}
              onChange={(e) => setUrl(e.target.value)}
              placeholder="https://www.cricbuzz.com"
              className="h-11 w-full rounded-xl border border-zinc-200 bg-zinc-50 px-3.5 font-mono text-xs text-zinc-950 outline-none transition-colors focus:border-zinc-900 dark:border-white/[0.1] dark:bg-[#050507] dark:text-white dark:focus:border-[#FF4D2A]/70"
            />
          </div>
        </div>

        <div className="mt-5 flex flex-wrap items-center justify-between gap-4 border-t border-zinc-200/80 pt-5 dark:border-white/[0.07]">
          <div className="flex flex-wrap items-center gap-3">
            <select
              aria-label="Account Space"
              value={groups.some((g) => g.id === groupId) ? groupId : groups[0]?.id || ''}
              onChange={(e) => setGroupId(e.target.value)}
              className="h-10 rounded-xl border border-zinc-200 bg-zinc-50 px-3 text-xs font-medium text-zinc-800 outline-none dark:border-white/[0.1] dark:bg-[#050507] dark:text-zinc-200"
            >
              {groups.map((grp) => (
                <option key={grp.id} value={grp.id}>
                  {grp.name}
                </option>
              ))}
            </select>

            <select
              aria-label="Category"
              value={category}
              onChange={(e) => setCategory(e.target.value as Exclude<SiteCategory, 'All'>)}
              className="h-10 rounded-xl border border-zinc-200 bg-zinc-50 px-3 text-xs font-medium text-zinc-800 outline-none dark:border-white/[0.1] dark:bg-[#050507] dark:text-zinc-200"
            >
              {CATEGORIES.filter((c) => c !== 'All').map((cat) => (
                <option key={cat} value={cat}>
                  {cat}
                </option>
              ))}
            </select>

            <div className="flex items-center gap-2 pl-1" role="group" aria-label="Tile color">
              {ACCENT_SWATCHES.map((sw) => (
                <button
                  key={sw.value}
                  type="button"
                  title={sw.name}
                  onClick={() => setSiteAccent(sw.value)}
                  className={`h-6 w-6 rounded-full transition-transform duration-150 ${
                    siteAccent === sw.value
                      ? 'scale-110 ring-2 ring-zinc-900 ring-offset-2 dark:ring-white dark:ring-offset-[#0C0D12]'
                      : 'opacity-80 hover:scale-110 hover:opacity-100'
                  }`}
                  style={{ backgroundColor: sw.value }}
                />
              ))}
            </div>
          </div>

          <button
            type="submit"
            style={{ backgroundColor: accentColor }}
            className="inline-flex h-10 items-center gap-1.5 rounded-full px-5 text-xs font-semibold text-white shadow-sm transition-all duration-150 hover:brightness-110 active:scale-[0.97] whitespace-nowrap shrink-0"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>Add Website</span>
          </button>
        </div>
      </form>

      {/* Filter & Search Bar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-1 rounded-xl border border-zinc-200 bg-zinc-100/80 p-1 dark:border-white/[0.06] dark:bg-white/[0.04]">
          {CATEGORIES.map((cat) => {
            const active = filterCategory === cat;
            return (
              <button
                key={cat}
                type="button"
                onClick={() => setFilterCategory(cat)}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-all duration-150 whitespace-nowrap shrink-0 ${
                  active
                    ? 'bg-white text-zinc-950 shadow-sm dark:bg-white/[0.12] dark:text-white'
                    : 'text-zinc-600 hover:text-zinc-950 dark:text-zinc-400 dark:hover:text-white'
                }`}
              >
                {cat}
              </button>
            );
          })}
        </div>

        <div className="flex h-10 items-center gap-2 rounded-xl border border-zinc-200 bg-white px-3.5 sm:w-60 dark:border-white/[0.08] dark:bg-[#0C0D12]">
          <Search className="h-3.5 w-3.5 shrink-0 text-zinc-400" aria-hidden="true" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Filter sites..."
            className="w-full min-w-0 bg-transparent text-xs text-zinc-950 outline-none placeholder:text-zinc-400 dark:text-white dark:placeholder:text-zinc-500"
          />
        </div>
      </div>

      {/* Hairline-divided Site Rows */}
      <div className="divide-y divide-zinc-200 border-y border-zinc-200 dark:divide-white/[0.07] dark:border-white/[0.07]">
        {filtered.length === 0 ? (
          <div className="py-14 text-center text-sm text-zinc-500 dark:text-zinc-400">
            No websites match your filter. Add a new URL above to include it in your APK.
          </div>
        ) : (
          filtered.map((site) => (
            <div
              key={site.id}
              className="group flex min-h-[68px] items-center justify-between gap-4 px-2 py-3 transition-colors duration-150 hover:bg-zinc-100/70 dark:hover:bg-white/[0.03]"
            >
              <button
                type="button"
                onClick={() => onOpenSite(site.url)}
                className="flex min-w-0 flex-1 items-center gap-4 text-left"
              >
                <SiteIcon
                  name={site.name}
                  url={site.url}
                  fallbackColor={site.accent}
                  className="h-11 w-11 shrink-0 rounded-2xl shadow-sm transition-transform duration-150 group-hover:scale-[1.04] [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-base"
                />
                <div className="min-w-0">
                  <div className="truncate font-display text-[15px] font-semibold tracking-tight text-zinc-950 dark:text-white">
                    {site.name}
                  </div>
                  <div className="mt-0.5 flex items-center gap-2 text-xs text-zinc-500 dark:text-zinc-400">
                    <span className="truncate font-mono">{getDisplayHost(site.url)}</span>
                    <span aria-hidden="true">·</span>
                    <span className="whitespace-nowrap">
                      {groups.find((g) => g.id === site.groupId)?.name || 'Other'}
                    </span>
                    <span aria-hidden="true">·</span>
                    <span className="whitespace-nowrap">{site.category}</span>
                  </div>
                </div>
              </button>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => onOpenSite(site.url)}
                  aria-label={`Open ${site.name}`}
                  className="flex h-10 w-10 items-center justify-center rounded-xl text-zinc-500 transition-colors hover:bg-zinc-200/80 hover:text-zinc-950 dark:text-zinc-400 dark:hover:bg-white/[0.08] dark:hover:text-white"
                >
                  <ExternalLink className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => onRemoveSite(site.id)}
                  aria-label={`Delete ${site.name}`}
                  className="flex h-10 w-10 items-center justify-center rounded-xl text-zinc-400 transition-colors hover:bg-red-500/10 hover:text-red-500"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
