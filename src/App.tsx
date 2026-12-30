import { useEffect, useRef, useState } from 'react';
import { ArrowUpRight, BookOpen, Code2, Globe, LayoutGrid, Moon, ShieldCheck, Sun } from 'lucide-react';
import type {
  AccountGroup,
  BookmarkItem,
  BrowserConfig,
  BrowserTab,
  HistoryItem,
  HomeTemplateId,
  QuickSite,
  SiteCategory,
  StudioView,
} from './types/browser';
import {
  ACCENT_SWATCHES,
  DEFAULT_ACCOUNT_GROUPS,
  DEFAULT_CONFIG,
  DEFAULT_QUICK_SITES,
  deriveTitleFromUrl,
  GROUP_COLOR_SWATCHES,
  makeId,
  normalizeUrlInput,
  resolveInputToUrl,
} from './lib/browserUtils';
import { downloadAndroidProjectZip } from './lib/androidProjectGenerator';
import { Header } from './components/Header';
import { MobileBrowserFrame } from './components/MobileBrowserFrame';
import { QuickSitesManager } from './components/QuickSitesManager';
import { ApkStudioPanel } from './components/ApkStudioPanel';
import { GithubGuidePanel } from './components/GithubGuidePanel';

const HERO_SHOWCASE_IMG = '/src/assets/images/infinity_hero_banner_1798486437295.jpg';
const SPEED_LAYERS_IMG = '/src/assets/images/infinity_hero_banner_1798486437295.jpg';

const STORAGE_KEYS = {
  config: 'omnix.config.v1',
  groups: 'turbobrowser.groups.v3',
  sites: 'turbobrowser.sites.v3',
  bookmarks: 'turbobrowser.bookmarks.v1',
  history: 'turbobrowser.history.v1',
  theme: 'turbobrowser.theme.v1',
  homeTemplate: 'turbobrowser.homeTemplate.v1',
  wallpaperId: 'turbobrowser.wallpaper.v1',
  accountSeq: 'turbobrowser.accountSeq.v1',
  appLock: 'turbobrowser.appLock.v1',
  extAppLock: 'turbobrowser.extAppLock.v1',
  tabs: 'veltrix.tabs.v1',
  activeTabId: 'veltrix.activeTabId.v1',
  spaceFilter: 'veltrix.spaceFilter.v1',
};

interface StoredExternalAppLock {
  enabled: boolean;
  lockedIds: string[];
}

interface StoredAppLock {
  enabled: boolean;
  salt: string;
  hash: string;
}

async function computePatternHash(salt: string, pattern: number[]): Promise<string> {
  const payload = `${salt}:${pattern.join('-')}`;
  const data = new TextEncoder().encode(payload);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function makeSaltHex(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function readStorage<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function createEmptyTab(isIncognito = false, desktopDefault = false): BrowserTab {
  return {
    id: makeId('tab'),
    title: isIncognito ? 'Private Tab' : 'New Tab',
    url: '',
    historyStack: [],
    historyIndex: -1,
    isIncognito,
    isDesktopMode: desktopDefault,
    isLoading: false,
    progress: 0,
  };
}

export default function App() {
  const [config, setConfig] = useState<BrowserConfig>(() => ({
    ...DEFAULT_CONFIG,
    ...readStorage<Partial<BrowserConfig>>(STORAGE_KEYS.config, {}),
  }));
  const [accountGroups, setAccountGroups] = useState<AccountGroup[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.groups);
      if (raw === null) return DEFAULT_ACCOUNT_GROUPS;
      return JSON.parse(raw) as AccountGroup[];
    } catch {
      return DEFAULT_ACCOUNT_GROUPS;
    }
  });
  const [quickSites, setQuickSites] = useState<QuickSite[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.sites);
      if (raw === null) return DEFAULT_QUICK_SITES;
      return JSON.parse(raw) as QuickSite[];
    } catch {
      return DEFAULT_QUICK_SITES;
    }
  });
  const [bookmarks, setBookmarks] = useState<BookmarkItem[]>(() =>
    readStorage<BookmarkItem[]>(STORAGE_KEYS.bookmarks, [])
  );
  const [history, setHistory] = useState<HistoryItem[]>(() =>
    readStorage<HistoryItem[]>(STORAGE_KEYS.history, [])
  );
  const [isDark, setIsDark] = useState<boolean>(() =>
    readStorage<boolean>(STORAGE_KEYS.theme, true)
  );
  const [homeTemplate, setHomeTemplate] = useState<HomeTemplateId>(() =>
    readStorage<HomeTemplateId>(STORAGE_KEYS.homeTemplate, 'simple')
  );
  const [wallpaperId, setWallpaperId] = useState<string>(() =>
    readStorage<string>(STORAGE_KEYS.wallpaperId, 'none')
  );

  const [selectedSpaceFilter, setSelectedSpaceFilter] = useState<string>(() => {
    const saved = readStorage<string>(STORAGE_KEYS.spaceFilter, 'all');
    return saved && typeof saved === 'string' ? saved : 'all';
  });
  const [tabs, setTabs] = useState<BrowserTab[]>(() => {
    const saved = readStorage<BrowserTab[]>(STORAGE_KEYS.tabs, []);
    if (Array.isArray(saved) && saved.length > 0) {
      return saved.map((t) => ({
        ...t,
        isLoading: false,
        progress: t.url ? 100 : 0,
      }));
    }
    return [createEmptyTab(false, DEFAULT_CONFIG.desktopModeDefault)];
  });
  const [activeTabId, setActiveTabId] = useState<string>(() => {
    const savedId = readStorage<string>(STORAGE_KEYS.activeTabId, '');
    if (savedId && tabs.some((t) => t.id === savedId)) return savedId;
    return tabs[0].id;
  });
  const [activeView, setActiveView] = useState<StudioView>('browser');
  const [isExporting, setIsExporting] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const [heroImgFailed, setHeroImgFailed] = useState(false);
  const [engineImgFailed, setEngineImgFailed] = useState(false);
  const [appLock, setAppLock] = useState<StoredAppLock>(() =>
    readStorage<StoredAppLock>(STORAGE_KEYS.appLock, { enabled: false, salt: '', hash: '' })
  );
  const [extAppLock, setExtAppLock] = useState<StoredExternalAppLock>(() =>
    readStorage<StoredExternalAppLock>(STORAGE_KEYS.extAppLock, { enabled: false, lockedIds: [] })
  );
  const accountSeqRef = useRef<number>(readStorage<number>(STORAGE_KEYS.accountSeq, 2));

  const loadTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const activeTab = tabs.find((t) => t.id === activeTabId) ?? tabs[0];

  useEffect(() => {
    document.documentElement.classList.toggle('dark', isDark);
    localStorage.setItem(STORAGE_KEYS.theme, JSON.stringify(isDark));
  }, [isDark]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.homeTemplate, JSON.stringify(homeTemplate));
  }, [homeTemplate]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.wallpaperId, JSON.stringify(wallpaperId));
  }, [wallpaperId]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.config, JSON.stringify(config));
  }, [config]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.groups, JSON.stringify(accountGroups));
  }, [accountGroups]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.sites, JSON.stringify(quickSites));
  }, [quickSites]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.bookmarks, JSON.stringify(bookmarks));
  }, [bookmarks]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.history, JSON.stringify(history));
  }, [history]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.appLock, JSON.stringify(appLock));
  }, [appLock]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.extAppLock, JSON.stringify(extAppLock));
  }, [extAppLock]);

  useEffect(() => {
    const persistable = tabs.filter((t) => !t.isIncognito);
    const toStore = persistable.length > 0 ? persistable : [createEmptyTab(false, config.desktopModeDefault)];
    localStorage.setItem(STORAGE_KEYS.tabs, JSON.stringify(toStore));
  }, [tabs, config.desktopModeDefault]);

  useEffect(() => {
    if (activeTabId) {
      localStorage.setItem(STORAGE_KEYS.activeTabId, JSON.stringify(activeTabId));
    }
  }, [activeTabId]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.spaceFilter, JSON.stringify(selectedSpaceFilter));
  }, [selectedSpaceFilter]);

  useEffect(() => {
    if (selectedSpaceFilter !== 'all' && !accountGroups.some((g) => g.id === selectedSpaceFilter)) {
      setSelectedSpaceFilter('all');
    }
  }, [accountGroups, selectedSpaceFilter]);

  const handleToggleExtAppLock = () => {
    if (!extAppLock.enabled && !(appLock.enabled && appLock.hash)) {
      showToast('Set a 3×3 pattern lock first');
      return false;
    }
    const next = !extAppLock.enabled;
    setExtAppLock((prev) => ({ ...prev, enabled: next }));
    showToast(next ? 'External App Lock ON (APK permissions required on phone)' : 'External App Lock paused');
    return true;
  };

  const handleToggleLockedAppId = (appId: string) => {
    setExtAppLock((prev) => {
      const exists = prev.lockedIds.includes(appId);
      const nextIds = exists
        ? prev.lockedIds.filter((id) => id !== appId)
        : [...prev.lockedIds, appId];
      return { ...prev, lockedIds: nextIds };
    });
  };

  const handleSaveAppLockPattern = async (pattern: number[]) => {
    const salt = makeSaltHex();
    const hash = await computePatternHash(salt, pattern);
    setAppLock({ enabled: true, salt, hash });
    showToast('Pattern lock enabled');
  };

  const handleVerifyAppLockPattern = async (pattern: number[]) => {
    if (!appLock.salt || !appLock.hash) return false;
    const computed = await computePatternHash(appLock.salt, pattern);
    return computed === appLock.hash;
  };

  const handleClearAppLockPattern = () => {
    setAppLock({ enabled: false, salt: '', hash: '' });
    showToast('Pattern lock turned OFF');
  };

  useEffect(() => {
    return () => {
      if (loadTimerRef.current) window.clearTimeout(loadTimerRef.current);
      if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    };
  }, []);

  const showToast = (message: string) => {
    setToast(message);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 2600);
  };

  const triggerLoadingAnimation = (tabId: string) => {
    if (loadTimerRef.current) window.clearTimeout(loadTimerRef.current);
    setTabs((prev) =>
      prev.map((t) => (t.id === tabId ? { ...t, isLoading: true, progress: 38 } : t))
    );
    loadTimerRef.current = window.setTimeout(() => {
      setTabs((prev) =>
        prev.map((t) => (t.id === tabId ? { ...t, progress: 82 } : t))
      );
      loadTimerRef.current = window.setTimeout(() => {
        setTabs((prev) =>
          prev.map((t) => (t.id === tabId ? { ...t, isLoading: false, progress: 100 } : t))
        );
      }, 140);
    }, 120);
  };

  const recordHistory = (title: string, url: string, isIncognito: boolean) => {
    if (isIncognito || !url) return;
    setHistory((prev) => {
      const cleaned = prev.filter((item) => item.url !== url);
      return [{ id: makeId('hist'), title, url, visitedAt: Date.now() }, ...cleaned].slice(0, 120);
    });
  };

  const handleNavigate = (rawInput: string) => {
    const resolved = resolveInputToUrl(rawInput, config.searchEngine);
    if (!resolved) return;
    const title = deriveTitleFromUrl(resolved);
    const focusedGroup =
      selectedSpaceFilter !== 'all'
        ? accountGroups.find((g) => g.id === selectedSpaceFilter)
        : undefined;

    if (
      focusedGroup &&
      !activeTab.url &&
      (activeTab.profileId || 'default') !== (focusedGroup.profileId || 'default')
    ) {
      handleCreateTab(
        resolved,
        false,
        undefined,
        focusedGroup.profileId || 'default',
        focusedGroup.isOther ? '' : focusedGroup.name
      );
      setActiveView('browser');
      return;
    }

    setTabs((prev) =>
      prev.map((tab) => {
        if (tab.id !== activeTab.id) return tab;
        const baseStack = tab.historyStack.slice(0, tab.historyIndex + 1);
        const nextStack = [...baseStack, resolved];
        return {
          ...tab,
          url: resolved,
          title,
          historyStack: nextStack,
          historyIndex: nextStack.length - 1,
          openedFromTabTitle: undefined,
        };
      })
    );
    recordHistory(title, resolved, activeTab.isIncognito);
    triggerLoadingAnimation(activeTab.id);
    setActiveView('browser');
  };

  const handleBack = () => {
    if (activeTab.historyIndex > 0) {
      const nextIndex = activeTab.historyIndex - 1;
      const targetUrl = activeTab.historyStack[nextIndex];
      setTabs((prev) =>
        prev.map((t) =>
          t.id === activeTab.id
            ? {
                ...t,
                url: targetUrl,
                title: deriveTitleFromUrl(targetUrl),
                historyIndex: nextIndex,
                openedFromTabTitle: undefined,
              }
            : t
        )
      );
      triggerLoadingAnimation(activeTab.id);
    } else if (activeTab.url) {
      handleGoHome();
    }
  };

  const handleForward = () => {
    if (activeTab.historyIndex < activeTab.historyStack.length - 1) {
      const nextIndex = activeTab.historyIndex + 1;
      const targetUrl = activeTab.historyStack[nextIndex];
      setTabs((prev) =>
        prev.map((t) =>
          t.id === activeTab.id
            ? {
                ...t,
                url: targetUrl,
                title: deriveTitleFromUrl(targetUrl),
                historyIndex: nextIndex,
                openedFromTabTitle: undefined,
              }
            : t
        )
      );
      triggerLoadingAnimation(activeTab.id);
    }
  };

  const handleReload = () => {
    if (!activeTab.url) return;
    triggerLoadingAnimation(activeTab.id);
  };

  const handleGoHome = () => {
    setTabs((prev) =>
      prev.map((t) =>
        t.id === activeTab.id
          ? {
              ...t,
              url: '',
              title: t.isIncognito ? 'Private Tab' : 'New Tab',
              historyIndex: -1,
              openedFromTabTitle: undefined,
            }
          : t
      )
    );
  };

  const nextAccountLabel = () => {
    const num = accountSeqRef.current;
    accountSeqRef.current = num + 1;
    localStorage.setItem(STORAGE_KEYS.accountSeq, JSON.stringify(accountSeqRef.current));
    return `A${num}`;
  };

  const handleCreateTab = (
    initialUrl = '',
    isIncognito = false,
    openedFromTitle?: string,
    profileId = 'default',
    profileLabel = ''
  ) => {
    const resolved = initialUrl ? resolveInputToUrl(initialUrl, config.searchEngine) : '';
    const title = resolved
      ? deriveTitleFromUrl(resolved)
      : isIncognito
        ? 'Private Tab'
        : profileId !== 'default' && profileLabel
          ? `${profileLabel} Tab`
          : 'New Tab';
    const newTab: BrowserTab = {
      id: makeId('tab'),
      title,
      url: resolved,
      historyStack: resolved ? [resolved] : [],
      historyIndex: resolved ? 0 : -1,
      isIncognito,
      isDesktopMode: config.desktopModeDefault,
      isLoading: false,
      progress: 0,
      openedFromTabTitle: openedFromTitle,
      profileId,
      profileLabel,
    };
    setTabs((prev) => [...prev, newTab]);
    setActiveTabId(newTab.id);
    if (resolved) {
      recordHistory(title, resolved, isIncognito);
      triggerLoadingAnimation(newTab.id);
      if (openedFromTitle) {
        showToast(`Opened "${title}" inside a new ${config.appName} tab`);
      }
    } else if (profileId !== 'default' && profileLabel) {
      showToast(`Separate account tab (${profileLabel}) ready`);
    }
  };

  const handleOpenQuickSite = (site: QuickSite) => {
    const grp = accountGroups.find((g) => g.id === site.groupId);
    const siteProfile = grp?.profileId || site.profileId || 'default';
    const siteLabel = grp && !grp.isOther ? grp.name : site.profileLabel || '';
    const activeProfile = activeTab.profileId || 'default';
    if (!activeTab.isIncognito && !activeTab.url && activeProfile === siteProfile) {
      handleNavigate(site.url);
    } else {
      handleCreateTab(site.url, false, undefined, siteProfile, siteLabel);
    }
  };

  const handleCloseTab = (id: string) => {
    setTabs((prev) => {
      if (prev.length === 1) {
        const fresh = createEmptyTab(false, config.desktopModeDefault);
        setActiveTabId(fresh.id);
        return [fresh];
      }
      const idx = prev.findIndex((t) => t.id === id);
      const remaining = prev.filter((t) => t.id !== id);
      if (id === activeTabId) {
        const nextTab = remaining[Math.max(0, idx - 1)] ?? remaining[0];
        setActiveTabId(nextTab.id);
      }
      return remaining;
    });
  };

  const handleCloseAllTabs = (spaceId?: string) => {
    const targetSpace = spaceId && spaceId !== 'all' ? accountGroups.find((g) => g.id === spaceId) : undefined;
    if (!targetSpace) {
      const fresh = createEmptyTab(false, config.desktopModeDefault);
      setTabs([fresh]);
      setActiveTabId(fresh.id);
      showToast('All tabs closed');
      return;
    }
    const targetProfile = targetSpace.profileId || 'default';
    setTabs((prev) => {
      const remaining = prev.filter((t) => {
        const tp = t.profileId || 'default';
        const matches = tp === targetProfile || (Boolean(targetSpace.isOther) && tp === 'default');
        return !matches;
      });
      if (remaining.length === 0) {
        const fresh = createEmptyTab(false, config.desktopModeDefault);
        setActiveTabId(fresh.id);
        return [fresh];
      }
      if (!remaining.some((t) => t.id === activeTabId)) {
        setActiveTabId(remaining[0].id);
      }
      return remaining;
    });
    showToast(`Closed ${targetSpace.name} tabs`);
  };

  const handleToggleBookmark = (title: string, url: string) => {
    setBookmarks((prev) => {
      const exists = prev.some((b) => b.url === url);
      if (exists) {
        showToast('Bookmark removed');
        return prev.filter((b) => b.url !== url);
      }
      showToast('Bookmark saved');
      return [{ id: makeId('bm'), title, url, addedAt: Date.now() }, ...prev];
    });
  };

  const handleRemoveBookmark = (id: string) => {
    setBookmarks((prev) => prev.filter((b) => b.id !== id));
    showToast('Bookmark removed');
  };

  const handleAddGroup = (name: string, color: string, emailHint = '') => {
    const cleanName = name.trim();
    if (!cleanName) return;
    const id = makeId('grp');
    const profileId = `acct_${Date.now()}`;
    const newGroup: AccountGroup = {
      id,
      name: cleanName,
      emailHint: emailHint.trim() || 'Isolated account',
      color: color || GROUP_COLOR_SWATCHES[0].value,
      profileId,
      createdAt: Date.now(),
    };
    setAccountGroups((prev) => {
      const otherIdx = prev.findIndex((g) => g.isOther || g.id === 'grp-other');
      if (otherIdx === -1) return [...prev, newGroup];
      return [...prev.slice(0, otherIdx), newGroup, ...prev.slice(otherIdx)];
    });
    showToast(`Added "${cleanName}" space`);
  };

  const handleUpdateGroup = (id: string, patch: Partial<Pick<AccountGroup, 'name' | 'color' | 'emailHint'>>) => {
    setAccountGroups((prev) =>
      prev.map((g) => (g.id === id ? { ...g, ...patch } : g))
    );
    if (patch.name) {
      setQuickSites((prev) =>
        prev.map((s) => (s.groupId === id ? { ...s, profileLabel: patch.name } : s))
      );
    }
    showToast('Space updated');
  };

  const handleDeleteGroup = (id: string) => {
    const target = accountGroups.find((g) => g.id === id);
    if (!target) return;
    setAccountGroups((prev) => prev.filter((g) => g.id !== id));
    setQuickSites((prev) => prev.filter((s) => s.groupId !== id));
    showToast(`Deleted "${target.name}"`);
  };

  const handleClearAllDefaults = () => {
    setAccountGroups([]);
    setQuickSites([]);
    showToast('All tabs and apps cleared — clean home ready');
  };

  const handleRestoreDefaults = () => {
    setAccountGroups(DEFAULT_ACCOUNT_GROUPS);
    setQuickSites(DEFAULT_QUICK_SITES);
    showToast('Default 4 account spaces restored');
  };

  const handleMoveSiteInGroup = (groupId: string, siteId: string, direction: 'left' | 'right') => {
    setQuickSites((prev) => {
      const indices: number[] = [];
      prev.forEach((s, idx) => {
        if ((s.groupId || 'grp-other') === groupId) indices.push(idx);
      });
      const posInGroup = indices.findIndex((i) => prev[i].id === siteId);
      if (posInGroup === -1) return prev;
      const targetPos = direction === 'left' ? posInGroup - 1 : posInGroup + 1;
      if (targetPos < 0 || targetPos >= indices.length) return prev;
      const next = [...prev];
      const idxA = indices[posInGroup];
      const idxB = indices[targetPos];
      const temp = next[idxA];
      next[idxA] = next[idxB];
      next[idxB] = temp;
      return next;
    });
  };

  const handleAddSite = (
    name: string,
    rawUrl: string,
    category: Exclude<SiteCategory, 'All'> = 'Tools',
    accent = config.accentColor,
    separateAccount = false,
    customAccountLabel = '',
    groupId?: string
  ) => {
    const normalized = normalizeUrlInput(rawUrl);
    if (!normalized) return;
    const otherGroup = accountGroups.find((g) => g.isOther || g.id === 'grp-other') ?? accountGroups[accountGroups.length - 1];
    const targetGroup = groupId
      ? accountGroups.find((g) => g.id === groupId) ?? otherGroup
      : otherGroup;
    const profileId = separateAccount
      ? `acct_${Date.now()}`
      : targetGroup?.profileId || 'default';
    const profileLabel = separateAccount
      ? customAccountLabel.trim() || nextAccountLabel()
      : targetGroup && !targetGroup.isOther
        ? targetGroup.name
        : '';
    setQuickSites((prev) => [
      ...prev,
      {
        id: makeId('site'),
        name,
        url: normalized,
        category,
        accent,
        createdAt: Date.now(),
        groupId: targetGroup?.id || 'grp-other',
        profileId,
        profileLabel,
      },
    ]);
    showToast(
      targetGroup
        ? `Added "${name}" to ${targetGroup.name}`
        : `Added "${name}" to Speed Dial`
    );
  };

  const handleUpdateSite = (
    id: string,
    patch: { name?: string; url?: string; groupId?: string }
  ) => {
    setQuickSites((prev) =>
      prev.map((s) => {
        if (s.id !== id) return s;
        const nextGroup = patch.groupId
          ? accountGroups.find((g) => g.id === patch.groupId)
          : accountGroups.find((g) => g.id === s.groupId);
        const normalizedUrl = patch.url ? normalizeUrlInput(patch.url) : s.url;
        return {
          ...s,
          name: patch.name !== undefined ? patch.name.trim() || s.name : s.name,
          url: normalizedUrl || s.url,
          groupId: nextGroup?.id ?? s.groupId,
          profileId: nextGroup ? nextGroup.profileId : s.profileId,
          profileLabel: nextGroup && !nextGroup.isOther ? nextGroup.name : '',
        };
      })
    );
    showToast('App updated');
  };

  const handleRemoveSite = (id: string) => {
    setQuickSites((prev) => prev.filter((s) => s.id !== id));
    showToast('Shortcut removed');
  };

  const handleUpdateConfig = (patch: Partial<BrowserConfig>) => {
    setConfig((prev) => ({ ...prev, ...patch }));
  };

  const handleCopyText = async (text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      showToast(`${label} copied to clipboard`);
    } catch {
      showToast('Could not copy automatically — select text manually');
    }
  };

  const handleDownloadZip = async () => {
    setIsExporting(true);
    try {
      const filename = await downloadAndroidProjectZip(config, quickSites, accountGroups);
      showToast(`Downloaded ${filename}`);
    } catch {
      showToast('ZIP export failed — please try again');
    } finally {
      setIsExporting(false);
    }
  };

  const desktopSidePanel =
    activeView === 'sites' ? (
      <QuickSitesManager
        sites={quickSites}
        groups={accountGroups}
        accentColor={config.accentColor}
        onAddSite={(name, url, category, accent, groupId) =>
          handleAddSite(name, url, category, accent, false, '', groupId)
        }
        onRemoveSite={handleRemoveSite}
        onOpenSite={(url) => handleNavigate(url)}
        onResetDefaults={() => {
          setAccountGroups(DEFAULT_ACCOUNT_GROUPS);
          setQuickSites(DEFAULT_QUICK_SITES);
          showToast('Default spaces and websites restored');
        }}
      />
    ) : activeView === 'studio' ? (
      <ApkStudioPanel
        config={config}
        sites={quickSites}
        isDark={isDark}
        onToggleTheme={() => setIsDark((d) => !d)}
        onUpdateConfig={handleUpdateConfig}
        onCopyText={handleCopyText}
        onDownloadZip={handleDownloadZip}
        isExporting={isExporting}
      />
    ) : activeView === 'guide' ? (
      <GithubGuidePanel
        appName={config.appName}
        packageId={config.packageId}
        accentColor={config.accentColor}
        siteCount={quickSites.length}
        onDownloadZip={handleDownloadZip}
        isExporting={isExporting}
      />
    ) : (
      /* Default "Browser" view: Interactive Next-Gen Bento Studio Showcase */
      <div className="tb-animate-in space-y-6">
        {/* Flagship Hero with Live Accent Switcher */}
        <section className="relative overflow-hidden rounded-[30px] border border-zinc-200/80 bg-[#050507] shadow-[0_28px_80px_-24px_rgba(0,0,0,0.5)] dark:border-white/[0.09]">
          <div className="relative flex min-h-[320px] w-full flex-col justify-between p-6 sm:min-h-[350px] sm:p-9">
            {!heroImgFailed ? (
              <img
                src={HERO_SHOWCASE_IMG}
                alt={`${config.appName || 'OmniX'} titanium flagship smartphone`}
                referrerPolicy="no-referrer"
                onError={() => setHeroImgFailed(true)}
                className="absolute inset-0 h-full w-full object-cover object-center opacity-85"
              />
            ) : (
              <div className="absolute inset-0 bg-gradient-to-br from-[#050507] via-[#101218] to-[#FF4D2A]/25" />
            )}
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-t from-[#050507] via-[#050507]/65 to-[#050507]/25"
            />
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-r from-[#050507]/90 via-[#050507]/40 to-transparent"
            />

            {/* Top Bar inside Hero: Package info + Theme Toggle */}
            <div className="relative z-10 flex items-center justify-between gap-4">
              <span className="text-xs font-medium tracking-wide text-zinc-300">
                {config.packageId} · Native Android WebView
              </span>
              <button
                type="button"
                onClick={() => setIsDark((d) => !d)}
                aria-label="Toggle studio theme"
                className="inline-flex h-9 items-center gap-1.5 rounded-full border border-white/15 bg-black/45 px-3.5 text-xs font-medium text-white backdrop-blur-md transition-colors hover:bg-white/15"
              >
                {isDark ? <Sun className="h-3.5 w-3.5 text-amber-300" /> : <Moon className="h-3.5 w-3.5" />}
                <span>{isDark ? 'Light' : 'Dark'}</span>
              </button>
            </div>

            <div className="relative z-10 mt-10">
              <h1 className="max-w-xl font-display text-[clamp(2.25rem,4.2vw,3.45rem)] font-extrabold leading-[1.01] tracking-[-0.045em] text-white [text-wrap:balance]">
                {config.appName.trim() || 'OmniX'} — तेज़, स्मार्ट, अलग
              </h1>
              <p className="mt-3 max-w-lg text-[14px] leading-relaxed text-zinc-300">
                लाइव फ़ोन में टैब, थीम और लॉक तुरंत चलाकर देखें। नीचे से रंग बदलते ही पूरा ऐप और Android APK अपडेट हो जाता है।
              </p>

              <div className="mt-6 flex flex-wrap items-center justify-between gap-4">
                <div className="flex flex-wrap items-center gap-2.5">
                  <button
                    type="button"
                    onClick={handleDownloadZip}
                    disabled={isExporting}
                    style={{ backgroundColor: config.accentColor }}
                    className="inline-flex h-11 items-center gap-2 rounded-full px-6 text-xs font-semibold tracking-tight text-white shadow-[0_14px_34px_-12px_rgba(255,77,42,0.85)] transition-all duration-150 hover:brightness-110 active:scale-[0.97] disabled:opacity-60 whitespace-nowrap"
                  >
                    <span>{isExporting ? 'Preparing...' : 'Download APK ZIP'}</span>
                    <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveView('studio')}
                    className="inline-flex h-11 items-center gap-2 rounded-full border border-white/20 bg-white/[0.08] px-5 text-xs font-semibold text-white backdrop-blur-md transition-all duration-150 hover:bg-white/[0.15] active:scale-[0.97] whitespace-nowrap"
                  >
                    <Code2 className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Kotlin Code</span>
                  </button>
                </div>

                {/* Live Brand Color Switcher */}
                <div className="flex items-center gap-2 rounded-full border border-white/15 bg-black/50 px-3 py-2 backdrop-blur-md" role="group" aria-label="Theme accent">
                  {ACCENT_SWATCHES.slice(0, 5).map((sw) => {
                    const active = config.accentColor === sw.value;
                    return (
                      <button
                        key={sw.value}
                        type="button"
                        title={sw.name}
                        onClick={() => {
                          handleUpdateConfig({ accentColor: sw.value });
                          showToast(`${sw.name} theme applied`);
                        }}
                        className={`h-5 w-5 rounded-full transition-transform duration-150 ${
                          active ? 'scale-125 ring-2 ring-white ring-offset-1 ring-offset-black' : 'opacity-75 hover:scale-110 hover:opacity-100'
                        }`}
                        style={{ backgroundColor: sw.value }}
                      />
                    );
                  })}
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* Interactive 2x2 Bento Capability Deck */}
        <section className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          {[
            {
              index: '01',
              title: 'Zero-iframe WebView',
              desc: 'हर टैब का अपना असली Android WebView — YouTube, Instagram और Google लॉगिन सीधे ऐप में।',
              actionLabel: 'Inspect code',
              onClick: () => setActiveView('studio'),
            },
            {
              index: '02',
              title: 'Speed Dial & Spaces',
              desc: `${quickSites.length} शॉर्टकट और अलग अकाउंट स्पेस — 1 क्लिक में जोड़ें और सीधे APK में बंडल करें।`,
              actionLabel: 'Manage sites',
              onClick: () => setActiveView('sites'),
            },
            {
              index: '03',
              title: config.adBlockEnabled ? 'Ad Shield Active (70+)' : 'Ad Shield Paused',
              desc: '70+ विज्ञापन नेटवर्क फ़िल्टर, कॉस्मेटिक CSS हाइडिंग और ऑटो पॉप-अप ब्लॉकर।',
              actionLabel: config.adBlockEnabled ? 'Pause shield' : 'Enable shield',
              onClick: () => {
                setConfig((prev) => ({ ...prev, adBlockEnabled: !prev.adBlockEnabled }));
                showToast(`Ad Shield ${!config.adBlockEnabled ? 'enabled' : 'paused'}`);
              },
            },
            {
              index: '04',
              title: 'Cloud APK Builder',
              desc: 'PC पर Android Studio की ज़रूरत नहीं — GitHub Actions से 4 चरणों में असली APK तैयार।',
              actionLabel: 'Open guide',
              onClick: () => setActiveView('guide'),
            },
          ].map((card) => (
            <button
              key={card.index}
              type="button"
              onClick={card.onClick}
              className="group flex flex-col justify-between rounded-[24px] border border-zinc-200 bg-white p-5 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-zinc-300 dark:border-white/[0.08] dark:bg-[#0C0D12] dark:hover:border-white/[0.2]"
            >
              <div className="flex items-start justify-between gap-3">
                <span
                  className="font-mono text-xs font-semibold tabular-nums"
                  style={{ color: config.accentColor }}
                >
                  {card.index}
                </span>
                <ArrowUpRight className="h-4 w-4 text-zinc-400 transition-transform duration-150 group-hover:-translate-y-0.5 group-hover:translate-x-0.5 group-hover:text-zinc-900 dark:group-hover:text-white" />
              </div>
              <div className="mt-5">
                <h2 className="font-display text-[17px] font-bold tracking-[-0.025em] text-zinc-950 dark:text-white">
                  {card.title}
                </h2>
                <p className="mt-1.5 text-[12.5px] leading-relaxed text-zinc-600 dark:text-zinc-400">
                  {card.desc}
                </p>
              </div>
              <div
                className="mt-4 text-xs font-semibold transition-opacity group-hover:opacity-80"
                style={{ color: config.accentColor }}
              >
                {card.actionLabel}
              </div>
            </button>
          ))}
        </section>

        {/* Bottom Visual Architecture Banner + Live Snapshot Numbers */}
        <section className="grid grid-cols-1 items-stretch gap-4 sm:grid-cols-[minmax(0,1.25fr)_minmax(0,0.75fr)]">
          <div className="relative min-h-[168px] overflow-hidden rounded-[24px] border border-zinc-200/80 bg-[#050507] dark:border-white/[0.08]">
            {!engineImgFailed ? (
              <img
                src={SPEED_LAYERS_IMG}
                alt="Parallel smoked obsidian glass layers representing OmniX multi-tab WebView engine"
                referrerPolicy="no-referrer"
                onError={() => setEngineImgFailed(true)}
                className="absolute inset-0 h-full w-full object-cover object-center"
              />
            ) : (
              <div className="absolute inset-0 bg-gradient-to-br from-[#050507] via-[#12141B] to-[#FF4D2A]/20" />
            )}
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-t from-[#050507]/90 via-[#050507]/30 to-transparent"
            />
            <div className="relative z-10 flex h-full flex-col justify-end p-5">
              <div className="flex items-center gap-2 text-[11px] font-medium text-zinc-300">
                <ShieldCheck className="h-3.5 w-3.5" style={{ color: config.accentColor }} />
                <span>Background Audio · WakeLock · Multi-WebView</span>
              </div>
              <p className="mt-1 font-display text-lg font-bold tracking-tight text-white">
                Zero Chrome hand-off inside every tab
              </p>
            </div>
          </div>

          <div className="grid grid-cols-2 divide-x divide-zinc-200 rounded-[24px] border border-zinc-200 bg-white p-5 dark:divide-white/[0.08] dark:border-white/[0.08] dark:bg-[#0C0D12]">
            <div className="flex flex-col justify-between pr-4">
              <span className="text-[11px] font-medium text-zinc-500 dark:text-zinc-400">
                Quick Sites
              </span>
              <span className="font-display text-4xl font-extrabold leading-none tracking-[-0.04em] text-zinc-950 dark:text-white tabular-nums">
                {quickSites.length}
              </span>
            </div>
            <div className="flex flex-col justify-between pl-4">
              <span className="text-[11px] font-medium text-zinc-500 dark:text-zinc-400">
                Open Tabs
              </span>
              <span className="font-display text-4xl font-extrabold leading-none tracking-[-0.04em] text-zinc-950 dark:text-white tabular-nums">
                {tabs.length}
              </span>
            </div>
          </div>
        </section>
      </div>
    );

  return (
    <div className="tb-studio-canvas min-h-screen bg-[#F5F5F7] text-[#09090B] dark:bg-[#050507] dark:text-[#FAFAFA]">
      <Header
        appName={config.appName}
        activeView={activeView}
        onChangeView={setActiveView}
        onDownloadZip={handleDownloadZip}
        accentColor={config.accentColor}
        isExporting={isExporting}
      />

      {/* Responsive Desktop 2-Column Workspace / Mobile Single Column */}
      <main className="mx-auto max-w-[1440px] px-4 pb-24 pt-6 sm:px-6 md:pb-14 lg:px-8 lg:pt-9">
        <div className="grid grid-cols-1 items-start gap-9 lg:grid-cols-[410px_minmax(0,1fr)] xl:gap-12">
          {/* Interactive Mobile Browser Preview */}
          <div className={`${activeView !== 'browser' ? 'hidden lg:block' : 'block'} lg:sticky lg:top-24`}>
            <MobileBrowserFrame
              config={config}
              isDark={isDark}
              onToggleTheme={() => setIsDark((d) => !d)}
              homeTemplate={homeTemplate}
              onChangeHomeTemplate={(tpl) => {
                setHomeTemplate(tpl);
                showToast(
                  tpl === 'simple'
                    ? 'Simple Home template enabled'
                    : tpl === 'clean_grid'
                      ? 'Clean Grid template enabled'
                      : 'Accounts template enabled'
                );
              }}
              wallpaperId={wallpaperId}
              onChangeWallpaper={(wpId) => {
                setWallpaperId(wpId);
                showToast(wpId === 'none' ? 'Default solid background' : 'Wallpaper applied');
              }}
              tabs={tabs}
              activeTab={activeTab}
              accountGroups={accountGroups}
              selectedSpaceFilter={selectedSpaceFilter}
              onChangeSpaceFilter={setSelectedSpaceFilter}
              quickSites={quickSites}
              bookmarks={bookmarks}
              history={history}
              onNavigate={handleNavigate}
              onBack={handleBack}
              onForward={handleForward}
              onReload={handleReload}
              onGoHome={handleGoHome}
              onCreateTab={handleCreateTab}
              onSwitchTab={(id) => setActiveTabId(id)}
              onCloseTab={handleCloseTab}
              onCloseAllTabs={handleCloseAllTabs}
              onToggleBookmark={handleToggleBookmark}
              onRemoveBookmark={handleRemoveBookmark}
              onClearHistory={() => {
                setHistory([]);
                showToast('History cleared');
              }}
              onToggleDesktopTab={() =>
                setTabs((prev) =>
                  prev.map((t) =>
                    t.id === activeTab.id ? { ...t, isDesktopMode: !t.isDesktopMode } : t
                  )
                )
              }
              onToggleAdBlock={() => {
                setConfig((prev) => ({ ...prev, adBlockEnabled: !prev.adBlockEnabled }));
                showToast(`Ad Shield ${!config.adBlockEnabled ? 'enabled' : 'disabled'}`);
              }}
              onTogglePopupBlock={() => {
                setConfig((prev) => ({ ...prev, popupBlockEnabled: !prev.popupBlockEnabled }));
                showToast(`Pop-up Blocker ${!config.popupBlockEnabled ? 'enabled' : 'disabled'}`);
              }}
              onToggleBackgroundPlay={() => {
                setConfig((prev) => ({ ...prev, backgroundPlayEnabled: !prev.backgroundPlayEnabled }));
                showToast(`Background Audio Play ${!config.backgroundPlayEnabled ? 'enabled' : 'disabled'}`);
              }}
              onOpenQuickSite={handleOpenQuickSite}
              onCreateSeparateAccountTab={() => {
                const label = nextAccountLabel();
                handleCreateTab('', false, undefined, `acct_${Date.now()}`, label);
              }}
              onQuickAddSite={(name, url, separateAccount, accountLabel, groupId) =>
                handleAddSite(name, url, 'Tools', config.accentColor, separateAccount, accountLabel, groupId)
              }
              onUpdateSite={handleUpdateSite}
              onRemoveSite={handleRemoveSite}
              onAddGroup={handleAddGroup}
              onUpdateGroup={handleUpdateGroup}
              onDeleteGroup={handleDeleteGroup}
              onMoveSiteInGroup={handleMoveSiteInGroup}
              onClearAllDefaults={handleClearAllDefaults}
              onRestoreDefaults={handleRestoreDefaults}
              appLockEnabled={appLock.enabled && Boolean(appLock.hash)}
              onSaveAppLockPattern={handleSaveAppLockPattern}
              onVerifyAppLockPattern={handleVerifyAppLockPattern}
              onClearAppLockPattern={handleClearAppLockPattern}
              extAppLockEnabled={extAppLock.enabled}
              lockedAppIds={extAppLock.lockedIds}
              onToggleExtAppLock={handleToggleExtAppLock}
              onToggleLockedAppId={handleToggleLockedAppId}
            />
          </div>

          {/* Right Studio Panel */}
          <div className="min-w-0">
            {desktopSidePanel}
          </div>
        </div>
      </main>

      {/* Mobile Bottom Navigation Bar (only on small screens, compact height <=15% viewport cap) */}
      <nav
        aria-label="Mobile workspace navigation"
        className="fixed bottom-0 left-0 right-0 z-40 grid h-14 grid-cols-4 border-t border-zinc-200 bg-white/90 backdrop-blur-xl md:hidden pb-safe dark:border-white/[0.08] dark:bg-[#050507]/90"
      >
        {[
          { id: 'browser' as StudioView, label: 'Browser', icon: Globe },
          { id: 'sites' as StudioView, label: 'Sites', icon: LayoutGrid },
          { id: 'studio' as StudioView, label: 'APK Code', icon: Code2 },
          { id: 'guide' as StudioView, label: 'Guide', icon: BookOpen },
        ].map((item) => {
          const Icon = item.icon;
          const active = activeView === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveView(item.id)}
              className={`flex flex-col items-center justify-center gap-0.5 text-[10px] font-medium transition-colors ${
                active ? 'text-zinc-950 dark:text-white' : 'text-zinc-500 dark:text-zinc-400'
              }`}
              style={active ? { color: config.accentColor } : undefined}
            >
              <Icon className="h-5 w-5" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Lightweight Toast Notification */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-20 left-1/2 z-50 -translate-x-1/2 rounded-full border border-white/10 bg-[#0C0D12] px-5 py-2.5 text-xs font-medium text-white shadow-2xl md:bottom-6"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
