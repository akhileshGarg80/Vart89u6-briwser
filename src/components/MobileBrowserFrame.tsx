import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  ArrowUp,
  Bookmark,
  Calculator,
  Check,
  ChevronRight,
  Clock,
  Download,
  ExternalLink,
  EyeOff,
  FileCheck2,
  Globe,
  Headphones,
  Home,
  Image as ImageIcon,
  LayoutGrid,
  Lock,
  MessageCircle,
  Monitor,
  Moon,
  MoreVertical,
  Music2,
  Palette,
  Pencil,
  Play,
  Plus,
  Rocket,
  RotateCcw,
  RotateCw,
  Search,
  Settings,
  Shield,
  ShieldAlert,
  ShieldCheck,
  ShoppingBag,
  Smartphone,
  Star,
  StickyNote,
  Sun,
  Trash2,
  UserPlus,
  X,
  Zap,
} from 'lucide-react';
import cosmicBgImg from '../assets/images/infinity_cosmic_bg_1798512591961.jpg';
import heroYoutubeImg from '../assets/images/hero_youtube_3d_1798512591420.jpg';
import ytMusicCardImg from '../assets/images/card_yt_music_bg_1798512591473.jpg';
import mediaSaverCardImg from '../assets/images/card_media_saver_bg_1798512593309.jpg';
import type {
  AccountGroup,
  BookmarkItem,
  BrowserConfig,
  BrowserTab,
  HistoryItem,
  HomeTemplateId,
  QuickSite,
} from '../types/browser';
import {
  BUILT_IN_WALLPAPERS,
  deriveTitleFromUrl,
  formatShortTime,
  getDisplayHost,
  GROUP_COLOR_SWATCHES,
  HOME_TEMPLATES,
  SEARCH_ENGINES,
} from '../lib/browserUtils';
import { SiteIcon } from './SiteIcon';
import { PatternLockModal, type PatternLockMode } from './PatternLockModal';
import { InstaStoryOverlay } from './InstaStoryOverlay';

const LOGO_SRC = '/src/assets/images/nexora_app_logo_1798519316617.jpg';

interface MobileBrowserFrameProps {
  config: BrowserConfig;
  isDark: boolean;
  onToggleTheme: () => void;
  homeTemplate: HomeTemplateId;
  onChangeHomeTemplate: (tpl: HomeTemplateId) => void;
  wallpaperId: string;
  onChangeWallpaper: (wpId: string) => void;
  tabs: BrowserTab[];
  activeTab: BrowserTab;
  accountGroups: AccountGroup[];
  selectedSpaceFilter: string;
  onChangeSpaceFilter: (spaceId: string) => void;
  quickSites: QuickSite[];
  bookmarks: BookmarkItem[];
  history: HistoryItem[];
  onNavigate: (input: string) => void;
  onBack: () => void;
  onForward: () => void;
  onReload: () => void;
  onGoHome: () => void;
  onCreateTab: (
    url?: string,
    isIncognito?: boolean,
    openedFromTitle?: string,
    profileId?: string,
    profileLabel?: string
  ) => void;
  onCreateSeparateAccountTab: () => void;
  onOpenQuickSite: (site: QuickSite) => void;
  onSwitchTab: (id: string) => void;
  onCloseTab: (id: string) => void;
  onCloseAllTabs: (spaceId?: string) => void;
  onToggleBookmark: (title: string, url: string) => void;
  onRemoveBookmark: (id: string) => void;
  onClearHistory: () => void;
  onToggleDesktopTab: () => void;
  onToggleAdBlock: () => void;
  onTogglePopupBlock: () => void;
  onToggleBackgroundPlay: () => void;
  onQuickAddSite: (
    name: string,
    url: string,
    separateAccount?: boolean,
    accountLabel?: string,
    groupId?: string
  ) => void;
  onUpdateSite: (id: string, patch: { name?: string; url?: string; groupId?: string }) => void;
  onRemoveSite: (id: string) => void;
  onAddGroup: (name: string, color: string, emailHint?: string) => void;
  onUpdateGroup: (id: string, patch: Partial<Pick<AccountGroup, 'name' | 'color' | 'emailHint'>>) => void;
  onDeleteGroup: (id: string) => void;
  onMoveSiteInGroup: (groupId: string, siteId: string, direction: 'left' | 'right') => void;
  onClearAllDefaults: () => void;
  onRestoreDefaults: () => void;
  appLockEnabled: boolean;
  onSaveAppLockPattern: (pattern: number[]) => Promise<void>;
  onVerifyAppLockPattern: (pattern: number[]) => Promise<boolean>;
  onClearAppLockPattern: () => void;
  extAppLockEnabled: boolean;
  lockedAppIds: string[];
  onToggleExtAppLock: () => boolean;
  onToggleLockedAppId: (appId: string) => void;
}

const PREVIEW_INSTALLED_APPS = [
  { id: 'com.instagram.android', name: 'Instagram', color: '#E1306C' },
  { id: 'com.whatsapp', name: 'WhatsApp', color: '#25D366' },
  { id: 'com.phonepe.app', name: 'PhonePe', color: '#5F259F' },
  { id: 'com.google.android.youtube', name: 'YouTube', color: '#FF0000' },
  { id: 'org.telegram.messenger', name: 'Telegram', color: '#26A5E4' },
  { id: 'cris.org.in.prs.ima', name: 'IRCTC Rail Connect', color: '#2563EB' },
  { id: 'com.android.settings', name: 'Settings', color: '#475569' },
  { id: 'com.google.android.apps.photos', name: 'Photos', color: '#0EA5E9' },
];

function getProfileColor(profileId = 'default'): string {
  const palette = ['#10B981', '#F59E0B', '#EC4899', '#06B6D4', '#F97316', '#8B5CF6'];
  let hash = 0;
  for (let i = 0; i < profileId.length; i += 1) {
    hash = (hash * 31 + profileId.charCodeAt(i)) | 0;
  }
  return palette[Math.abs(hash) % palette.length];
}

type OverlaySheet =
  | 'none'
  | 'tabs'
  | 'menu'
  | 'settings'
  | 'templates'
  | 'wallpapers'
  | 'notes'
  | 'calculator'
  | 'bookmarks'
  | 'history'
  | 'addSite'
  | 'manageHome'
  | 'appLockMenu'
  | 'extAppLock';

export function MobileBrowserFrame({
  config,
  isDark,
  onToggleTheme,
  homeTemplate,
  onChangeHomeTemplate,
  wallpaperId,
  onChangeWallpaper,
  tabs,
  activeTab,
  accountGroups,
  selectedSpaceFilter,
  onChangeSpaceFilter,
  quickSites,
  bookmarks,
  history,
  onNavigate,
  onBack,
  onForward,
  onReload,
  onGoHome,
  onCreateTab,
  onCreateSeparateAccountTab,
  onOpenQuickSite,
  onSwitchTab,
  onCloseTab,
  onCloseAllTabs,
  onToggleBookmark,
  onRemoveBookmark,
  onClearHistory,
  onToggleDesktopTab,
  onToggleAdBlock,
  onTogglePopupBlock,
  onToggleBackgroundPlay,
  onQuickAddSite,
  onUpdateSite,
  onRemoveSite,
  onAddGroup,
  onUpdateGroup,
  onDeleteGroup,
  onMoveSiteInGroup,
  onClearAllDefaults,
  onRestoreDefaults,
  appLockEnabled,
  onSaveAppLockPattern,
  onVerifyAppLockPattern,
  onClearAppLockPattern,
  extAppLockEnabled,
  lockedAppIds,
  onToggleExtAppLock,
  onToggleLockedAppId,
}: MobileBrowserFrameProps) {
  const [addressDraft, setAddressDraft] = useState('');
  const [isEditingAddress, setIsEditingAddress] = useState(false);
  const [sheet, setSheet] = useState<OverlaySheet>('none');
  const [storyOpen, setStoryOpen] = useState(false);
  const [exploreOpen, setExploreOpen] = useState(false);
  const [exploreLaunchId, setExploreLaunchId] = useState<string>('');
  const [recentQuickApps, setRecentQuickApps] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem('omnix.recentQuickApps.v1');
      const parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed.filter((x): x is string => typeof x === 'string') : [];
    } catch {
      return [];
    }
  });

  const recordQuickApp = (id: string) => {
    const clean = id.trim().toLowerCase();
    if (!clean) return;
    setRecentQuickApps((prev) => {
      const next = [clean, ...prev.filter((item) => item !== clean)].slice(0, 12);
      try {
        localStorage.setItem('omnix.recentQuickApps.v1', JSON.stringify(next));
      } catch {
        // ignore storage quota errors
      }
      return next;
    });
  };

  const openHubApp = (launchId = '') => {
    setExploreLaunchId(launchId);
    setExploreOpen(true);
  };

  useEffect(() => {
    const onMsg = (e: MessageEvent) => {
      const data = e.data;
      if (!data || typeof data !== 'object') return;
      if (data.type === 'omnix-close' || data.type === 'nexora-close' || data.type === 'veltrix-close') {
        setExploreOpen(false);
        setExploreLaunchId('');
      } else if ((data.type === 'omnix-recent-app' || data.type === 'veltrix-recent-app') && typeof data.id === 'string') {
        recordQuickApp(data.id);
      } else if (data.type === 'omnix-open-app' || data.type === 'nexora-open-app' || data.type === 'veltrix-open-app') {
        setExploreOpen(false);
        setExploreLaunchId('');
        const uri = typeof data.uri === 'string' ? data.uri : '';
        const webUrl = typeof data.webUrl === 'string' ? data.webUrl : '';
        if (uri.includes('insta-story')) {
          recordQuickApp('story');
          setStoryOpen(true);
        } else if (uri.includes('app-lock')) {
          recordQuickApp('applock');
          setSheet('extAppLock');
        } else if (webUrl) {
          onNavigate(webUrl);
        } else if (uri.includes('p2p-chat')) {
          recordQuickApp('p2p');
          onNavigate('https://p2pchat-lake.vercel.app/');
        }
      }
    };
    window.addEventListener('message', onMsg);
    return () => window.removeEventListener('message', onMsg);
  }, [onNavigate]);
  const [quickNoteDraft, setQuickNoteDraft] = useState<string>(() => {
    try {
      return localStorage.getItem('tb_quick_notes_text') || '';
    } catch {
      return '';
    }
  });
  const [calcExpr, setCalcExpr] = useState<string>('0');
  const [calcPrev, setCalcPrev] = useState<number | null>(null);
  const [calcOp, setCalcOp] = useState<string>('');
  const [calcReset, setCalcReset] = useState<boolean>(false);
  const [extAppFilter, setExtAppFilter] = useState('');
  const [lockOverlayMode, setLockOverlayMode] = useState<PatternLockMode | null>(() =>
    appLockEnabled ? 'UNLOCK' : null
  );
  const [lockPendingPattern, setLockPendingPattern] = useState<number[] | null>(null);
  const [lockErrorText, setLockErrorText] = useState<string | null>(null);
  const [historyFilter, setHistoryFilter] = useState('');
  const [newSiteName, setNewSiteName] = useState('');
  const [newSiteUrl, setNewSiteUrl] = useState('');
  const [newSiteGroupId, setNewSiteGroupId] = useState<string>('');
  const [newSiteSeparate, setNewSiteSeparate] = useState(false);
  const [newSiteAccountLabel, setNewSiteAccountLabel] = useState('');
  const [selectedManageGroupId, setSelectedManageGroupId] = useState<string>(
    () => accountGroups[0]?.id || ''
  );
  const setSelectedSpaceFilter = (next: string | ((prev: string) => string)) => {
    const resolved = typeof next === 'function' ? next(selectedSpaceFilter) : next;
    onChangeSpaceFilter(resolved);
  };
  const tabsForSpace = (spaceId: string): BrowserTab[] => {
    if (spaceId === 'all') return tabs;
    const grp = accountGroups.find((g) => g.id === spaceId);
    if (!grp) return tabs;
    const targetProfile = grp.profileId || 'default';
    return tabs.filter((t) => {
      const tp = t.profileId || 'default';
      return tp === targetProfile || (Boolean(grp.isOther) && tp === 'default');
    });
  };
  const visibleTabs = tabsForSpace(selectedSpaceFilter);
  const activeSpaceGroup =
    selectedSpaceFilter !== 'all'
      ? accountGroups.find((g) => g.id === selectedSpaceFilter)
      : undefined;
  const [homeEditMode, setHomeEditMode] = useState<boolean>(false);
  const [showNewGroupForm, setShowNewGroupForm] = useState(false);
  const [confirmClearAll, setConfirmClearAll] = useState(false);
  const [newGroupName, setNewGroupName] = useState('');
  const [newGroupColor, setNewGroupColor] = useState(GROUP_COLOR_SWATCHES[0].value);
  const [editingGroupId, setEditingGroupId] = useState<string | null>(null);
  const [editGroupName, setEditGroupName] = useState('');
  const [editGroupColor, setEditGroupColor] = useState(GROUP_COLOR_SWATCHES[0].value);
  const [editingSiteId, setEditingSiteId] = useState<string | null>(null);
  const [editSiteName, setEditSiteName] = useState('');
  const [editSiteUrl, setEditSiteUrl] = useState('');
  const [editSiteGroupId, setEditSiteGroupId] = useState('');
  const [logoFailed, setLogoFailed] = useState(false);
  const [isHoldingTabs, setIsHoldingTabs] = useState(false);
  const [showHoldIndicator, setShowHoldIndicator] = useState(false);
  const [dragTabId, setDragTabId] = useState<string | null>(null);
  const [dragOffsetY, setDragOffsetY] = useState(0);
  const [closingTabId, setClosingTabId] = useState<string | null>(null);
  const [heroSlideIdx, setHeroSlideIdx] = useState(0);

  const holdTimerRef = useRef<number | null>(null);
  const holdShowTimerRef = useRef<number | null>(null);
  const holdTriggeredRef = useRef(false);
  const dockDownPosRef = useRef<{ x: number; y: number } | null>(null);
  const addressInputRef = useRef<HTMLInputElement | null>(null);
  const carouselRef = useRef<HTMLDivElement | null>(null);
  const miniStripRef = useRef<HTMLDivElement | null>(null);
  const [focusedTabId, setFocusedTabId] = useState<string>(activeTab.id);
  const [recentsLiveMode, setRecentsLiveMode] = useState(false);
  const cardDragRef = useRef<{
    tabId: string;
    startX: number;
    startY: number;
    axis: 'none' | 'x' | 'y';
  } | null>(null);
  const suppressCardClickRef = useRef(false);

  const hasUrl = Boolean(activeTab.url);
  const canGoBack = hasUrl && (activeTab.historyIndex > 0 || activeTab.historyStack.length > 0);
  const canGoForward = activeTab.historyIndex < activeTab.historyStack.length - 1;
  const isCurrentBookmarked = hasUrl && bookmarks.some((b) => b.url === activeTab.url);

  useEffect(() => {
    if (sheet === 'tabs') {
      setFocusedTabId(activeTab.id);
      if (carouselRef.current) {
        const targetEl = carouselRef.current.querySelector<HTMLElement>(
          `[data-tab-card="${activeTab.id}"]`
        );
        if (targetEl) {
          targetEl.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
        }
      }
      if (miniStripRef.current) {
        const miniEl = miniStripRef.current.querySelector<HTMLElement>(
          `[data-mini-tab="${activeTab.id}"]`
        );
        if (miniEl) {
          miniEl.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
        }
      }
    }
  }, [sheet, activeTab.id]);

  useEffect(() => {
    if (tabs.length > 0 && !tabs.some((t) => t.id === focusedTabId)) {
      setFocusedTabId(activeTab.id);
    }
  }, [tabs, focusedTabId, activeTab.id]);

  const handleCarouselScroll = () => {
    const container = carouselRef.current;
    if (!container) return;
    const center = container.scrollLeft + container.clientWidth / 2;
    const cards = Array.from(container.querySelectorAll<HTMLElement>('[data-tab-card]'));
    let closestId: string | null = null;
    let closestDist = Infinity;
    for (const card of cards) {
      const cardCenter = card.offsetLeft + card.offsetWidth / 2;
      const dist = Math.abs(cardCenter - center);
      if (dist < closestDist) {
        closestDist = dist;
        closestId = card.dataset.tabCard || null;
      }
    }
    if (closestId && closestId !== focusedTabId) {
      setFocusedTabId(closestId);
      const miniEl = miniStripRef.current?.querySelector<HTMLElement>(
        `[data-mini-tab="${closestId}"]`
      );
      miniEl?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    }
  };

  const handleMiniTabClick = (tabId: string) => {
    if (tabId === focusedTabId) {
      onSwitchTab(tabId);
      setSheet('none');
      return;
    }
    setFocusedTabId(tabId);
    const bigCard = carouselRef.current?.querySelector<HTMLElement>(`[data-tab-card="${tabId}"]`);
    bigCard?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    const miniCard = miniStripRef.current?.querySelector<HTMLElement>(`[data-mini-tab="${tabId}"]`);
    miniCard?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
  };

  const clearHoldTimer = () => {
    if (holdTimerRef.current) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    if (holdShowTimerRef.current) {
      window.clearTimeout(holdShowTimerRef.current);
      holdShowTimerRef.current = null;
    }
    setIsHoldingTabs(false);
    setShowHoldIndicator(false);
  };

  useEffect(() => {
    return () => {
      clearHoldTimer();
    };
  }, []);

  const handleDockPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (lockOverlayMode) return;
    clearHoldTimer();
    holdTriggeredRef.current = false;
    dockDownPosRef.current = { x: e.clientX, y: e.clientY };
    setIsHoldingTabs(true);

    holdShowTimerRef.current = window.setTimeout(() => {
      setShowHoldIndicator(true);
    }, 60);

    holdTimerRef.current = window.setTimeout(() => {
      holdTriggeredRef.current = true;
      clearHoldTimer();
      addressInputRef.current?.blur();
      setIsEditingAddress(false);
      setSheet('tabs');
    }, 250);
  };

  const handleDockPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dockDownPosRef.current) return;
    const dx = e.clientX - dockDownPosRef.current.x;
    const dy = e.clientY - dockDownPosRef.current.y;
    if (Math.hypot(dx, dy) > 48) {
      clearHoldTimer();
    }
  };

  const handleDockPointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    const start = dockDownPosRef.current;
    dockDownPosRef.current = null;
    const wasTriggered = holdTriggeredRef.current;
    clearHoldTimer();

    if (wasTriggered || !start) return;
    const deltaX = e.clientX - start.x;
    const deltaY = e.clientY - start.y;
    if (Math.abs(deltaX) > 60 && Math.abs(deltaX) > Math.abs(deltaY) * 1.4 && visibleTabs.length > 1) {
      const currentIdx = Math.max(
        0,
        visibleTabs.findIndex((t) => t.id === activeTab.id)
      );
      const nextIdx =
        deltaX < 0
          ? (currentIdx + 1) % visibleTabs.length
          : (currentIdx - 1 + visibleTabs.length) % visibleTabs.length;
      onSwitchTab(visibleTabs[nextIdx].id);
      return;
    }

    // If user performed a clean short tap directly on the Search/URL input, focus it now
    const target = e.target as HTMLElement | null;
    if (target === addressInputRef.current && Math.hypot(deltaX, deltaY) <= 24) {
      addressInputRef.current?.focus();
    }
  };

  const handleDockClickCapture = (e: React.MouseEvent<HTMLDivElement>) => {
    if (holdTriggeredRef.current) {
      holdTriggeredRef.current = false;
      e.preventDefault();
      e.stopPropagation();
    }
  };

  const handleCardPointerDown = (e: React.PointerEvent<HTMLDivElement>, tabId: string) => {
    if ((e.target as HTMLElement).closest('button[aria-label^="Close "]')) return;
    suppressCardClickRef.current = false;
    cardDragRef.current = {
      tabId,
      startX: e.clientX,
      startY: e.clientY,
      axis: 'none',
    };
  };

  const handleCardPointerMove = (e: React.PointerEvent<HTMLDivElement>, tabId: string) => {
    const drag = cardDragRef.current;
    if (!drag || drag.tabId !== tabId) return;
    const dx = e.clientX - drag.startX;
    const dy = e.clientY - drag.startY;

    if (drag.axis === 'none') {
      if (Math.abs(dy) > 10 && Math.abs(dy) > Math.abs(dx) * 1.15 && dy < 0) {
        drag.axis = 'y';
        suppressCardClickRef.current = true;
        e.currentTarget.setPointerCapture(e.pointerId);
        setDragTabId(tabId);
      } else if (Math.abs(dx) > 10 && Math.abs(dx) >= Math.abs(dy)) {
        drag.axis = 'x';
      }
    }

    if (drag.axis === 'y') {
      const clampedY = Math.min(18, dy);
      setDragOffsetY(clampedY);
    }
  };

  const handleCardPointerUp = (tabId: string) => {
    const drag = cardDragRef.current;
    cardDragRef.current = null;
    if (!drag || drag.tabId !== tabId || drag.axis !== 'y') return;

    if (dragOffsetY < -95) {
      setClosingTabId(tabId);
      setDragOffsetY(-480);
      window.setTimeout(() => {
        onCloseTab(tabId);
        setClosingTabId(null);
        setDragTabId(null);
        setDragOffsetY(0);
      }, 180);
    } else {
      setDragTabId(null);
      setDragOffsetY(0);
    }
  };

  const handleCardPointerCancel = () => {
    cardDragRef.current = null;
    setDragTabId(null);
    setDragOffsetY(0);
  };

  const filteredHistory = useMemo(() => {
    const q = historyFilter.trim().toLowerCase();
    if (!q) return history;
    return history.filter(
      (item) => item.title.toLowerCase().includes(q) || item.url.toLowerCase().includes(q)
    );
  }, [history, historyFilter]);

  const handleAddressSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!addressDraft.trim()) return;
    onNavigate(addressDraft);
    setIsEditingAddress(false);
  };

  const openAddSiteForGroup = (groupId: string) => {
    setNewSiteName('');
    setNewSiteUrl('');
    setNewSiteGroupId(groupId);
    setNewSiteSeparate(false);
    setNewSiteAccountLabel('');
    setSheet('addSite');
  };

  const handleQuickAddSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newSiteName.trim() || !newSiteUrl.trim()) return;
    onQuickAddSite(
      newSiteName.trim(),
      newSiteUrl.trim(),
      newSiteSeparate,
      newSiteAccountLabel.trim(),
      newSiteGroupId || accountGroups[0]?.id
    );
    setNewSiteName('');
    setNewSiteUrl('');
    setNewSiteSeparate(false);
    setNewSiteAccountLabel('');
    setSheet('none');
  };

  const handleAddGroupSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newGroupName.trim()) return;
    onAddGroup(newGroupName.trim(), newGroupColor);
    setNewGroupName('');
    setShowNewGroupForm(false);
    const nextIdx = (GROUP_COLOR_SWATCHES.findIndex((s) => s.value === newGroupColor) + 1) % GROUP_COLOR_SWATCHES.length;
    setNewGroupColor(GROUP_COLOR_SWATCHES[nextIdx].value);
  };

  useEffect(() => {
    if (accountGroups.length === 0) {
      setSelectedManageGroupId('');
      setSelectedSpaceFilter('all');
      return;
    }
    if (!accountGroups.some((g) => g.id === selectedManageGroupId)) {
      setSelectedManageGroupId(accountGroups[0].id);
    }
  }, [accountGroups, selectedManageGroupId]);

  const handlePatternComplete = async (pattern: number[]): Promise<'ok' | 'next' | 'error'> => {
    if (!lockOverlayMode) return 'ok';
    setLockErrorText(null);

    if (lockOverlayMode === 'UNLOCK') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        window.setTimeout(() => setLockOverlayMode(null), 180);
        return 'ok';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    if (lockOverlayMode === 'SET_PATTERN') {
      if (pattern.length < 4) {
        setLockErrorText('Connect at least 4 dots');
        return 'error';
      }
      setLockPendingPattern(pattern);
      window.setTimeout(() => {
        setLockErrorText(null);
        setLockOverlayMode('CONFIRM_PATTERN');
      }, 180);
      return 'next';
    }

    if (lockOverlayMode === 'CONFIRM_PATTERN') {
      const matches =
        lockPendingPattern !== null &&
        lockPendingPattern.length === pattern.length &&
        lockPendingPattern.every((v, i) => v === pattern[i]);
      if (matches) {
        await onSaveAppLockPattern(pattern);
        setLockPendingPattern(null);
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode(null);
        }, 220);
        return 'ok';
      }
      setLockErrorText("Patterns didn't match — try again");
      return 'error';
    }

    if (lockOverlayMode === 'VERIFY_TO_DISABLE') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        onClearAppLockPattern();
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode(null);
        }, 200);
        return 'ok';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    if (lockOverlayMode === 'VERIFY_TO_CHANGE') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        setLockPendingPattern(null);
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode('SET_PATTERN');
        }, 180);
        return 'next';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    return 'ok';
  };

  const activeWallpaper = useMemo(
    () => BUILT_IN_WALLPAPERS.find((w) => w.id === wallpaperId) ?? null,
    [wallpaperId]
  );
  const currentTemplateMeta = useMemo(
    () => HOME_TEMPLATES.find((t) => t.id === homeTemplate) ?? HOME_TEMPLATES[0],
    [homeTemplate]
  );
  const hasWp = Boolean(activeWallpaper?.url) && !hasUrl;

  const accentStyle = { color: config.accentColor };
  const accentBgStyle = { backgroundColor: config.accentColor };

  return (
    <div className="flex flex-col items-center">
      {/* Machined Titanium Flagship Phone Shell */}
      <div className="tb-phone-chassis relative flex h-[732px] w-full max-w-[392px] flex-col overflow-hidden rounded-[2.85rem] border-[6px] border-[#1D1F27] bg-[#F5F5F7] ring-1 ring-white/10 dark:border-[#1E2028] dark:bg-[#07080B]">
        {hasWp && activeWallpaper && (
          <>
            <img
              src={activeWallpaper.url}
              alt=""
              aria-hidden="true"
              className="pointer-events-none absolute inset-0 h-full w-full object-cover"
            />
            <div
              aria-hidden="true"
              className={`pointer-events-none absolute inset-0 ${
                isDark ? 'bg-[#050608]/45' : 'bg-[#F5F5F7]/50'
              }`}
            />
          </>
        )}

        {/* Minimal Status Bar with Dynamic Island */}
        <div className={`relative z-10 flex h-8 shrink-0 items-center justify-between px-6 pt-1 text-[11px] font-semibold tabular-nums ${
          hasWp ? (isDark ? 'text-white/95' : 'text-zinc-950') : 'text-zinc-600 dark:text-zinc-300'
        }`}>
          <span>09:41</span>
          <div className="flex h-[22px] w-[82px] items-center justify-end rounded-full bg-black px-2.5 ring-1 ring-white/10" aria-hidden="true">
            <span className="h-2 w-2 rounded-full bg-[#1C2029] ring-1 ring-white/10" />
          </div>
          <span className="text-[10.5px] font-semibold tracking-tight">{activeTab.isIncognito ? 'Private' : '5G'}</span>
        </div>

        {/* Ultra-Slim Loading Progress Strip */}
        <div className="relative z-10 h-[2px] w-full shrink-0 bg-transparent">
          {activeTab.isLoading && (
            <div
              className="h-full transition-all duration-150"
              style={{ width: `${activeTab.progress}%`, backgroundColor: config.accentColor }}
            />
          )}
        </div>

        {/* Immersive Main Viewport */}
        <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-3 pt-2 no-scrollbar">
          {!hasUrl ? (
            <div className="relative flex min-h-full flex-col justify-between gap-3">
              {/* Cosmic Nebula Backdrop (default dark simple home) */}
              {!hasWp && isDark && homeTemplate !== 'accounts' ? (
                <img
                  src={cosmicBgImg}
                  alt=""
                  aria-hidden="true"
                  className="pointer-events-none fixed inset-0 h-full w-full object-cover opacity-90"
                  style={{ position: 'absolute', inset: '-44px -16px -12px -16px', width: 'calc(100% + 32px)', height: 'calc(100% + 56px)' }}
                />
              ) : (
                !hasWp && (
                  <div
                    aria-hidden="true"
                    className="pointer-events-none absolute -left-10 -right-10 -top-10 h-52 blur-3xl opacity-35"
                    style={{
                      background: `radial-gradient(circle at 50% 25%, ${config.accentColor}, transparent 70%)`,
                    }}
                  />
                )
              )}

              <div className="relative space-y-3">
                {/* Top-Left Accounts Controls (mirrors Android home top bar) */}
                {homeTemplate === 'accounts' && (
                  <div className="absolute left-0 top-0 z-10 flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setHomeEditMode((prev) => !prev)}
                      aria-label="Toggle edit mode"
                      title={homeEditMode ? 'Done editing' : 'Edit apps'}
                      style={
                        homeEditMode
                          ? {
                              backgroundColor: `${config.accentColor}22`,
                              borderColor: `${config.accentColor}66`,
                              color: config.accentColor,
                            }
                          : undefined
                      }
                      className="flex h-8 w-8 items-center justify-center rounded-full border border-zinc-900/10 bg-white/80 text-zinc-700 backdrop-blur-md transition-all hover:scale-105 hover:text-zinc-950 active:scale-95 dark:border-white/12 dark:bg-white/[0.08] dark:text-zinc-200 dark:hover:bg-white/[0.14] dark:hover:text-white"
                    >
                      {homeEditMode ? <Check className="h-3.5 w-3.5" /> : <Pencil className="h-3.5 w-3.5" />}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedManageGroupId(
                          selectedSpaceFilter !== 'all' ? selectedSpaceFilter : accountGroups[0]?.id || ''
                        );
                        setShowNewGroupForm(accountGroups.length === 0);
                        setConfirmClearAll(false);
                        setSheet('manageHome');
                      }}
                      aria-label="Manage account spaces"
                      className="flex h-8 items-center gap-1.5 rounded-full border border-zinc-900/10 bg-white/80 px-2.5 text-[11px] font-semibold text-zinc-800 backdrop-blur-md transition-all hover:bg-white active:scale-95 dark:border-white/12 dark:bg-white/[0.08] dark:text-zinc-100 dark:hover:bg-white/[0.14]"
                    >
                      <LayoutGrid className="h-3.5 w-3.5" />
                      <span>Spaces</span>
                    </button>
                  </div>
                )}

                {/* Top-Right Home Actions (Accounts template only — simple template uses compact inline header pill) */}
                {homeTemplate === 'accounts' && (
                  <div className="absolute right-0 top-0 z-10 flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={onToggleTheme}
                      aria-label="Toggle dark or light theme"
                      title={isDark ? 'Switch to Light mode' : 'Switch to Dark mode'}
                      className="flex h-8 w-8 items-center justify-center rounded-full border border-zinc-900/10 bg-white/80 text-zinc-700 backdrop-blur-md transition-all hover:scale-105 hover:text-zinc-950 active:scale-95 dark:border-white/12 dark:bg-white/[0.08] dark:text-zinc-200 dark:hover:bg-white/[0.14] dark:hover:text-white"
                    >
                      {isDark ? <Sun className="h-3.5 w-3.5" /> : <Moon className="h-3.5 w-3.5" />}
                    </button>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      aria-label="Browser settings"
                      title="Settings"
                      className="flex h-8 w-8 items-center justify-center rounded-full border border-zinc-900/10 bg-white/80 text-zinc-700 backdrop-blur-md transition-all hover:scale-105 hover:text-zinc-950 active:scale-95 dark:border-white/12 dark:bg-white/[0.08] dark:text-zinc-200 dark:hover:bg-white/[0.14] dark:hover:text-white"
                    >
                      <Settings className="h-3.5 w-3.5" />
                    </button>
                  </div>
                )}

                {homeTemplate === 'accounts' ? (
                  <>
                    {/* Next-Gen Sculptural Brand Hero (Spaces Deck template) */}
                    <div className="flex flex-col items-center pt-5 text-center">
                      <div
                        className="h-14 w-14 overflow-hidden rounded-[20px] bg-[#07080B] ring-1 ring-white/15 transition-transform duration-200 hover:scale-105"
                        style={{
                          boxShadow: `0 16px 36px -12px ${config.accentColor}66`,
                        }}
                      >
                        {!logoFailed ? (
                          <img
                            src={LOGO_SRC}
                            alt={`${config.appName} logo`}
                            referrerPolicy="no-referrer"
                            onError={() => setLogoFailed(true)}
                            className="h-full w-full scale-[1.18] object-cover"
                          />
                        ) : (
                          <div
                            className="flex h-full w-full items-center justify-center font-display text-xl font-extrabold text-white"
                            style={accentBgStyle}
                          >
                            {(config.appName.trim()[0] || 'I').toUpperCase()}
                          </div>
                        )}
                      </div>
                      <h2 className={`mt-3 font-display text-[28px] font-extrabold leading-none tracking-[-0.05em] ${
                        hasWp ? (isDark ? 'text-white' : 'text-zinc-950') : 'text-zinc-950 dark:text-white'
                      }`}>
                        {config.appName.trim() || 'OmniX'}
                      </h2>
                      <p className={`mt-1.5 text-[11px] font-medium tracking-wide ${
                        hasWp ? (isDark ? 'text-zinc-200/85' : 'text-zinc-800') : 'text-zinc-500 dark:text-zinc-400'
                      }`}>
                        {activeTab.isIncognito ? 'Private session · Zero trace' : 'Superfast · Private · Ad-Free'}
                      </p>
                    </div>
                  </>
                ) : (
                  /* Cosmic Neon Header (Matches User Reference) */
                  <div className="flex items-center gap-3 pt-1">
                    <div className="h-[46px] w-[46px] shrink-0 rounded-[14px] bg-gradient-to-br from-blue-500 via-violet-500 to-pink-500 p-[1.5px] shadow-lg shadow-violet-900/40">
                      <div className="h-full w-full overflow-hidden rounded-[12.5px] bg-[#080914]">
                        {!logoFailed ? (
                          <img
                            src={LOGO_SRC}
                            alt={`${config.appName} logo`}
                            referrerPolicy="no-referrer"
                            onError={() => setLogoFailed(true)}
                            className="h-full w-full scale-[1.15] object-cover"
                          />
                        ) : (
                          <div className="flex h-full w-full items-center justify-center font-display text-lg font-extrabold text-white">
                            ∞
                          </div>
                        )}
                      </div>
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1">
                        <h2 className="truncate font-display text-[25px] font-extrabold leading-none tracking-[-0.03em] text-zinc-950 dark:text-white">
                          {config.appName.trim() || 'OmniX'}
                        </h2>
                        <span className="text-[12px] text-amber-400 -mt-2.5" aria-hidden="true">♛</span>
                      </div>
                      <p className="mt-1 truncate text-[10.5px] font-medium tracking-wide text-zinc-600 dark:text-violet-200/85">
                        {activeTab.isIncognito ? 'Private session · Zero trace' : 'Superfast · Private · Ad-Free'}
                      </p>
                    </div>
                    <div className="flex shrink-0 items-center gap-0.5 rounded-full border border-zinc-900/10 bg-white/80 px-1.5 py-1 backdrop-blur-md dark:border-violet-500/40 dark:bg-[#121226]/70">
                      <button
                        type="button"
                        onClick={onToggleTheme}
                        aria-label="Toggle dark or light theme"
                        className="flex h-7 w-7 items-center justify-center rounded-full text-zinc-700 transition-colors hover:bg-black/5 dark:text-violet-100 dark:hover:bg-white/10"
                      >
                        {isDark ? <Moon className="h-3.5 w-3.5" /> : <Sun className="h-3.5 w-3.5" />}
                      </button>
                      <span className="h-3.5 w-px bg-zinc-900/15 dark:bg-white/25" />
                      <button
                        type="button"
                        onClick={() => setSheet('settings')}
                        aria-label="Browser settings"
                        className="flex h-7 w-7 items-center justify-center rounded-full text-zinc-700 transition-colors hover:bg-black/5 dark:text-violet-100 dark:hover:bg-white/10"
                      >
                        <Settings className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                )}

                {/* Real Working Neon Gradient Search Bar */}
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    const q = addressDraft.trim();
                    if (!q) {
                      addressInputRef.current?.focus();
                      return;
                    }
                    onNavigate(q);
                  }}
                  className="rounded-full bg-gradient-to-r from-pink-400 via-violet-500 to-sky-400 p-[1.5px] shadow-lg shadow-violet-950/40"
                >
                  <div className="flex h-11 w-full items-center gap-2 rounded-full bg-white/95 pl-3.5 pr-1.5 dark:bg-[#0C0D1C]/95">
                    <Search className="h-4 w-4 shrink-0 text-violet-600 dark:text-white" />
                    <input
                      type="text"
                      value={addressDraft}
                      onChange={(e) => setAddressDraft(e.target.value)}
                      placeholder={`Search ${SEARCH_ENGINES[config.searchEngine].name} or enter URL…`}
                      className="min-w-0 flex-1 bg-transparent text-[12.5px] text-zinc-900 outline-none placeholder:text-zinc-500 dark:text-white dark:placeholder:text-zinc-300"
                    />
                    <button
                      type="submit"
                      className="flex shrink-0 items-center gap-1 rounded-full bg-gradient-to-r from-fuchsia-500 to-indigo-500 px-3.5 py-1.5 text-[11px] font-bold text-white shadow-md shadow-fuchsia-950/40 transition-transform active:scale-95"
                    >
                      <Rocket className="h-3 w-3" />
                      <span>GO</span>
                    </button>
                  </div>
                </form>

                {/* Home Screen Content — Cosmic Neon Launcher (DEFAULT: simple) */}
                {homeTemplate !== 'accounts' ? (() => {
                  const slides = [
                    {
                      tagL: 'Hot',
                      tagR: 'Top Pick',
                      brand: 'YouTube',
                      titleA: 'Watch ',
                      titleB: 'Videos',
                      desc: 'Your favorite content anytime, anywhere.',
                      cta: 'Open YouTube',
                      bg: heroYoutubeImg,
                      onClick: () => onNavigate('https://www.youtube.com'),
                    },
                    {
                      tagL: 'Live',
                      tagR: 'Ad-Free',
                      brand: 'YT Music',
                      titleA: 'Play ',
                      titleB: 'Music',
                      desc: 'Stream songs smoothly with screen off.',
                      cta: 'Play Music',
                      bg: ytMusicCardImg,
                      onClick: () => onNavigate('https://music.youtube.com'),
                    },
                    {
                      tagL: 'Fast',
                      tagR: 'HD',
                      brand: 'Media Saver',
                      titleA: 'Save ',
                      titleB: 'Media',
                      desc: 'Download Reels, Shorts & 1000+ sites.',
                      cta: 'Open Saver',
                      bg: mediaSaverCardImg,
                      onClick: () => onNavigate('https://www.youtube.com'),
                    },
                    {
                      tagL: 'New',
                      tagR: '1080p',
                      brand: 'InstaStory',
                      titleA: 'Create ',
                      titleB: 'Stories',
                      desc: 'Mix photos, add music & export HD.',
                      cta: 'Create Story',
                      bg: heroYoutubeImg,
                      onClick: () => setStoryOpen(true),
                    },
                  ];
                  const activeSlide = slides[heroSlideIdx % slides.length];

                  return (
                    <div className="space-y-3">
                      {/* Featured Hero Carousel Banner */}
                      <div
                        onClick={activeSlide.onClick}
                        className="relative h-[142px] w-full cursor-pointer overflow-hidden rounded-[22px] border border-pink-400/40 bg-[#180A24] shadow-xl shadow-fuchsia-950/35"
                      >
                        <img
                          src={activeSlide.bg}
                          alt={activeSlide.brand}
                          className="absolute inset-0 h-full w-full object-cover"
                        />
                        <div className="absolute inset-0 bg-gradient-to-r from-transparent via-[#0B071E]/55 to-[#09081D]/85" />
                        <span className="absolute left-3 top-2.5 rounded-full bg-red-500/90 px-2.5 py-0.5 text-[9.5px] font-bold text-white shadow">
                          {activeSlide.tagL}
                        </span>
                        <span className="absolute right-3 top-2.5 rounded-full border border-white/25 bg-violet-700/75 px-2.5 py-0.5 text-[9.5px] font-bold text-white backdrop-blur-md">
                          {activeSlide.tagR}
                        </span>
                        <div className="absolute bottom-3 right-3.5 top-8 flex max-w-[190px] flex-col items-end justify-center text-right">
                          <span className="text-[12px] font-bold text-white">{activeSlide.brand}</span>
                          <h3 className="font-display text-[19px] font-extrabold leading-tight text-white">
                            {activeSlide.titleA}
                            <span className="text-pink-300">{activeSlide.titleB}</span>
                          </h3>
                          <p className="mt-0.5 text-[10px] leading-snug text-zinc-200">{activeSlide.desc}</p>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              activeSlide.onClick();
                            }}
                            className="mt-2 inline-flex items-center gap-1.5 rounded-full bg-white px-3.5 py-1 text-[10.5px] font-bold text-[#181028] shadow-md transition-transform active:scale-95"
                          >
                            <Play className="h-3 w-3 fill-current" />
                            <span>{activeSlide.cta}</span>
                          </button>
                        </div>
                        <div
                          className="absolute bottom-2.5 left-3.5 flex items-center gap-1.5"
                          onClick={(e) => e.stopPropagation()}
                        >
                          {slides.map((s, idx) => (
                            <button
                              key={s.brand}
                              type="button"
                              aria-label={`Show ${s.brand}`}
                              onClick={() => setHeroSlideIdx(idx)}
                              className={`h-1.5 rounded-full transition-all ${
                                idx === heroSlideIdx % slides.length ? 'w-4 bg-white' : 'w-1.5 bg-white/45'
                              }`}
                            />
                          ))}
                        </div>
                      </div>

                      {/* Flagship Duo Art Cards */}
                      <div className="grid grid-cols-2 gap-2.5">
                        <button
                          type="button"
                          onClick={() => onNavigate('https://music.youtube.com')}
                          className="relative flex h-[98px] flex-col justify-between overflow-hidden rounded-[20px] border border-pink-400/50 bg-[#181028] p-3 text-left shadow-lg shadow-fuchsia-950/35 transition-transform active:scale-[0.97]"
                        >
                          <img src={ytMusicCardImg} alt="YT Music" className="absolute inset-0 h-full w-full object-cover" />
                          <div className="absolute inset-0 bg-gradient-to-r from-[#0A0618]/60 via-transparent to-transparent" />
                          <div className="relative flex items-center gap-2">
                            <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-white text-fuchsia-600 shadow">
                              <Music2 className="h-4 w-4" />
                            </span>
                            <div className="min-w-0">
                              <div className="truncate font-display text-[13px] font-bold leading-tight text-white">YT Music</div>
                              <div className="truncate text-[9.5px] text-zinc-200">Background audio</div>
                            </div>
                          </div>
                          <span className="relative inline-flex w-fit items-center gap-1 rounded-full border border-white/30 bg-[#090A1A]/50 px-2.5 py-0.5 text-[9.5px] font-bold text-white backdrop-blur-sm">
                            Play Now <Play className="h-2.5 w-2.5 fill-current" />
                          </span>
                        </button>

                        <button
                          type="button"
                          onClick={() => onNavigate('https://www.youtube.com')}
                          className="relative flex h-[98px] flex-col justify-between overflow-hidden rounded-[20px] border border-sky-400/50 bg-[#0A1328] p-3 text-left shadow-lg shadow-blue-950/35 transition-transform active:scale-[0.97]"
                        >
                          <img src={mediaSaverCardImg} alt="Media Saver" className="absolute inset-0 h-full w-full object-cover" />
                          <div className="absolute inset-0 bg-gradient-to-r from-[#061124]/60 via-transparent to-transparent" />
                          <div className="relative flex items-center gap-2">
                            <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-orange-500 text-white shadow">
                              <Download className="h-4 w-4" />
                            </span>
                            <div className="min-w-0">
                              <div className="truncate font-display text-[13px] font-bold leading-tight text-white">Media Saver</div>
                              <div className="truncate text-[9.5px] text-zinc-200">Download & Save</div>
                            </div>
                          </div>
                          <span className="relative inline-flex w-fit items-center gap-1 rounded-full border border-white/30 bg-[#090A1A]/50 px-2.5 py-0.5 text-[9.5px] font-bold text-white backdrop-blur-sm">
                            Download <ArrowDown className="h-2.5 w-2.5" />
                          </span>
                        </button>
                      </div>

                      {/* Quick Apps (4 Fixed Top + 4 Recent Bottom) + Glowing Apps Store Card */}
                      <div className="grid grid-cols-[minmax(0,1fr)_104px] items-stretch gap-2">
                        {/* Left: Quick Apps Glass Container */}
                        <div className="relative flex flex-col justify-between overflow-hidden rounded-[22px] border border-cyan-400/50 bg-white/88 p-2.5 shadow-[0_0_24px_-10px_rgba(56,189,248,0.55)] backdrop-blur-xl dark:border-cyan-400/45 dark:bg-[#0B0C22]/78">
                          <div className="pointer-events-none absolute -left-8 -top-8 h-24 w-24 rounded-full bg-blue-500/20 blur-2xl" />
                          <div className="relative mb-2.5 flex items-center gap-1.5 px-0.5 font-display text-[13px] font-bold text-zinc-900 dark:text-white">
                            <Zap className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                            <span>Quick Apps</span>
                          </div>
                          <div className="relative grid grid-cols-4 gap-x-1.5 gap-y-2.5">
                            {(() => {
                              const quickCatalog: Record<string, { id: string; label: string; onClick: () => void; node: React.ReactNode }> = {
                                story: {
                                  id: 'story',
                                  label: 'InstaStory',
                                  onClick: () => setStoryOpen(true),
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#FF7A18] via-[#FF2A85] to-[#D916D9] text-white shadow-md shadow-pink-950/45">
                                      <ImageIcon className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                ludo: {
                                  id: 'ludo',
                                  label: 'Ludo',
                                  onClick: () => openHubApp('ludo'),
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#FF5E1A] to-[#FF9F0A] text-[22px] text-white shadow-md shadow-orange-950/45">
                                      🎲
                                    </div>
                                  ),
                                },
                                p2p: {
                                  id: 'p2p',
                                  label: 'P2P',
                                  onClick: () => onNavigate('https://p2pchat-lake.vercel.app/'),
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#2563EB] to-[#3B82F6] text-white shadow-md shadow-blue-950/45">
                                      <MessageCircle className="h-5 w-5 fill-white/95" />
                                    </div>
                                  ),
                                },
                                kids: {
                                  id: 'kids',
                                  label: 'Kids',
                                  onClick: () => openHubApp('kids'),
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#22C55E] to-[#16A34A] text-[22px] text-white shadow-md shadow-emerald-950/45">
                                      👶
                                    </div>
                                  ),
                                },
                                youtube: {
                                  id: 'youtube',
                                  label: 'YouTube',
                                  onClick: () => { recordQuickApp('youtube'); onNavigate('https://m.youtube.com'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] border border-black/5 bg-white shadow-md">
                                      <span className="flex h-6 w-8 items-center justify-center rounded-[7px] bg-[#FF0000] text-white">
                                        <Play className="h-3.5 w-3.5 fill-white" />
                                      </span>
                                    </div>
                                  ),
                                },
                                chrome: {
                                  id: 'chrome',
                                  label: 'Chrome',
                                  onClick: () => { recordQuickApp('chrome'); onNavigate('https://www.google.com'); },
                                  node: (
                                    <SiteIcon
                                      name="Chrome"
                                      url="https://www.google.com"
                                      fallbackColor="#4285F4"
                                      className="h-[44px] w-[44px] rounded-[14px] border border-black/10 bg-white shadow-md"
                                    />
                                  ),
                                },
                                gallery: {
                                  id: 'gallery',
                                  label: 'Gallery',
                                  onClick: () => { recordQuickApp('gallery'); setStoryOpen(true); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#A855F7] to-[#6366F1] text-white shadow-md shadow-purple-950/45">
                                      <ImageIcon className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                whatsapp: {
                                  id: 'whatsapp',
                                  label: 'WhatsApp',
                                  onClick: () => { recordQuickApp('whatsapp'); onNavigate('https://web.whatsapp.com'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-[#25D366] to-[#16A34A] text-white shadow-md shadow-green-950/45">
                                      <MessageCircle className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                exam: {
                                  id: 'exam',
                                  label: 'Exam',
                                  onClick: () => { recordQuickApp('exam'); onNavigate('https://www.google.com'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-emerald-400 to-teal-600 text-white shadow-md">
                                      <FileCheck2 className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                google: {
                                  id: 'google',
                                  label: 'Google',
                                  onClick: () => { recordQuickApp('google'); onNavigate('https://www.google.com'); },
                                  node: (
                                    <SiteIcon
                                      name="Google"
                                      url="https://www.google.com"
                                      fallbackColor="#4285F4"
                                      className="h-[44px] w-[44px] rounded-[14px] border border-black/10 bg-white shadow-md"
                                    />
                                  ),
                                },
                                translate: {
                                  id: 'translate',
                                  label: 'Translate',
                                  onClick: () => { recordQuickApp('translate'); onNavigate('https://translate.google.com'); },
                                  node: (
                                    <SiteIcon
                                      name="Translate"
                                      url="https://translate.google.com"
                                      fallbackColor="#2563EB"
                                      className="h-[44px] w-[44px] rounded-[14px] border border-black/10 shadow-md"
                                    />
                                  ),
                                },
                                privacy: {
                                  id: 'privacy',
                                  label: 'Privacy',
                                  onClick: () => { recordQuickApp('privacy'); onToggleAdBlock(); },
                                  node: (
                                    <div className={`flex h-[44px] w-[44px] items-center justify-center rounded-[14px] text-white shadow-md ${
                                      config.adBlockEnabled
                                        ? 'bg-gradient-to-br from-green-400 to-emerald-700'
                                        : 'bg-gradient-to-br from-slate-500 to-slate-700'
                                    }`}>
                                      <ShieldCheck className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                themes: {
                                  id: 'themes',
                                  label: 'Themes',
                                  onClick: () => { recordQuickApp('themes'); setSheet('wallpapers'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-fuchsia-500 to-violet-700 text-white shadow-md">
                                      <Palette className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                settings: {
                                  id: 'settings',
                                  label: 'Settings',
                                  onClick: () => { recordQuickApp('settings'); setSheet('settings'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-slate-500 to-slate-700 text-white shadow-md">
                                      <Settings className="h-5 w-5" />
                                    </div>
                                  ),
                                },
                                applock: {
                                  id: 'applock',
                                  label: 'App Lock',
                                  onClick: () => { recordQuickApp('applock'); openHubApp('applock'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-emerald-500 to-cyan-600 text-[20px] text-white shadow-md">
                                      🛡️
                                    </div>
                                  ),
                                },
                                painting: {
                                  id: 'painting',
                                  label: 'Painting',
                                  onClick: () => { recordQuickApp('painting'); openHubApp('painting'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-pink-500 to-orange-500 text-[21px] text-white shadow-md">
                                      🎨
                                    </div>
                                  ),
                                },
                                carrom: {
                                  id: 'carrom',
                                  label: 'Carrom',
                                  onClick: () => { recordQuickApp('carrom'); openHubApp('carrom'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-amber-600 to-amber-900 text-[20px] text-white shadow-md">
                                      🎯
                                    </div>
                                  ),
                                },
                                snakes: {
                                  id: 'snakes',
                                  label: 'Snakes',
                                  onClick: () => { recordQuickApp('snakes'); openHubApp('snakes'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-emerald-500 to-yellow-500 text-[20px] text-white shadow-md">
                                      🐍
                                    </div>
                                  ),
                                },
                                cyberdrift: {
                                  id: 'cyberdrift',
                                  label: 'Drift',
                                  onClick: () => { recordQuickApp('cyberdrift'); openHubApp('cyberdrift'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-cyan-500 to-pink-500 text-[20px] text-white shadow-md">
                                      🏎️
                                    </div>
                                  ),
                                },
                                coin: {
                                  id: 'coin',
                                  label: 'Coin',
                                  onClick: () => { recordQuickApp('coin'); openHubApp('coin'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-amber-400 to-amber-700 text-[20px] text-white shadow-md">
                                      🪙
                                    </div>
                                  ),
                                },
                                ytmusic: {
                                  id: 'ytmusic',
                                  label: 'YT Music',
                                  onClick: () => { recordQuickApp('ytmusic'); onNavigate('https://music.youtube.com'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-red-600 to-red-950 text-[20px] text-white shadow-md">
                                      🎵
                                    </div>
                                  ),
                                },
                                saver: {
                                  id: 'saver',
                                  label: 'Saver',
                                  onClick: () => { recordQuickApp('saver'); onNavigate('https://www.youtube.com'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-sky-500 to-blue-700 text-[20px] text-white shadow-md">
                                      ⬇️
                                    </div>
                                  ),
                                },
                                notes: {
                                  id: 'notes',
                                  label: 'Notes',
                                  onClick: () => { recordQuickApp('notes'); openHubApp('notes'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-yellow-400 to-amber-700 text-[20px] text-white shadow-md">
                                      📒
                                    </div>
                                  ),
                                },
                                calc: {
                                  id: 'calc',
                                  label: 'Calc',
                                  onClick: () => { recordQuickApp('calc'); openHubApp('calc'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-indigo-500 to-indigo-950 text-[20px] text-white shadow-md">
                                      🧮
                                    </div>
                                  ),
                                },
                                github: {
                                  id: 'github',
                                  label: 'GitHub',
                                  onClick: () => { recordQuickApp('github'); openHubApp('github'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-indigo-500 to-zinc-900 text-[20px] text-white shadow-md">
                                      🐙
                                    </div>
                                  ),
                                },
                                vedit: {
                                  id: 'vedit',
                                  label: 'Editor',
                                  onClick: () => { recordQuickApp('vedit'); openHubApp('vedit'); },
                                  node: (
                                    <div className="flex h-[44px] w-[44px] items-center justify-center rounded-[14px] bg-gradient-to-br from-violet-600 to-cyan-500 text-[20px] text-white shadow-md">
                                      🎬
                                    </div>
                                  ),
                                },
                              };
                              // Row 1: 4 ALWAYS-FIXED apps | Row 2: 4 DYNAMIC RECENT apps
                              const fixedTop = ['story', 'ludo', 'p2p', 'kids'];
                              const recentDefaults = ['youtube', 'chrome', 'gallery', 'whatsapp'];
                              const recentBottom: string[] = [];
                              for (const id of recentQuickApps) {
                                if (quickCatalog[id] && !fixedTop.includes(id) && !recentBottom.includes(id)) {
                                  recentBottom.push(id);
                                }
                                if (recentBottom.length >= 4) break;
                              }
                              for (const id of recentDefaults) {
                                if (recentBottom.length >= 4) break;
                                if (!recentBottom.includes(id)) recentBottom.push(id);
                              }
                              return [...fixedTop, ...recentBottom].map((id) => quickCatalog[id]);
                            })().map((item) => (
                              <button
                                key={item.id}
                                type="button"
                                onClick={item.onClick}
                                className="group flex flex-col items-center gap-1 transition-transform active:scale-95"
                              >
                                <div className="transition-transform duration-150 group-hover:-translate-y-0.5">
                                  {item.node}
                                </div>
                                <span className="w-full truncate text-center text-[9.5px] font-semibold tracking-tight text-zinc-800 dark:text-zinc-100">
                                  {item.label}
                                </span>
                              </button>
                            ))}
                          </div>
                        </div>

                        {/* Right: Vertical Glowing Apps Store Card */}
                        <button
                          type="button"
                          onClick={() => openHubApp('')}
                          className="group relative flex flex-col items-center justify-between overflow-hidden rounded-[22px] border border-fuchsia-400/55 bg-gradient-to-b from-[#2A0E5E] via-[#1B0B47] to-[#120A38] px-2 py-3 text-center shadow-[0_0_26px_-8px_rgba(192,38,211,0.65)] transition-transform active:scale-[0.96]"
                        >
                          <div className="pointer-events-none absolute -right-6 top-6 h-20 w-20 rounded-full bg-fuchsia-500/35 blur-xl" />
                          <div className="pointer-events-none absolute -left-6 bottom-6 h-20 w-20 rounded-full bg-cyan-400/25 blur-xl" />
                          <div className="relative mt-2 flex h-[54px] w-[54px] items-center justify-center rounded-[18px] bg-gradient-to-br from-fuchsia-400 via-pink-500 to-cyan-400 p-[2px] shadow-[0_8px_22px_-4px_rgba(217,70,239,0.75)] transition-transform duration-200 group-hover:scale-105">
                            <div className="flex h-full w-full items-center justify-center rounded-[16px] bg-gradient-to-br from-white/95 via-fuchsia-100 to-cyan-100 text-[#6D28D9]">
                              <ShoppingBag className="h-7 w-7 stroke-[2.2]" />
                            </div>
                          </div>
                          <div className="relative my-1">
                            <div className="font-display text-[13px] font-extrabold leading-tight text-white">
                              Apps Store
                            </div>
                            <div className="mt-0.5 text-[9px] font-medium leading-tight text-violet-200/85">
                              Explore more apps
                            </div>
                          </div>
                          <span className="relative inline-flex w-full items-center justify-center gap-0.5 rounded-full bg-gradient-to-r from-[#8B5CF6] to-[#D946EF] px-2 py-1 text-[9.5px] font-bold text-white shadow-[0_4px_12px_rgba(168,85,247,0.5)]">
                            Open Store →
                          </span>
                        </button>
                      </div>
                    </div>
                  );
                })() : (
                  /* Accounts / Spaces Deck Template */
                  <div className="space-y-3 pt-0.5">
                    {accountGroups.length === 0 ? (
                      <div className="flex flex-col items-center justify-center rounded-[24px] border border-dashed border-zinc-300/90 bg-white/80 px-5 py-9 text-center backdrop-blur-md dark:border-white/15 dark:bg-[#10131C]/85">
                        <div
                          className="flex h-12 w-12 items-center justify-center rounded-[18px] text-white shadow-md"
                          style={accentBgStyle}
                        >
                          <Plus className="h-5 w-5" />
                        </div>
                        <h3 className="mt-3.5 font-display text-[15px] font-bold text-zinc-900 dark:text-white">
                          No Account Spaces yet
                        </h3>
                        <p className="mt-1 max-w-[230px] text-[11.5px] leading-relaxed text-zinc-500 dark:text-zinc-400">
                          Create isolated spaces for your accounts and pin only the apps you use.
                        </p>
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedManageGroupId('');
                            setShowNewGroupForm(true);
                            setConfirmClearAll(false);
                            setSheet('manageHome');
                          }}
                          style={accentBgStyle}
                          className="mt-4 inline-flex h-10 items-center gap-1.5 rounded-xl px-4 text-xs font-semibold text-white shadow-sm transition-transform active:scale-95"
                        >
                          <Plus className="h-3.5 w-3.5" />
                          <span>Create Account Space</span>
                        </button>
                        <button
                          type="button"
                          onClick={onRestoreDefaults}
                          className="mt-2.5 inline-flex items-center gap-1 text-[11px] font-medium text-zinc-500 hover:text-zinc-900 dark:text-zinc-400 dark:hover:text-white"
                        >
                          <RotateCcw className="h-3 w-3" />
                          <span>Restore default spaces</span>
                        </button>
                      </div>
                    ) : (
                      <>
                        {/* Compact Spaces Switcher Rail */}
                        <div className="no-scrollbar -mx-1 flex items-center gap-1.5 overflow-x-auto px-1 pb-2">
                          <button
                            type="button"
                            onClick={() => setSelectedSpaceFilter('all')}
                            className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2.5 py-1 text-[10.5px] font-semibold transition-all ${
                              selectedSpaceFilter === 'all'
                                ? 'bg-zinc-900 text-white shadow-sm dark:bg-zinc-100 dark:text-zinc-950'
                                : 'bg-white/90 text-zinc-700 ring-1 ring-zinc-900/10 hover:bg-white dark:bg-[#131720] dark:text-zinc-200 dark:ring-white/10'
                            }`}
                          >
                            <span>All</span>
                            <span
                              className={`font-mono text-[9px] tabular-nums ${
                                selectedSpaceFilter === 'all'
                                  ? 'opacity-75'
                                  : 'text-zinc-400 dark:text-zinc-500'
                              }`}
                            >
                              {tabs.length}
                            </span>
                          </button>
                          {accountGroups.map((grp, idx) => {
                            const selected = selectedSpaceFilter === grp.id;
                            const mono = grp.isOther ? '∞' : String(idx + 1).padStart(2, '0');
                            const tabCount = tabsForSpace(grp.id).length;
                            return (
                              <button
                                key={grp.id}
                                type="button"
                                onClick={() => setSelectedSpaceFilter(grp.id)}
                                style={
                                  selected
                                    ? { backgroundColor: grp.color, borderColor: grp.color }
                                    : undefined
                                }
                                className={`inline-flex shrink-0 items-center gap-1 rounded-full border px-2.5 py-1 text-[10.5px] transition-all ${
                                  selected
                                    ? 'font-bold text-white shadow-sm'
                                    : 'border-zinc-900/10 bg-white/90 font-medium text-zinc-700 hover:bg-white dark:border-white/10 dark:bg-[#131720] dark:text-zinc-200'
                                }`}
                              >
                                <span
                                  style={selected ? undefined : { color: grp.color }}
                                  className={`font-mono text-[9.5px] font-bold ${
                                    selected ? 'opacity-85' : ''
                                  }`}
                                >
                                  {mono}
                                </span>
                                <span>{grp.name}</span>
                                {tabCount > 0 && (
                                  <span
                                    className={`font-mono text-[9px] tabular-nums ${
                                      selected ? 'opacity-80' : 'text-zinc-400 dark:text-zinc-500'
                                    }`}
                                  >
                                    {tabCount}
                                  </span>
                                )}
                              </button>
                            );
                          })}
                        </div>

                        {homeEditMode && (
                          <div className="flex items-center justify-between rounded-xl bg-zinc-900/[0.04] px-3 py-1.5 text-[11px] font-medium text-zinc-600 dark:bg-white/[0.06] dark:text-zinc-300">
                            <span>Edit mode · Tap any app</span>
                            <button
                              type="button"
                              onClick={() => setHomeEditMode(false)}
                              style={accentStyle}
                              className="font-semibold"
                            >
                              Done
                            </button>
                          </div>
                        )}

                        {/* Compact Spaces Deck Cards (gradient wash + monogram + recessed tray + 5 exact zero-clip icons) */}
                        <div className="space-y-2.5">
                          {accountGroups
                            .filter(
                              (g) => selectedSpaceFilter === 'all' || g.id === selectedSpaceFilter
                            )
                            .map((group) => {
                              const origIdx = Math.max(
                                0,
                                accountGroups.findIndex((g) => g.id === group.id)
                              );
                              const mono = group.isOther
                                ? '∞'
                                : String(origIdx + 1).padStart(2, '0');
                              const otherGroup = accountGroups.find(
                                (g) => g.isOther || g.id === 'grp-other'
                              );
                              const groupSites = quickSites.filter((s) => {
                                if (s.groupId === group.id) return true;
                                if (!s.groupId && otherGroup && group.id === otherGroup.id)
                                  return true;
                                return false;
                              });
                              const groupTabCount = tabsForSpace(group.id).length;
                              const isSpotlight = selectedSpaceFilter === group.id;

                              return (
                                <section
                                  key={group.id}
                                  style={{
                                    borderColor: `${group.color}40`,
                                    backgroundImage: `linear-gradient(135deg, ${group.color}24 0%, transparent 52%)`,
                                  }}
                                  className="overflow-hidden rounded-[18px] border bg-white/92 backdrop-blur-xl transition-all dark:bg-[#11151E]/95"
                                >
                                  {/* Compact Deck Header */}
                                  <div className="flex items-center justify-between gap-2 px-2.5 pb-1.5 pt-2">
                                    <button
                                      type="button"
                                      onClick={() =>
                                        setSelectedSpaceFilter((prev) =>
                                          prev === group.id ? 'all' : group.id
                                        )
                                      }
                                      className="flex min-w-0 flex-1 items-center gap-2 text-left transition-opacity active:opacity-75"
                                    >
                                      <span
                                        style={{ backgroundColor: group.color }}
                                        className="flex h-7 w-7 shrink-0 items-center justify-center rounded-[9px] font-mono text-[10.5px] font-bold text-white shadow-sm"
                                      >
                                        {mono}
                                      </span>
                                      <div className="min-w-0 flex-1">
                                        <div className="truncate font-display text-[13px] font-bold leading-tight tracking-tight text-zinc-900 dark:text-white">
                                          {group.name}
                                        </div>
                                        <div className="truncate text-[9.5px] leading-tight text-zinc-500 dark:text-zinc-400">
                                          {groupSites.length} apps ·{' '}
                                          {group.isOther ? 'Shared web' : 'Isolated login'}
                                          {groupTabCount > 0
                                            ? ` · ${groupTabCount} ${groupTabCount === 1 ? 'tab' : 'tabs'}`
                                            : ''}
                                        </div>
                                      </div>
                                    </button>

                                    <div className="flex shrink-0 items-center gap-1.5">
                                      <button
                                        type="button"
                                        onClick={() => openAddSiteForGroup(group.id)}
                                        aria-label={`Add app to ${group.name}`}
                                        className="flex h-[26px] w-[26px] items-center justify-center rounded-[8px] bg-zinc-900/[0.06] text-zinc-600 transition-colors hover:bg-zinc-900/10 hover:text-zinc-900 dark:bg-white/[0.1] dark:text-zinc-200 dark:hover:bg-white/[0.16]"
                                      >
                                        <Plus className="h-3.5 w-3.5" />
                                      </button>
                                      <button
                                        type="button"
                                        onClick={() =>
                                          setSelectedSpaceFilter((prev) =>
                                            prev === group.id ? 'all' : group.id
                                          )
                                        }
                                        aria-label={isSpotlight ? 'Show all spaces' : `Open ${group.name}`}
                                        className="inline-flex h-[26px] items-center rounded-[8px] bg-zinc-900/[0.06] px-2 text-[10px] font-bold text-zinc-800 transition-colors hover:bg-zinc-900/10 dark:bg-white/[0.1] dark:text-zinc-100 dark:hover:bg-white/[0.16]"
                                      >
                                        {isSpotlight ? '‹ All' : 'Open ›'}
                                      </button>
                                    </div>
                                  </div>

                                  {/* Recessed App Tray (all 5 icons fit edge-to-edge with zero clipping) */}
                                  <div className="mx-1.5 mb-1.5 rounded-[13px] border border-zinc-900/[0.05] bg-zinc-900/[0.04] dark:border-white/[0.07] dark:bg-[#03060C]/45">
                                    <div
                                      className={
                                        isSpotlight
                                          ? 'grid grid-cols-4 gap-x-1 gap-y-2.5 px-1.5 py-2'
                                          : 'no-scrollbar flex flex-nowrap items-start overflow-x-auto px-1 py-1.5'
                                      }
                                    >
                                      {groupSites.map((site) => (
                                        <button
                                          key={site.id}
                                          type="button"
                                          onClick={() => {
                                            if (homeEditMode) {
                                              setSelectedManageGroupId(group.id);
                                              setEditingSiteId(site.id);
                                              setEditSiteName(site.name);
                                              setEditSiteUrl(site.url);
                                              setEditSiteGroupId(site.groupId || group.id);
                                              setSheet('manageHome');
                                            } else {
                                              onOpenQuickSite(site);
                                            }
                                          }}
                                          className={`group flex flex-col items-center gap-1 rounded-xl py-0.5 transition-transform active:scale-95 ${
                                            isSpotlight ? 'w-full min-w-0' : 'w-1/5 shrink-0'
                                          }`}
                                        >
                                          <div
                                            className={`rounded-[12px] transition-transform duration-150 group-hover:-translate-y-0.5 ${
                                              homeEditMode ? 'ring-2 ring-dashed' : ''
                                            }`}
                                            style={
                                              homeEditMode
                                                ? { ['--tw-ring-color' as string]: config.accentColor }
                                                : undefined
                                            }
                                          >
                                            <SiteIcon
                                              name={site.name}
                                              url={site.url}
                                              fallbackColor={site.accent}
                                              className="h-[40px] w-[40px] rounded-[12px]"
                                            />
                                          </div>
                                          <span className="w-full truncate px-0.5 text-center text-[9.5px] font-medium text-zinc-700 dark:text-zinc-300">
                                            {site.name}
                                          </span>
                                        </button>
                                      ))}

                                      <button
                                        type="button"
                                        onClick={() => openAddSiteForGroup(group.id)}
                                        aria-label={`Add app to ${group.name}`}
                                        className={`group flex flex-col items-center gap-1 rounded-xl py-0.5 transition-transform active:scale-95 ${
                                          isSpotlight ? 'w-full min-w-0' : 'w-1/5 shrink-0'
                                        }`}
                                      >
                                        <div
                                          style={{ borderColor: `${group.color}66` }}
                                          className="flex h-[40px] w-[40px] items-center justify-center rounded-[12px] border border-dashed text-zinc-400 transition-colors group-hover:text-zinc-700 dark:text-zinc-500 dark:group-hover:text-white"
                                        >
                                          <Plus className="h-3.5 w-3.5" />
                                        </div>
                                        <span className="w-full truncate text-center text-[9.5px] font-medium text-zinc-400 dark:text-zinc-500">
                                          Add
                                        </span>
                                      </button>
                                    </div>
                                  </div>
                                </section>
                              );
                            })}
                        </div>
                      </>
                    )}
                  </div>
                )}

                {/* Recent Activity / Bookmarks Strip */}
                {(bookmarks.length > 0 || history.length > 0) && (
                  <div className="space-y-2 pt-1">
                    <div className="px-1 text-[11px] font-semibold tracking-wide text-zinc-500 dark:text-zinc-400">
                      {bookmarks.length > 0 ? 'Pinned Bookmarks' : 'Recently Visited'}
                    </div>
                    <div className="overflow-hidden rounded-[20px] bg-white/90 ring-1 ring-zinc-900/[0.06] backdrop-blur-xl dark:bg-[#10141E]/90 dark:ring-white/[0.08]">
                      {(bookmarks.length > 0 ? bookmarks : history).slice(0, 2).map((item, idx) => (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => onNavigate(item.url)}
                          className={`flex min-h-[50px] w-full items-center justify-between gap-2.5 px-3 text-left transition-colors hover:bg-zinc-900/[0.03] dark:hover:bg-white/[0.05] ${
                            idx > 0 ? 'border-t border-zinc-900/[0.06] dark:border-white/[0.06]' : ''
                          }`}
                        >
                          <SiteIcon
                            name={item.title}
                            url={item.url}
                            fallbackColor={config.accentColor}
                            className="h-8 w-8 shrink-0 rounded-[11px] [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-sm"
                          />
                          <div className="min-w-0 flex-1 pr-1">
                            <div className="truncate text-xs font-semibold text-zinc-900 dark:text-white">
                              {item.title}
                            </div>
                            <div className="truncate font-mono text-[10px] text-zinc-500 dark:text-zinc-400">
                              {getDisplayHost(item.url)}
                            </div>
                          </div>
                          <ChevronRight className="h-4 w-4 shrink-0 text-zinc-400 dark:text-zinc-500" />
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>

              {/* Quiet Shield Summary */}
              <div className={`relative flex items-center justify-between border-t px-1 pt-2.5 text-[10.5px] font-medium ${
                hasWp
                  ? (isDark ? 'border-white/15 text-zinc-200/80' : 'border-zinc-900/10 text-zinc-700')
                  : 'border-zinc-200 text-zinc-500 dark:border-white/[0.07] dark:text-zinc-400'
              }`}>
                <span>Shield {config.adBlockEnabled ? 'ON' : 'OFF'}</span>
                <span aria-hidden="true">·</span>
                <span>Pop-up {config.popupBlockEnabled ? 'ON' : 'OFF'}</span>
                <span aria-hidden="true">·</span>
                <span>BG Audio {config.backgroundPlayEnabled ? 'ON' : 'OFF'}</span>
              </div>
            </div>
          ) : (
            /* Immersive Active Page View (Honest Android WebView Preview) */
            <div className="space-y-4 pt-1">
              <div className="flex items-center justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  <div className="flex min-w-0 items-center gap-1.5 text-xs text-zinc-500 dark:text-zinc-400">
                    <Globe className="h-3.5 w-3.5 shrink-0" />
                    <span className="truncate font-mono">{getDisplayHost(activeTab.url)}</span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onToggleBookmark(activeTab.title, activeTab.url)}
                  aria-label={isCurrentBookmarked ? 'Remove bookmark' : 'Save bookmark'}
                  className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-zinc-200/80 text-zinc-700 transition-colors hover:bg-zinc-200 dark:bg-white/[0.08] dark:text-zinc-200"
                >
                  <Star
                    className="h-4 w-4"
                    style={isCurrentBookmarked ? { color: config.accentColor, fill: config.accentColor } : undefined}
                  />
                </button>
              </div>

              {activeTab.openedFromTabTitle && (
                <div className="text-[11px] text-zinc-500 dark:text-zinc-400">
                  Opened in a new internal tab from{' '}
                  <span className="font-medium text-zinc-800 dark:text-zinc-200">
                    {activeTab.openedFromTabTitle}
                  </span>
                </div>
              )}

              <div className="rounded-3xl border border-zinc-200 bg-white p-5 dark:border-white/[0.08] dark:bg-[#101218]">
                <div className="flex items-start justify-between gap-3">
                  <h3 className="font-display text-xl font-bold leading-snug text-zinc-950 dark:text-white break-words">
                    {activeTab.title}
                  </h3>
                  <SiteIcon
                    name={deriveTitleFromUrl(activeTab.url)}
                    url={activeTab.url}
                    fallbackColor={config.accentColor}
                    className="h-10 w-10 shrink-0 rounded-xl [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-base"
                  />
                </div>

                <p className="mt-3 text-xs leading-relaxed text-zinc-600 dark:text-zinc-400">
                  वेब प्रीव्यू में iframe सुरक्षा के कारण लाइव साइट सीधे नहीं खुलती, पर आपके{' '}
                  <strong className="font-semibold text-zinc-900 dark:text-zinc-100">
                    {config.appName} APK
                  </strong>{' '}
                  में यह पूरी स्क्रीन पर असली Android{' '}
                  <code className="font-mono text-[11px]">WebView</code> के अंदर खुलती है।
                </p>

                <div className="mt-4 flex flex-wrap gap-2">
                  <a
                    href={activeTab.url}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex h-10 items-center gap-1.5 rounded-full border border-zinc-300 px-4 text-xs font-medium text-zinc-800 transition-colors hover:bg-zinc-100 dark:border-white/[0.14] dark:text-zinc-100 dark:hover:bg-white/[0.08]"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    <span>Open externally</span>
                  </a>
                </div>
              </div>

              <div className="rounded-3xl border border-zinc-200 bg-white p-4 dark:border-white/[0.08] dark:bg-[#101218]">
                <h4 className="text-xs font-semibold text-zinc-800 dark:text-zinc-200">
                  Open links in new internal tab (no Chrome)
                </h4>
                <div className="mt-3 space-y-2">
                  {[
                    { label: 'Wikipedia Article', url: 'https://www.wikipedia.org/wiki/Web_browser' },
                    { label: 'GitHub Trending', url: 'https://github.com/trending' },
                    { label: 'YouTube Music', url: 'https://music.youtube.com' },
                  ].map((link) => (
                    <button
                      key={link.url}
                      type="button"
                      onClick={() => onCreateTab(link.url, activeTab.isIncognito, activeTab.title)}
                      className="flex min-h-[46px] w-full items-center justify-between rounded-2xl bg-zinc-50 px-3.5 text-left transition-colors hover:bg-zinc-100 dark:bg-white/[0.05] dark:hover:bg-white/[0.09]"
                    >
                      <div className="min-w-0">
                        <div className="truncate text-xs font-medium text-zinc-900 dark:text-zinc-100">
                          {link.label}
                        </div>
                        <div className="truncate font-mono text-[10.5px] text-zinc-500 dark:text-zinc-400">
                          Opens in new {config.appName} tab
                        </div>
                      </div>
                      <ChevronRight className="h-4 w-4 shrink-0 text-zinc-400" />
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Full-Screen Android Recent-Apps Style Horizontal Tab Carousel */}
        {sheet === 'tabs' && (
          <div className="absolute inset-0 z-30 flex flex-col justify-between bg-[#050507]/92 pb-4 pt-2 backdrop-blur-2xl">
            {/* Account Space Filter Rail inside Recents */}
            <div className="no-scrollbar flex shrink-0 items-center gap-1.5 overflow-x-auto px-3 pb-1.5 pt-1">
              <button
                type="button"
                onClick={() => setSelectedSpaceFilter('all')}
                className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2.5 py-1 text-[10.5px] font-semibold transition-all ${
                  selectedSpaceFilter === 'all'
                    ? 'bg-zinc-100 text-zinc-950'
                    : 'border border-[#2A3244] bg-[#1C2230] text-slate-300'
                }`}
              >
                <span>All</span>
                <span className="font-mono text-[9.5px] opacity-75">{tabs.length}</span>
              </button>
              {accountGroups.map((grp) => {
                const selected = selectedSpaceFilter === grp.id;
                const count = tabsForSpace(grp.id).length;
                return (
                  <button
                    key={grp.id}
                    type="button"
                    onClick={() => setSelectedSpaceFilter(grp.id)}
                    style={
                      selected ? { backgroundColor: grp.color, borderColor: grp.color } : undefined
                    }
                    className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10.5px] transition-all ${
                      selected
                        ? 'font-bold text-white'
                        : 'border-[#2A3244] bg-[#1C2230] font-medium text-slate-300'
                    }`}
                  >
                    {!selected && (
                      <span
                        style={{ backgroundColor: grp.color }}
                        className="h-1.5 w-1.5 rounded-full"
                      />
                    )}
                    <span>{grp.isOther ? 'Other' : grp.name}</span>
                    {count > 0 && <span className="font-mono text-[9.5px] opacity-80">{count}</span>}
                  </button>
                );
              })}
            </div>

            <div
              ref={carouselRef}
              onScroll={handleCarouselScroll}
              className="no-scrollbar flex flex-1 snap-x snap-mandatory items-center gap-4 overflow-x-auto px-9 py-1"
            >
              {visibleTabs.length === 0 && (
                <div className="mx-auto flex w-[250px] flex-col items-center justify-center rounded-2xl border border-dashed border-white/15 bg-white/[0.03] px-5 py-8 text-center">
                  <div className="text-sm font-semibold text-white">
                    No open tabs in {activeSpaceGroup?.name || 'this space'}
                  </div>
                  <p className="mt-1 text-[11px] text-slate-400">
                    Tap + New below to start an isolated tab here.
                  </p>
                </div>
              )}
              {visibleTabs.map((tab) => {
                const isActive = tab.id === activeTab.id;
                const isDraggingThis = dragTabId === tab.id;
                const isClosingThis = closingTabId === tab.id;
                const isSeparateProfile = !tab.isIncognito && Boolean(tab.profileId && tab.profileId !== 'default');
                const badgeColor = tab.isIncognito
                  ? '#7C3AED'
                  : isSeparateProfile
                    ? getProfileColor(tab.profileId)
                    : config.accentColor;
                const host = tab.url ? getDisplayHost(tab.url) : 'Speed Dial Home';
                const dragProgress = isDraggingThis ? Math.min(1, Math.max(0, -dragOffsetY / 240)) : 0;
                const cardOpacity = isClosingThis
                  ? 0
                  : isDraggingThis
                    ? Math.max(0.25, 1 - dragProgress * 0.72)
                    : isActive
                      ? 1
                      : 0.85;
                const cardScale = isClosingThis
                  ? 0.9
                  : isDraggingThis
                    ? 1 - dragProgress * 0.06
                    : isActive
                      ? 1
                      : 0.93;

                return (
                  <div
                    key={tab.id}
                    data-tab-card={tab.id}
                    onPointerDown={(e) => handleCardPointerDown(e, tab.id)}
                    onPointerMove={(e) => handleCardPointerMove(e, tab.id)}
                    onPointerUp={() => handleCardPointerUp(tab.id)}
                    onPointerCancel={handleCardPointerCancel}
                    style={{
                      transform: `translateY(${isDraggingThis || isClosingThis ? dragOffsetY : 0}px) scale(${cardScale})`,
                      opacity: cardOpacity,
                      transition: isDraggingThis && !isClosingThis ? 'none' : 'transform 190ms ease, opacity 190ms ease',
                    }}
                    className="flex h-full max-h-[540px] w-[278px] shrink-0 snap-center touch-pan-x flex-col select-none"
                  >
                    <div className="mb-2.5 flex items-center gap-2.5 px-1">
                      {tab.isIncognito ? (
                        <span
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-bold text-white shadow-sm"
                          style={{ backgroundColor: badgeColor }}
                        >
                          <EyeOff className="h-3.5 w-3.5" />
                        </span>
                      ) : tab.url ? (
                        <SiteIcon
                          name={tab.title}
                          url={tab.url}
                          fallbackColor={badgeColor}
                          className="h-7 w-7 shrink-0 rounded-lg [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                        />
                      ) : (
                        <span
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-bold text-white shadow-sm"
                          style={{ backgroundColor: badgeColor }}
                        >
                          {tab.title.trim().charAt(0).toUpperCase() || 'T'}
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          if (suppressCardClickRef.current) {
                            suppressCardClickRef.current = false;
                            return;
                          }
                          onSwitchTab(tab.id);
                          setSheet('none');
                        }}
                        className="min-w-0 flex-1 truncate text-left text-sm font-semibold text-white"
                      >
                        {tab.isIncognito
                          ? `Private · ${tab.title}`
                          : !tab.isIncognito && tab.profileId && tab.profileId !== 'default' && tab.profileLabel
                            ? `${tab.profileLabel} · ${tab.title}`
                            : tab.title}
                      </button>
                      <button
                        type="button"
                        onClick={() => onCloseTab(tab.id)}
                        aria-label={`Close ${tab.title}`}
                        className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-slate-300 transition-colors hover:bg-white/15 hover:text-white"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>

                    <button
                      type="button"
                      onClick={() => {
                        if (suppressCardClickRef.current) {
                          suppressCardClickRef.current = false;
                          return;
                        }
                        if (recentsLiveMode && tab.url) return;
                        onSwitchTab(tab.id);
                        setSheet('none');
                      }}
                      style={{
                        borderColor: isActive
                          ? badgeColor
                          : !tab.isIncognito && tab.profileId && tab.profileId !== 'default'
                            ? badgeColor
                            : 'rgba(148,163,184,0.28)',
                      }}
                      className="flex flex-1 flex-col overflow-hidden rounded-[24px] border-2 bg-[#131A26] text-left shadow-2xl shadow-black/50 transition-transform active:scale-[0.98]"
                    >
                      <div className="flex h-10 shrink-0 items-center gap-2 border-b border-slate-800 bg-[#0B0F17] px-3.5">
                        <Lock className="h-3 w-3 shrink-0 text-emerald-400" />
                        <span className="truncate font-mono text-[10.5px] text-slate-300">
                          {host}
                        </span>
                      </div>

                      {tab.url ? (
                        <div className="flex flex-1 flex-col justify-between p-4">
                          <div className="space-y-3">
                            <SiteIcon
                              name={deriveTitleFromUrl(tab.url)}
                              url={tab.url}
                              fallbackColor={badgeColor}
                              className="h-11 w-11 rounded-2xl [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-lg"
                            />
                            <div className="font-display text-lg font-bold leading-snug text-white line-clamp-2">
                              {tab.title}
                            </div>
                            <div className="space-y-2 pt-1">
                              <div className="h-2.5 w-full rounded bg-slate-800" />
                              <div className="h-2.5 w-5/6 rounded bg-slate-800" />
                              <div className="h-2.5 w-2/3 rounded bg-slate-800/80" />
                            </div>
                          </div>
                          <div className="space-y-2 border-t border-slate-800/90 pt-3">
                            <div className="h-14 w-full rounded-xl bg-[#1B2434]" />
                            <div className="flex items-center justify-between text-[10.5px] text-slate-400">
                              <span>
                                {recentsLiveMode ? 'Live card active · Scroll/type inside' : 'Tap to switch instantly'}
                              </span>
                              <span className="font-mono">
                                {tab.isDesktopMode ? 'Desktop' : 'Mobile'}
                              </span>
                            </div>
                          </div>
                        </div>
                      ) : (
                        <div className="flex flex-1 flex-col items-center justify-center p-5 text-center">
                          <div className="mb-3 h-12 w-12 overflow-hidden rounded-xl shadow-md">
                            {!logoFailed ? (
                              <img
                                src={LOGO_SRC}
                                alt=""
                                referrerPolicy="no-referrer"
                                className="h-full w-full scale-[1.2] object-cover"
                              />
                            ) : (
                              <div
                                className="flex h-full w-full items-center justify-center font-bold text-white"
                                style={{ backgroundColor: badgeColor }}
                              >
                                R
                              </div>
                            )}
                          </div>
                          <div className="font-display text-sm font-bold text-white">
                            {config.appName.trim() || 'OmniX'}
                          </div>
                          <div className="mt-1 text-[11px] text-slate-400">
                            {tab.isIncognito ? 'Private session' : `${quickSites.length} Speed Dial sites`}
                          </div>
                          <div className="mt-5 grid w-full grid-cols-4 gap-2">
                            {quickSites.slice(0, 8).map((s) => (
                              <SiteIcon
                                key={s.id}
                                name={s.name}
                                url={s.url}
                                fallbackColor={s.accent}
                                className="h-9 w-full rounded-xl [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                              />
                            ))}
                          </div>
                        </div>
                      )}
                    </button>
                  </div>
                );
              })}
            </div>

            {/* Synchronized Center-Scrub Mini-Screen Filmstrip (Compact so many tabs fit at once) */}
            <div className="flex flex-col items-center">
              <div
                ref={miniStripRef}
                onScroll={(e) => {
                  const strip = e.currentTarget;
                  const centerX = strip.scrollLeft + strip.clientWidth / 2;
                  const buttons = strip.querySelectorAll<HTMLButtonElement>('[data-mini-tab]');
                  let closestId: string | null = null;
                  let bestDist = Infinity;
                  buttons.forEach((btn) => {
                    const mid = btn.offsetLeft + btn.offsetWidth / 2;
                    const dist = Math.abs(mid - centerX);
                    if (dist < bestDist) {
                      bestDist = dist;
                      closestId = btn.dataset.miniTab || null;
                    }
                  });
                  if (closestId && closestId !== focusedTabId) {
                    setFocusedTabId(closestId);
                    const bigEl = carouselRef.current?.querySelector<HTMLElement>(
                      `[data-tab-card="${closestId}"]`
                    );
                    bigEl?.scrollIntoView({ behavior: 'auto', inline: 'center', block: 'nearest' });
                  }
                }}
                className="no-scrollbar w-full snap-x snap-mandatory overflow-x-auto px-[calc(50%-18px)] py-1.5"
              >
                <div className="flex w-max items-center gap-1.5">
                  {visibleTabs.map((tab) => {
                    const isFocused = tab.id === focusedTabId;
                    const isSeparateProfile = !tab.isIncognito && Boolean(tab.profileId && tab.profileId !== 'default');
                    const badgeColor = tab.isIncognito
                      ? '#7C3AED'
                      : isSeparateProfile
                        ? getProfileColor(tab.profileId)
                        : config.accentColor;

                    return (
                      <button
                        key={tab.id}
                        type="button"
                        data-mini-tab={tab.id}
                        onClick={() => handleMiniTabClick(tab.id)}
                        aria-label={`Jump to ${tab.title}`}
                        title={tab.title}
                        style={{
                          borderColor: isFocused ? badgeColor : 'rgba(148,163,184,0.3)',
                          boxShadow: isFocused ? `0 0 10px ${badgeColor}66` : undefined,
                        }}
                        className={`relative flex h-[52px] w-[36px] shrink-0 snap-center flex-col overflow-hidden rounded-[8px] border-2 bg-[#131A26] transition-all duration-150 ${
                          isFocused ? 'scale-110 opacity-100' : 'scale-90 opacity-55 hover:opacity-85'
                        }`}
                      >
                        <div className="h-1.5 w-full shrink-0 bg-[#0B0F17]" />
                        <div className="flex flex-1 flex-col items-center justify-center gap-0.5 p-0.5">
                          {tab.isIncognito ? (
                            <EyeOff className="h-3 w-3 text-violet-300" />
                          ) : tab.url ? (
                            <SiteIcon
                              name={deriveTitleFromUrl(tab.url)}
                              url={tab.url}
                              fallbackColor={badgeColor}
                              className="h-4 w-4 rounded [&>svg]:h-2.5 [&>svg]:w-2.5 [&>span]:text-[8px]"
                            />
                          ) : (
                            <div className="grid w-full grid-cols-2 gap-0.5 px-0.5">
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/70" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/50" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/50" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/70" />
                            </div>
                          )}
                          {tab.url && (
                            <div className="w-full space-y-0.5 px-0.5 pt-0.5">
                              <div className="h-[1.5px] w-full rounded bg-slate-700" />
                              <div className="h-[1.5px] w-2/3 rounded bg-slate-700/80" />
                            </div>
                          )}
                        </div>
                        {(tab.isIncognito || isSeparateProfile) && (
                          <span
                            aria-hidden="true"
                            style={{ backgroundColor: badgeColor }}
                            className="absolute right-0.5 top-0.5 h-1.5 w-1.5 rounded-full ring-1 ring-[#0B0F17]"
                          />
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
              <div
                aria-hidden="true"
                style={{ backgroundColor: config.accentColor }}
                className="mb-0.5 h-[3px] w-5 rounded-full opacity-85"
              />
            </div>

            <div className="flex items-center justify-between gap-2 px-3.5 pt-1">
              <label
                title="Live mode: interact directly inside cards without opening full-screen"
                className="flex h-10 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full border border-slate-700/80 bg-[#131A26] hover:border-sky-400/60"
              >
                <input
                  type="checkbox"
                  checked={recentsLiveMode}
                  onChange={(e) => setRecentsLiveMode(e.target.checked)}
                  className="h-4 w-4 cursor-pointer rounded accent-sky-500"
                />
              </label>

              <button
                type="button"
                onClick={() => {
                  onCreateTab(
                    '',
                    true,
                    undefined,
                    activeSpaceGroup?.profileId || 'default',
                    activeSpaceGroup && !activeSpaceGroup.isOther ? activeSpaceGroup.name : ''
                  );
                  setSheet('none');
                }}
                className="flex h-10 flex-1 items-center justify-center gap-1 rounded-full border border-violet-400/40 bg-violet-600/25 px-2 text-[11.5px] font-semibold text-violet-100 transition-colors hover:bg-violet-600/40"
              >
                <EyeOff className="h-3.5 w-3.5" />
                <span>Private</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  onCloseAllTabs(selectedSpaceFilter);
                  if (selectedSpaceFilter === 'all') setSheet('none');
                }}
                aria-label={activeSpaceGroup ? `Close ${activeSpaceGroup.name} tabs` : 'Close all tabs'}
                title={activeSpaceGroup ? `Close ${activeSpaceGroup.name} tabs` : 'Close all tabs'}
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full border border-white/25 bg-white/20 text-white shadow-xl backdrop-blur-md transition-transform hover:scale-105 hover:bg-white/30 active:scale-95"
              >
                <X className="h-5 w-5" />
              </button>

              <button
                type="button"
                onClick={() => {
                  onCreateTab(
                    '',
                    false,
                    undefined,
                    activeSpaceGroup?.profileId || 'default',
                    activeSpaceGroup && !activeSpaceGroup.isOther ? activeSpaceGroup.name : ''
                  );
                  setSheet('none');
                }}
                style={accentBgStyle}
                className="flex h-10 flex-1 items-center justify-center gap-1 rounded-full px-2 text-[11.5px] font-semibold text-white shadow-lg transition-transform hover:opacity-95 active:scale-95"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>New</span>
              </button>

              <button
                type="button"
                onClick={() => setSheet('none')}
                className="flex h-10 flex-1 items-center justify-center rounded-full border border-white/20 bg-slate-800/90 px-2 text-[11.5px] font-semibold text-white transition-colors hover:bg-slate-700"
              >
                Done
              </button>
            </div>
          </div>
        )}

        {/* In-Phone Bottom Sheets (Menu / Bookmarks / History / Add Site) */}
        {sheet !== 'none' && sheet !== 'tabs' && (
          <div className="absolute inset-0 z-20 flex flex-col justify-end bg-black/50 backdrop-blur-[2px]">
            <button
              type="button"
              aria-label="Close panel"
              className="w-full flex-1 cursor-default"
              onClick={() => setSheet('none')}
            />
            <div className="max-h-[78%] overflow-y-auto rounded-t-3xl border-t border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#131A26]">
              <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-300 dark:bg-slate-700" />

              {/* Minimal Site-Only Menu (Top-Left 3-Dot when website/app is open) */}
              {sheet === 'menu' && (
                <div className="space-y-2">
                  <div className="flex items-center justify-between px-1 pb-1">
                    <span className="truncate font-mono text-xs font-semibold text-slate-600 dark:text-slate-300">
                      {hasUrl ? getDisplayHost(activeTab.url) : config.appName}
                    </span>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Close
                    </button>
                  </div>

                  <div className="grid grid-cols-4 gap-2 pb-1">
                    <button
                      type="button"
                      disabled={!canGoBack}
                      onClick={() => {
                        onBack();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <ArrowLeft className="h-4 w-4" />
                      <span>Back</span>
                    </button>
                    <button
                      type="button"
                      disabled={!canGoForward}
                      onClick={() => {
                        onForward();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <ArrowRight className="h-4 w-4" />
                      <span>Forward</span>
                    </button>
                    <button
                      type="button"
                      disabled={!hasUrl}
                      onClick={() => {
                        onReload();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <RotateCw className="h-4 w-4" />
                      <span>Reload</span>
                    </button>
                    <button
                      type="button"
                      disabled={!hasUrl}
                      onClick={() => {
                        if (hasUrl) onToggleBookmark(activeTab.title, activeTab.url);
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <Star
                        className="h-4 w-4"
                        style={isCurrentBookmarked ? { color: config.accentColor, fill: config.accentColor } : undefined}
                      />
                      <span>{isCurrentBookmarked ? 'Saved' : 'Save'}</span>
                    </button>
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      onToggleDesktopTab();
                      setSheet('none');
                    }}
                    className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                  >
                    <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                      {activeTab.isDesktopMode ? (
                        <Smartphone className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      ) : (
                        <Monitor className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      )}
                      <span>{activeTab.isDesktopMode ? 'Switch to Mobile Site' : 'Desktop Site'}</span>
                    </span>
                    <span
                      className={`rounded-md px-2 py-0.5 text-[11px] font-semibold ${
                        activeTab.isDesktopMode
                          ? 'bg-emerald-500/15 text-emerald-500'
                          : 'bg-slate-200/80 text-slate-500 dark:bg-slate-800 dark:text-slate-400'
                      }`}
                    >
                      {activeTab.isDesktopMode ? 'ON' : 'OFF'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => setSheet('addSite')}
                    className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                  >
                    <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                      <Plus className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      <span>Add to Home Shortcut</span>
                    </span>
                  </button>

                  {hasUrl && (
                    <a
                      href={activeTab.url}
                      target="_blank"
                      rel="noreferrer"
                      onClick={() => setSheet('none')}
                      className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                    >
                      <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                        <ExternalLink className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                        <span>Open Externally</span>
                      </span>
                    </a>
                  )}
                </div>
              )}

              {/* Full Browser Settings Hub (Tiny Gear Icon on Home Screen) */}
              {sheet === 'settings' && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between px-1 pb-1.5">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      {config.appName.trim() || 'OmniX'} Settings
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Done
                    </button>
                  </div>

                  {[
                    {
                      icon: LayoutGrid,
                      label: 'Home Template',
                      meta: currentTemplateMeta.shortLabel,
                      action: () => setSheet('templates'),
                    },
                    {
                      icon: isDark ? Sun : Moon,
                      label: 'Theme Mode',
                      meta: isDark ? 'Dark' : 'Light',
                      action: () => onToggleTheme(),
                    },
                    {
                      icon: ImageIcon,
                      label: 'Background Wallpaper',
                      meta: activeWallpaper ? activeWallpaper.label : `${BUILT_IN_WALLPAPERS.length} HD`,
                      action: () => setSheet('wallpapers'),
                    },
                    {
                      icon: Settings,
                      label: 'Manage Spaces & Apps',
                      meta: `${accountGroups.length} tabs`,
                      action: () => {
                        setSelectedManageGroupId(accountGroups[0]?.id || '');
                        setShowNewGroupForm(accountGroups.length === 0);
                        setConfirmClearAll(false);
                        setEditingGroupId(null);
                        setEditingSiteId(null);
                        setSheet('manageHome');
                      },
                    },
                    {
                      icon: Plus,
                      label: 'New Tab',
                      meta: `${tabs.length} open`,
                      action: () => {
                        onCreateTab('', false);
                        setSheet('none');
                      },
                    },
                    {
                      icon: UserPlus,
                      label: 'New Separate Account Tab',
                      meta: 'Own cookies',
                      action: () => {
                        onCreateSeparateAccountTab();
                        setSheet('none');
                      },
                    },
                    {
                      icon: EyeOff,
                      label: 'New Private Tab',
                      meta: 'No history',
                      action: () => {
                        onCreateTab('', true);
                        setSheet('none');
                      },
                    },
                    {
                      icon: Bookmark,
                      label: 'Bookmarks',
                      meta: `${bookmarks.length} saved`,
                      action: () => setSheet('bookmarks'),
                    },
                    {
                      icon: Clock,
                      label: 'History',
                      meta: `${history.length} visited`,
                      action: () => setSheet('history'),
                    },
                    {
                      icon: Shield,
                      label: 'Ad & Tracker Shield',
                      meta: config.adBlockEnabled ? 'ON' : 'OFF',
                      action: () => onToggleAdBlock(),
                    },
                    {
                      icon: ShieldAlert,
                      label: 'Pop-up Blocker',
                      meta: config.popupBlockEnabled ? 'ON' : 'OFF',
                      action: () => onTogglePopupBlock(),
                    },
                    {
                      icon: Headphones,
                      label: 'Background Audio Play',
                      meta: config.backgroundPlayEnabled ? 'ON' : 'OFF',
                      action: () => onToggleBackgroundPlay(),
                    },
                    {
                      icon: Lock,
                      label: 'App Lock (Pattern)',
                      meta: appLockEnabled ? 'ON' : 'OFF',
                      action: () => {
                        if (appLockEnabled) {
                          setSheet('appLockMenu');
                        } else {
                          setSheet('none');
                          setLockPendingPattern(null);
                          setLockErrorText(null);
                          setLockOverlayMode('SET_PATTERN');
                        }
                      },
                    },
                    {
                      icon: ShieldCheck,
                      label: 'Lock Other Apps',
                      meta:
                        extAppLockEnabled && lockedAppIds.length > 0
                          ? `${lockedAppIds.length} ON`
                          : lockedAppIds.length > 0
                            ? `${lockedAppIds.length} saved`
                            : 'OFF',
                      action: () => setSheet('extAppLock'),
                    },
                    {
                      icon: Plus,
                      label: 'Add Website Shortcut',
                      meta: 'Speed Dial',
                      action: () => setSheet('addSite'),
                    },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={item.action}
                        className="flex min-h-[44px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                      >
                        <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                          <Icon className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                          <span>{item.label}</span>
                        </span>
                        <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                          {item.meta}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}

              {/* Home Screen Template Picker Sheet */}
              {sheet === 'templates' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between px-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Home Screen Template
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Back
                    </button>
                  </div>
                  <div className="space-y-2">
                    {HOME_TEMPLATES.map((tpl) => {
                      const active = homeTemplate === tpl.id;
                      return (
                        <button
                          key={tpl.id}
                          type="button"
                          onClick={() => {
                            onChangeHomeTemplate(tpl.id);
                            setSheet('none');
                          }}
                          style={active ? { borderColor: config.accentColor } : undefined}
                          className={`flex w-full items-start justify-between gap-3 rounded-2xl border p-3.5 text-left transition-colors ${
                            active
                              ? 'bg-blue-500/10 dark:bg-blue-500/15'
                              : 'border-slate-200 bg-white hover:bg-slate-50 dark:border-slate-800 dark:bg-[#131A26] dark:hover:bg-[#1B2434]'
                          }`}
                        >
                          <div>
                            <div className="text-sm font-bold text-slate-900 dark:text-white">
                              {tpl.label}
                            </div>
                            <div className="mt-0.5 text-[11.5px] leading-snug text-slate-600 dark:text-slate-400">
                              {tpl.description}
                            </div>
                          </div>
                          {active && (
                            <span
                              style={{ backgroundColor: config.accentColor }}
                              className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full text-white"
                            >
                              <Check className="h-3 w-3" />
                            </span>
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* 10 Built-in HD Wallpapers Picker Sheet */}
              {sheet === 'wallpapers' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between px-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Wallpapers ({BUILT_IN_WALLPAPERS.length})
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Back
                    </button>
                  </div>
                  <div className="grid max-h-[340px] grid-cols-2 gap-2.5 overflow-y-auto pr-0.5 no-scrollbar">
                    {BUILT_IN_WALLPAPERS.map((wp) => {
                      const active = wallpaperId === wp.id;
                      return (
                        <button
                          key={wp.id}
                          type="button"
                          onClick={() => {
                            onChangeWallpaper(wp.id);
                            setSheet('none');
                          }}
                          style={active ? { borderColor: config.accentColor } : undefined}
                          className={`group relative h-28 overflow-hidden rounded-2xl border-2 text-left transition-transform active:scale-95 ${
                            active ? '' : 'border-slate-200 dark:border-slate-700'
                          }`}
                        >
                          <img
                            src={wp.url}
                            alt={wp.label}
                            className="h-full w-full object-cover transition-transform group-hover:scale-105"
                          />
                          <div className="absolute inset-x-0 bottom-0 bg-[#070B14]/70 px-2 py-1 text-center text-[11px] font-semibold text-white backdrop-blur-sm">
                            {active ? `✓ ${wp.label}` : wp.label}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onChangeWallpaper('none');
                      setSheet('none');
                    }}
                    className="h-10 w-full rounded-xl border border-slate-200 bg-slate-100 text-xs font-semibold text-slate-700 hover:bg-slate-200 dark:border-slate-700 dark:bg-[#1B2434] dark:text-slate-200 dark:hover:bg-[#243045]"
                  >
                    Default Solid Background
                  </button>
                </div>
              )}

              {/* Built-in Quick Notes Sheet */}
              {sheet === 'notes' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between px-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Quick Notes
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Close
                    </button>
                  </div>
                  <textarea
                    value={quickNoteDraft}
                    onChange={(e) => {
                      setQuickNoteDraft(e.target.value);
                      try {
                        localStorage.setItem('tb_quick_notes_text', e.target.value);
                      } catch {
                        // ignore storage errors
                      }
                    }}
                    rows={8}
                    placeholder="Write quick notes, links, or reminders..."
                    className="w-full rounded-2xl border border-slate-200 bg-slate-50 p-3 text-xs leading-relaxed text-slate-900 outline-none focus:border-amber-500 dark:border-slate-700 dark:bg-[#0F172A] dark:text-slate-100"
                  />
                  <div className="flex gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        setQuickNoteDraft('');
                        try {
                          localStorage.removeItem('tb_quick_notes_text');
                        } catch {
                          // ignore storage errors
                        }
                      }}
                      className="h-9 flex-1 rounded-xl border border-slate-200 bg-slate-100 text-xs font-semibold text-slate-700 hover:bg-slate-200 dark:border-slate-700 dark:bg-[#1B2434] dark:text-slate-200"
                    >
                      Clear
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        try {
                          localStorage.setItem('tb_quick_notes_text', quickNoteDraft);
                        } catch {
                          // ignore storage errors
                        }
                        setSheet('none');
                      }}
                      className="h-9 flex-1 rounded-xl bg-amber-500 text-xs font-semibold text-white hover:bg-amber-600"
                    >
                      Save
                    </button>
                  </div>
                </div>
              )}

              {/* Built-in Calculator Sheet */}
              {sheet === 'calculator' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between px-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Calculator
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Close
                    </button>
                  </div>
                  <div className="truncate rounded-2xl border border-slate-200 bg-slate-50 px-3 py-3 text-right font-mono text-2xl font-bold text-slate-900 dark:border-slate-700 dark:bg-[#0F172A] dark:text-white">
                    {calcExpr}
                  </div>
                  <div className="grid grid-cols-4 gap-1.5">
                    {['C', '⌫', '÷', '×', '7', '8', '9', '-', '4', '5', '6', '+', '1', '2', '3', '=', '0', '.', '%', 'AC'].map((key) => {
                      const isOp = ['÷', '×', '-', '+', '='].includes(key);
                      const isClr = ['C', 'AC', '⌫'].includes(key);
                      return (
                        <button
                          key={key}
                          type="button"
                          onClick={() => {
                            const run = (a: number, b: number, op: string) => {
                              if (op === '+') return a + b;
                              if (op === '-') return a - b;
                              if (op === '×') return a * b;
                              if (op === '÷') return b === 0 ? NaN : a / b;
                              return b;
                            };
                            const fmt = (v: number) =>
                              !Number.isFinite(v) ? 'Error' : Number(v.toFixed(6)).toString();
                            if (key === 'C' || key === 'AC') {
                              setCalcExpr('0'); setCalcPrev(null); setCalcOp(''); setCalcReset(false);
                            } else if (key === '⌫') {
                              setCalcExpr((s) => (s.length > 1 ? s.slice(0, -1) : '0'));
                            } else if (key === '%') {
                              setCalcExpr((s) => fmt((parseFloat(s) || 0) / 100));
                              setCalcReset(true);
                            } else if (['+', '-', '×', '÷'].includes(key)) {
                              const cur = parseFloat(calcExpr) || 0;
                              const next = calcPrev !== null && calcOp && !calcReset ? run(calcPrev, cur, calcOp) : cur;
                              setCalcPrev(next); setCalcOp(key); setCalcExpr(fmt(next)); setCalcReset(true);
                            } else if (key === '=') {
                              if (calcPrev !== null && calcOp) {
                                const res = run(calcPrev, parseFloat(calcExpr) || 0, calcOp);
                                setCalcExpr(fmt(res)); setCalcPrev(null); setCalcOp(''); setCalcReset(true);
                              }
                            } else if (key === '.') {
                              if (calcReset) { setCalcExpr('0.'); setCalcReset(false); }
                              else if (!calcExpr.includes('.')) setCalcExpr(`${calcExpr}.`);
                            } else {
                              if (calcReset || calcExpr === '0') { setCalcExpr(key); setCalcReset(false); }
                              else setCalcExpr(`${calcExpr}${key}`);
                            }
                          }}
                          className={`h-10 rounded-xl text-sm font-bold transition-transform active:scale-95 ${
                            key === '='
                              ? 'bg-violet-500 text-white'
                              : isOp
                                ? 'bg-indigo-500 text-white'
                                : isClr
                                  ? 'bg-slate-200 text-rose-500 dark:bg-slate-800'
                                  : 'bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-white'
                          }`}
                        >
                          {key}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {sheet === 'bookmarks' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Bookmarks
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Back
                    </button>
                  </div>
                  {bookmarks.length === 0 ? (
                    <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                      No bookmarks saved yet. Open a site and tap Save in the menu.
                    </p>
                  ) : (
                    <div className="space-y-1.5">
                      {bookmarks.map((bm) => (
                        <div
                          key={bm.id}
                          className="flex min-h-[48px] items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 dark:bg-[#1B2434]"
                        >
                          <button
                            type="button"
                            onClick={() => {
                              onNavigate(bm.url);
                              setSheet('none');
                            }}
                            className="min-w-0 flex-1 text-left"
                          >
                            <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                              {bm.title}
                            </div>
                            <div className="truncate font-mono text-[10.5px] text-slate-500 dark:text-slate-400">
                              {getDisplayHost(bm.url)}
                            </div>
                          </button>
                          <button
                            type="button"
                            aria-label={`Remove ${bm.title}`}
                            onClick={() => onRemoveBookmark(bm.id)}
                            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-slate-400 hover:text-red-500"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {sheet === 'history' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      History
                    </h3>
                    <div className="flex items-center gap-3">
                      {history.length > 0 && (
                        <button
                          type="button"
                          onClick={onClearHistory}
                          className="text-xs font-medium text-red-500 hover:underline"
                        >
                          Clear all
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setSheet('settings')}
                        className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                      >
                        Back
                      </button>
                    </div>
                  </div>

                  {history.length > 0 && (
                    <input
                      type="text"
                      value={historyFilter}
                      onChange={(e) => setHistoryFilter(e.target.value)}
                      placeholder="Filter history..."
                      className="h-10 w-full rounded-xl bg-slate-100 px-3 text-xs text-slate-900 outline-none dark:bg-[#1B2434] dark:text-white"
                    />
                  )}

                  {filteredHistory.length === 0 ? (
                    <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                      {history.length === 0 ? 'Browsing history is empty.' : 'No matching history entries.'}
                    </p>
                  ) : (
                    <div className="space-y-1.5">
                      {filteredHistory.map((item) => (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => {
                            onNavigate(item.url);
                            setSheet('none');
                          }}
                          className="flex min-h-[48px] w-full items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 text-left transition-colors hover:bg-slate-100 dark:bg-[#1B2434] dark:hover:bg-slate-800"
                        >
                          <div className="min-w-0 flex-1">
                            <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                              {item.title}
                            </div>
                            <div className="truncate font-mono text-[10.5px] text-slate-500 dark:text-slate-400">
                              {getDisplayHost(item.url)}
                            </div>
                          </div>
                          <span className="shrink-0 text-[10.5px] text-slate-400 tabular-nums">
                            {formatShortTime(item.visitedAt)}
                          </span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {sheet === 'addSite' && (
                <form onSubmit={handleQuickAddSubmit} className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Add App Shortcut
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Cancel
                    </button>
                  </div>
                  <select
                    aria-label="Account group"
                    value={newSiteGroupId || accountGroups[0]?.id || ''}
                    onChange={(e) => setNewSiteGroupId(e.target.value)}
                    className="h-10 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 text-xs font-medium text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  >
                    {accountGroups.map((grp) => (
                      <option key={grp.id} value={grp.id}>
                        {grp.name} {grp.isOther ? '(General)' : '(Own Google login)'}
                      </option>
                    ))}
                  </select>
                  <input
                    type="text"
                    required
                    value={newSiteName}
                    onChange={(e) => setNewSiteName(e.target.value)}
                    placeholder="App name (e.g. Gmail, GitHub)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 text-sm text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <input
                    type="text"
                    required
                    value={newSiteUrl}
                    onChange={(e) => setNewSiteUrl(e.target.value)}
                    placeholder="URL (e.g. mail.google.com)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 font-mono text-xs text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <button
                    type="submit"
                    style={accentBgStyle}
                    className="h-11 w-full rounded-xl text-sm font-semibold text-white"
                  >
                    Add to Space
                  </button>
                </form>
              )}

              {sheet === 'manageHome' && (() => {
                const selectedGroup =
                  accountGroups.find((g) => g.id === selectedManageGroupId) || accountGroups[0] || null;
                const selectedGroupSites = selectedGroup
                  ? quickSites.filter((s) => s.groupId === selectedGroup.id)
                  : [];
                const isEditingSelected = selectedGroup && editingGroupId === selectedGroup.id;

                return (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <div>
                        <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                          Manage Spaces &amp; Apps
                        </h3>
                        <p className="text-[10.5px] text-slate-500 dark:text-slate-400">
                          Select a tab first to edit or reorder its apps
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setConfirmClearAll(false);
                          setSheet('none');
                        }}
                        className="rounded-lg px-2.5 py-1 text-xs font-semibold text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                      >
                        Done
                      </button>
                    </div>

                    {/* Step 1: Select Which Account Tab (or Other) to Manage */}
                    <div className="space-y-1.5">
                      <div className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-400">
                        1. Choose Tab
                      </div>
                      <div className="no-scrollbar flex flex-nowrap items-center gap-1.5 overflow-x-auto pb-0.5">
                        {accountGroups.map((grp) => {
                          const active = selectedGroup?.id === grp.id && !showNewGroupForm;
                          return (
                            <button
                              key={grp.id}
                              type="button"
                              onClick={() => {
                                setSelectedManageGroupId(grp.id);
                                setShowNewGroupForm(false);
                                setEditingGroupId(null);
                                setEditingSiteId(null);
                              }}
                              style={
                                active
                                  ? {
                                      borderColor: `${grp.color}CC`,
                                      backgroundColor: `${grp.color}22`,
                                    }
                                  : undefined
                              }
                              className={`inline-flex h-8 shrink-0 items-center gap-1.5 rounded-full border px-3 text-[11.5px] font-semibold transition-colors ${
                                active
                                  ? 'text-slate-900 dark:text-white'
                                  : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-slate-100 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-slate-300 dark:hover:bg-slate-800'
                              }`}
                            >
                              <span
                                aria-hidden="true"
                                className="h-2 w-2 rounded-full"
                                style={{ backgroundColor: grp.color }}
                              />
                              <span className="max-w-[110px] truncate">{grp.name}</span>
                            </button>
                          );
                        })}
                        <button
                          type="button"
                          onClick={() => {
                            setShowNewGroupForm((prev) => !prev);
                            setEditingGroupId(null);
                            setEditingSiteId(null);
                          }}
                          className={`inline-flex h-8 shrink-0 items-center gap-1 rounded-full border border-dashed px-3 text-[11.5px] font-semibold transition-colors ${
                            showNewGroupForm
                              ? 'border-cyan-500 bg-cyan-500/15 text-cyan-600 dark:text-cyan-300'
                              : 'border-slate-300 text-slate-500 hover:text-slate-900 dark:border-slate-600 dark:text-slate-300 dark:hover:text-white'
                          }`}
                        >
                          <Plus className="h-3.5 w-3.5" />
                          <span>New</span>
                        </button>
                      </div>
                    </div>

                    {/* New Account Tab Inline Form */}
                    {(showNewGroupForm || accountGroups.length === 0) && (
                      <form
                        onSubmit={handleAddGroupSubmit}
                        className="space-y-2.5 rounded-2xl border border-slate-200 bg-slate-50 p-3 dark:border-slate-800 dark:bg-[#0B0F17]"
                      >
                        <div className="text-[11px] font-semibold text-slate-700 dark:text-slate-200">
                          Create Account / Gmail Tab
                        </div>
                        <div className="flex gap-2">
                          <input
                            type="text"
                            value={newGroupName}
                            onChange={(e) => setNewGroupName(e.target.value)}
                            placeholder="e.g. Work Gmail, Personal, Other"
                            className="h-9 min-w-0 flex-1 rounded-lg border border-slate-200 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-700 dark:bg-[#131A26] dark:text-white"
                          />
                          <button
                            type="submit"
                            style={accentBgStyle}
                            className="h-9 shrink-0 rounded-lg px-3 text-xs font-semibold text-white"
                          >
                            Add Tab
                          </button>
                        </div>
                        <div className="flex items-center gap-1.5">
                          {GROUP_COLOR_SWATCHES.map((sw) => (
                            <button
                              key={sw.value}
                              type="button"
                              aria-label={sw.name}
                              onClick={() => setNewGroupColor(sw.value)}
                              style={{ backgroundColor: sw.value }}
                              className={`h-5 w-5 rounded-full transition-transform ${
                                newGroupColor === sw.value
                                  ? 'scale-110 ring-2 ring-slate-900 ring-offset-1 dark:ring-white dark:ring-offset-[#0B0F17]'
                                  : ''
                              }`}
                            />
                          ))}
                        </div>
                      </form>
                    )}

                    {/* Step 2: Manage & Reorder ONLY Selected Tab */}
                    {selectedGroup && !showNewGroupForm && (
                      <div className="space-y-2.5">
                        <div
                          style={{ borderColor: `${selectedGroup.color}80` }}
                          className="rounded-2xl border bg-slate-50 p-2.5 dark:bg-[#111827]"
                        >
                          {isEditingSelected ? (
                            <div className="space-y-2">
                              <input
                                type="text"
                                value={editGroupName}
                                onChange={(e) => setEditGroupName(e.target.value)}
                                className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                              />
                              <div className="flex items-center justify-between gap-2">
                                <div className="flex items-center gap-1.5">
                                  {GROUP_COLOR_SWATCHES.map((sw) => (
                                    <button
                                      key={sw.value}
                                      type="button"
                                      onClick={() => setEditGroupColor(sw.value)}
                                      style={{ backgroundColor: sw.value }}
                                      className={`h-5 w-5 rounded-full ${
                                        editGroupColor === sw.value ? 'ring-2 ring-white' : ''
                                      }`}
                                    />
                                  ))}
                                </div>
                                <div className="flex items-center gap-1">
                                  <button
                                    type="button"
                                    onClick={() => setEditingGroupId(null)}
                                    className="h-7 rounded-lg px-2 text-[11px] font-medium text-slate-500 dark:text-slate-400"
                                  >
                                    Cancel
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      if (editGroupName.trim()) {
                                        onUpdateGroup(selectedGroup.id, {
                                          name: editGroupName.trim(),
                                          color: editGroupColor,
                                        });
                                      }
                                      setEditingGroupId(null);
                                    }}
                                    className="inline-flex h-7 items-center gap-1 rounded-lg bg-emerald-500 px-2.5 text-[11px] font-semibold text-white"
                                  >
                                    <Check className="h-3 w-3" />
                                    <span>Save</span>
                                  </button>
                                </div>
                              </div>
                            </div>
                          ) : (
                            <div className="flex items-center justify-between gap-2">
                              <div className="flex min-w-0 items-center gap-2.5">
                                <span
                                  aria-hidden="true"
                                  className="h-3 w-3 shrink-0 rounded-full"
                                  style={{ backgroundColor: selectedGroup.color }}
                                />
                                <div className="min-w-0">
                                  <div className="truncate text-xs font-bold text-slate-900 dark:text-white">
                                    {selectedGroup.name}
                                  </div>
                                  <div className="text-[10px] text-slate-500 dark:text-slate-400">
                                    {selectedGroupSites.length} app
                                    {selectedGroupSites.length === 1 ? '' : 's'} ·{' '}
                                    {selectedGroup.isOther ? 'General' : 'Separate login'}
                                  </div>
                                </div>
                              </div>
                              <div className="flex shrink-0 items-center gap-1">
                                <button
                                  type="button"
                                  aria-label={`Edit ${selectedGroup.name}`}
                                  onClick={() => {
                                    setEditingGroupId(selectedGroup.id);
                                    setEditGroupName(selectedGroup.name);
                                    setEditGroupColor(selectedGroup.color);
                                  }}
                                  className="flex h-7.5 w-7.5 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-slate-700"
                                >
                                  <Pencil className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  type="button"
                                  aria-label={`Delete ${selectedGroup.name}`}
                                  onClick={() => onDeleteGroup(selectedGroup.id)}
                                  className="flex h-7.5 w-7.5 items-center justify-center rounded-lg text-slate-400 hover:bg-red-500/15 hover:text-red-500"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            </div>
                          )}
                        </div>

                        <div className="flex items-center justify-between px-0.5">
                          <span className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-400">
                            2. Apps Order (Left ↔ Right)
                          </span>
                          <span className="text-[10px] text-slate-400">Use ↑ / ↓ to move</span>
                        </div>

                        {selectedGroupSites.length === 0 ? (
                          <div className="rounded-xl border border-dashed border-slate-300/70 px-3 py-5 text-center text-[11px] text-slate-500 dark:border-slate-700 dark:text-slate-400">
                            No apps inside {selectedGroup.name} yet.
                          </div>
                        ) : (
                          <div className="space-y-1.5">
                            {selectedGroupSites.map((site, idx) => {
                              const isEditing = editingSiteId === site.id;
                              const isFirst = idx === 0;
                              const isLast = idx === selectedGroupSites.length - 1;
                              return (
                                <div
                                  key={site.id}
                                  className="rounded-xl border border-slate-200 bg-slate-50 p-2 dark:border-slate-800 dark:bg-[#1B2434]"
                                >
                                  {isEditing ? (
                                    <div className="space-y-2">
                                      <input
                                        type="text"
                                        value={editSiteName}
                                        onChange={(e) => setEditSiteName(e.target.value)}
                                        placeholder="App name"
                                        className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                      />
                                      <input
                                        type="text"
                                        value={editSiteUrl}
                                        onChange={(e) => setEditSiteUrl(e.target.value)}
                                        placeholder="URL"
                                        className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 font-mono text-[11px] text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                      />
                                      <div className="flex items-center gap-2">
                                        <select
                                          value={editSiteGroupId}
                                          onChange={(e) => setEditSiteGroupId(e.target.value)}
                                          className="h-8 flex-1 rounded-lg border border-slate-300 bg-white px-2 text-[11px] text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                        >
                                          {accountGroups.map((g) => (
                                            <option key={g.id} value={g.id}>
                                              {g.name}
                                            </option>
                                          ))}
                                        </select>
                                        <button
                                          type="button"
                                          onClick={() => {
                                            onUpdateSite(site.id, {
                                              name: editSiteName,
                                              url: editSiteUrl,
                                              groupId: editSiteGroupId,
                                            });
                                            setEditingSiteId(null);
                                          }}
                                          className="inline-flex h-8 items-center gap-1 rounded-lg bg-emerald-500 px-2.5 text-[11px] font-semibold text-white"
                                        >
                                          <Check className="h-3 w-3" />
                                          <span>Save</span>
                                        </button>
                                      </div>
                                    </div>
                                  ) : (
                                    <div className="flex items-center justify-between gap-2">
                                      <div className="flex min-w-0 items-center gap-2">
                                        <span className="w-4 shrink-0 text-center text-[10px] font-semibold text-slate-400">
                                          {idx + 1}
                                        </span>
                                        <SiteIcon
                                          name={site.name}
                                          url={site.url}
                                          fallbackColor={site.accent}
                                          className="h-7.5 w-7.5 shrink-0 rounded-lg [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                                        />
                                        <div className="min-w-0">
                                          <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                                            {site.name}
                                          </div>
                                          <div className="truncate text-[10px] text-slate-500 dark:text-slate-400">
                                            {getDisplayHost(site.url)}
                                          </div>
                                        </div>
                                      </div>
                                      <div className="flex shrink-0 items-center gap-0.5">
                                        <button
                                          type="button"
                                          disabled={isFirst}
                                          aria-label={`Move ${site.name} earlier`}
                                          title="Move earlier (left)"
                                          onClick={() => onMoveSiteInGroup(selectedGroup.id, site.id, 'left')}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 disabled:opacity-30 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <ArrowUp className="h-3.5 w-3.5" />
                                        </button>
                                        <button
                                          type="button"
                                          disabled={isLast}
                                          aria-label={`Move ${site.name} later`}
                                          title="Move later (right)"
                                          onClick={() => onMoveSiteInGroup(selectedGroup.id, site.id, 'right')}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 disabled:opacity-30 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <ArrowDown className="h-3.5 w-3.5" />
                                        </button>
                                        <button
                                          type="button"
                                          aria-label={`Edit ${site.name}`}
                                          onClick={() => {
                                            setEditingSiteId(site.id);
                                            setEditSiteName(site.name);
                                            setEditSiteUrl(site.url);
                                            setEditSiteGroupId(site.groupId || selectedGroup.id);
                                          }}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <Pencil className="h-3 w-3" />
                                        </button>
                                        <button
                                          type="button"
                                          aria-label={`Delete ${site.name}`}
                                          onClick={() => onRemoveSite(site.id)}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-400 hover:bg-red-500/15 hover:text-red-500"
                                        >
                                          <Trash2 className="h-3 w-3" />
                                        </button>
                                      </div>
                                    </div>
                                  )}
                                </div>
                              );
                            })}
                          </div>
                        )}

                        <button
                          type="button"
                          onClick={() => openAddSiteForGroup(selectedGroup.id)}
                          style={accentBgStyle}
                          className="flex h-9 w-full items-center justify-center gap-1.5 rounded-xl text-xs font-semibold text-white"
                        >
                          <Plus className="h-3.5 w-3.5" />
                          <span>Add App to {selectedGroup.name}</span>
                        </button>
                      </div>
                    )}

                    {/* Clean Home / Restore Defaults Footer */}
                    <div className="border-t border-slate-200 pt-2.5 dark:border-slate-800">
                      {confirmClearAll ? (
                        <div className="flex items-center justify-between gap-2 rounded-xl border border-red-500/30 bg-red-500/10 px-3 py-2">
                          <span className="text-[11px] font-semibold text-red-500">
                            Remove all tabs &amp; apps?
                          </span>
                          <div className="flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => setConfirmClearAll(false)}
                              className="h-7 rounded-lg px-2 text-[11px] font-semibold text-slate-600 dark:text-slate-300"
                            >
                              Cancel
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                onClearAllDefaults();
                                setConfirmClearAll(false);
                                setShowNewGroupForm(true);
                              }}
                              className="h-7 rounded-lg bg-red-500 px-2.5 text-[11px] font-semibold text-white"
                            >
                              Clear All
                            </button>
                          </div>
                        </div>
                      ) : (
                        <div className="grid grid-cols-2 gap-2">
                          <button
                            type="button"
                            disabled={accountGroups.length === 0 && quickSites.length === 0}
                            onClick={() => setConfirmClearAll(true)}
                            className="flex h-9 items-center justify-center gap-1.5 rounded-xl border border-red-500/25 bg-red-500/10 text-[11.5px] font-semibold text-red-500 transition-colors hover:bg-red-500/20 disabled:opacity-40"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            <span>Clear All Defaults</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              onRestoreDefaults();
                              setShowNewGroupForm(false);
                            }}
                            className="flex h-9 items-center justify-center gap-1.5 rounded-xl border border-slate-200 bg-slate-100 text-[11.5px] font-semibold text-slate-700 transition-colors hover:bg-slate-200 dark:border-slate-700 dark:bg-[#1B2434] dark:text-slate-200 dark:hover:bg-slate-700"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                            <span>Restore Defaults</span>
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                );
              })()}

              {sheet === 'appLockMenu' && (
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between pb-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      App Lock (Pattern)
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Back
                    </button>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setSheet('none');
                      setLockErrorText(null);
                      setLockOverlayMode('VERIFY_TO_DISABLE');
                    }}
                    className="flex h-11 w-full items-center justify-center rounded-xl bg-red-500/12 text-sm font-semibold text-red-500 transition-colors hover:bg-red-500/20"
                  >
                    Turn OFF Pattern Lock
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setSheet('none');
                      setLockErrorText(null);
                      setLockOverlayMode('VERIFY_TO_CHANGE');
                    }}
                    className="flex h-11 w-full items-center justify-center rounded-xl bg-slate-100 text-sm font-semibold text-slate-800 transition-colors hover:bg-slate-200 dark:bg-[#1B2434] dark:text-white dark:hover:bg-slate-800"
                  >
                    Change Pattern
                  </button>
                </div>
              )}

              {sheet === 'extAppLock' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <div>
                      <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                        Lock Other Apps
                      </h3>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400">
                        {lockedAppIds.length === 0
                          ? 'Select apps & allow phone permissions'
                          : `${lockedAppIds.length} app${lockedAppIds.length === 1 ? '' : 's'} selected`}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Back
                    </button>
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      const ok = onToggleExtAppLock();
                      if (!ok) {
                        setSheet('none');
                        setLockPendingPattern(null);
                        setLockErrorText(null);
                        setLockOverlayMode('SET_PATTERN');
                      }
                    }}
                    className="flex w-full items-center justify-between rounded-2xl border border-slate-200 bg-slate-50 px-3.5 py-3 text-left dark:border-slate-700 dark:bg-[#1B2434]"
                  >
                    <div>
                      <div className="text-xs font-semibold text-slate-900 dark:text-white">
                        Protect Selected Apps
                      </div>
                      <div className="text-[10.5px] text-slate-500 dark:text-slate-400">
                        Uses your same 3×3 pattern lock
                      </div>
                    </div>
                    <span
                      className={`rounded-full px-2.5 py-1 text-[10.5px] font-bold ${
                        extAppLockEnabled
                          ? 'bg-emerald-500/20 text-emerald-500'
                          : 'bg-slate-200 text-slate-600 dark:bg-slate-700 dark:text-slate-300'
                      }`}
                    >
                      {extAppLockEnabled ? 'ON' : 'OFF'}
                    </span>
                  </button>

                  <div className="space-y-1.5">
                    <div className="px-0.5 text-[10.5px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                      Phone Permissions (auto-opens Settings in APK)
                    </div>
                    {[
                      { title: '1. Usage Access', desc: 'Detects when Instagram / WA opens', tag: 'Allow →' },
                      { title: '2. Display Over Other Apps', desc: 'Shows 3×3 pattern over locked app', tag: 'Allow →' },
                      { title: '3. Battery (Unrestricted)', desc: 'Optional · Prevents background stop', tag: 'Open →' },
                    ].map((perm) => (
                      <div
                        key={perm.title}
                        className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2.5 dark:border-slate-800 dark:bg-[#1B2434]"
                      >
                        <div className="min-w-0">
                          <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                            {perm.title}
                          </div>
                          <div className="truncate text-[10.5px] text-slate-500 dark:text-slate-400">
                            {perm.desc}
                          </div>
                        </div>
                        <span className="shrink-0 rounded-lg bg-amber-500/15 px-2 py-1 text-[10px] font-semibold text-amber-500">
                          {perm.tag}
                        </span>
                      </div>
                    ))}
                  </div>

                  <div className="space-y-2">
                    <input
                      type="text"
                      value={extAppFilter}
                      onChange={(e) => setExtAppFilter(e.target.value)}
                      placeholder="Search apps (Instagram, WhatsApp...)"
                      className="h-9 w-full rounded-xl bg-slate-100 px-3 text-xs text-slate-900 outline-none dark:bg-[#1B2434] dark:text-white"
                    />
                    <div className="space-y-1.5">
                      {PREVIEW_INSTALLED_APPS.filter((a) =>
                        a.name.toLowerCase().includes(extAppFilter.trim().toLowerCase())
                      ).map((app) => {
                        const locked = lockedAppIds.includes(app.id);
                        return (
                          <button
                            key={app.id}
                            type="button"
                            onClick={() => onToggleLockedAppId(app.id)}
                            className={`flex w-full items-center justify-between rounded-xl border px-3 py-2 text-left transition-colors ${
                              locked
                                ? 'border-blue-500/60 bg-blue-500/10'
                                : 'border-slate-200 bg-slate-50 dark:border-slate-800 dark:bg-[#1B2434]'
                            }`}
                          >
                            <div className="flex min-w-0 items-center gap-2.5">
                              <span
                                style={{ backgroundColor: app.color }}
                                className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white"
                              >
                                {app.name[0]}
                              </span>
                              <div className="min-w-0">
                                <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                                  {app.name}
                                </div>
                                <div className="truncate font-mono text-[10px] text-slate-500 dark:text-slate-400">
                                  {app.id}
                                </div>
                              </div>
                            </div>
                            <span
                              className={`shrink-0 rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                                locked
                                  ? 'bg-blue-500 text-white'
                                  : 'bg-slate-200 text-slate-600 dark:bg-slate-700 dark:text-slate-300'
                              }`}
                            >
                              {locked ? 'Locked' : 'Off'}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Full-Screen 3x3 Pattern Lock Overlay inside Phone Shell */}
        {lockOverlayMode && (
          <PatternLockModal
            mode={lockOverlayMode}
            accentColor={config.accentColor}
            errorText={lockErrorText}
            onComplete={handlePatternComplete}
            onRetrySet={() => {
              setLockPendingPattern(null);
              setLockErrorText(null);
              setLockOverlayMode('SET_PATTERN');
            }}
            onCancel={
              lockOverlayMode !== 'UNLOCK'
                ? () => {
                    setLockPendingPattern(null);
                    setLockErrorText(null);
                    setLockOverlayMode(null);
                  }
                : undefined
            }
          />
        )}

        {storyOpen && (
          <InstaStoryOverlay
            accentColor={config.accentColor}
            onClose={() => setStoryOpen(false)}
          />
        )}

        {exploreOpen && (
          <div className="absolute inset-0 z-50 bg-[#05060e]">
            <iframe
              src={exploreLaunchId ? `/nexora_hub.html?launch=${encodeURIComponent(exploreLaunchId)}&direct=1` : '/nexora_hub.html'}
              title="OmniX Explore"
              allow="geolocation; microphone; camera; clipboard-write"
              className="h-full w-full border-0 bg-[#05060e]"
            />
          </div>
        )}

        {/* Floating Minimal Bottom Omnibox Dock (NO < > Back/Forward arrows!) */}
        <div
          onPointerDown={handleDockPointerDown}
          onPointerMove={handleDockPointerMove}
          onPointerUp={handleDockPointerUp}
          onPointerLeave={() => {
            dockDownPosRef.current = null;
            clearHoldTimer();
          }}
          onPointerCancel={() => {
            dockDownPosRef.current = null;
            clearHoldTimer();
          }}
          onContextMenu={(e) => e.preventDefault()}
          onClickCapture={handleDockClickCapture}
          className="relative shrink-0 touch-none select-none px-3 pb-3 pt-1.5 [-webkit-touch-callout:none]"
        >
          <div className="flex items-center gap-1">
            {/* Bare Vertical 3-Dot Site Menu — Bottom-Left, OUTSIDE the pill card, visible ONLY on webpages */}
            {Boolean(activeTab.url) && (
              <button
                type="button"
                onClick={() => setSheet(sheet === 'menu' ? 'none' : 'menu')}
                aria-label="Site options"
                title="Site options"
                className="flex h-10 w-6 shrink-0 items-center justify-center text-zinc-800 transition-opacity hover:opacity-75 dark:text-zinc-100"
              >
                <MoreVertical className="h-4.5 w-4.5" />
              </button>
            )}
            <div
              className={`relative flex h-14 min-w-0 flex-1 items-center gap-1.5 overflow-hidden rounded-[28px] border px-2 shadow-xl backdrop-blur-2xl transition-colors ${
                activeTab.isIncognito
                  ? 'border-violet-500/40 bg-violet-950/90 text-white shadow-black/50'
                  : 'border-zinc-900/10 bg-white/85 text-zinc-950 shadow-zinc-950/15 dark:border-white/[0.12] dark:bg-[#11131A]/88 dark:text-zinc-100 dark:shadow-black/60'
              }`}
            >
            {/* Slim charging progress bar across top edge of dock during 0.25s hold */}
            <div
              className="pointer-events-none absolute left-4 right-4 top-0 h-[2.5px] origin-left rounded-full"
              style={{
                backgroundColor: config.accentColor,
                opacity: showHoldIndicator ? 1 : 0,
                transform: showHoldIndicator ? 'scaleX(1)' : 'scaleX(0)',
                transition: showHoldIndicator ? 'transform 190ms linear' : 'none',
              }}
            />

            {/* Tap Tabs Counter */}
            <button
              type="button"
              onClick={() => setSheet((prev) => (prev === 'tabs' ? 'none' : 'tabs'))}
              aria-label={`Open tabs switcher, ${visibleTabs.length} open`}
              title="Tap for tabs · Hold anywhere on bar 0.25s"
              className={`flex h-10 w-9 shrink-0 items-center justify-center rounded-full transition-transform hover:bg-zinc-200/70 dark:hover:bg-white/[0.08] ${
                isHoldingTabs && showHoldIndicator ? 'scale-95' : 'scale-100'
              }`}
            >
              <span
                style={
                  isHoldingTabs && showHoldIndicator
                    ? { borderColor: config.accentColor, color: config.accentColor }
                    : undefined
                }
                className="flex h-6 w-6 items-center justify-center rounded-lg border-[1.75px] border-zinc-800 text-[10.5px] font-bold text-zinc-900 tabular-nums transition-colors dark:border-zinc-200 dark:text-white"
              >
                {visibleTabs.length}
              </span>
            </button>

            {/* Unified Thumb-Zone URL / Search Input */}
            <form onSubmit={handleAddressSubmit} className="min-w-0 flex-1">
              <div
                className={`flex h-10 items-center gap-2 rounded-full px-3.5 transition-colors ${
                  activeTab.isIncognito
                    ? 'bg-violet-900/70 text-violet-100'
                    : 'bg-zinc-100/90 text-zinc-950 dark:bg-white/[0.07] dark:text-white'
                }`}
              >
                {hasUrl ? (
                  <Lock className="h-3.5 w-3.5 shrink-0 text-emerald-500" aria-hidden="true" />
                ) : (
                  <Search className="h-3.5 w-3.5 shrink-0 text-zinc-400" aria-hidden="true" />
                )}
                <input
                  ref={addressInputRef}
                  type="text"
                  value={isEditingAddress ? addressDraft : hasUrl ? getDisplayHost(activeTab.url) : ''}
                  onPointerDown={(e) => {
                    if (!isEditingAddress) {
                      e.preventDefault();
                    }
                  }}
                  onFocus={() => {
                    setIsEditingAddress(true);
                    setAddressDraft(activeTab.url);
                  }}
                  onBlur={() => setIsEditingAddress(false)}
                  onChange={(e) => setAddressDraft(e.target.value)}
                  placeholder={`Search ${SEARCH_ENGINES[config.searchEngine].name} or URL`}
                  aria-label="Address bar"
                  className="w-full min-w-0 bg-transparent font-mono text-[12px] outline-none placeholder:font-sans placeholder:text-zinc-400 dark:placeholder:text-zinc-500"
                />
                {hasUrl && (
                  <button
                    type="button"
                    onMouseDown={(e) => e.preventDefault()}
                    onClick={onReload}
                    aria-label="Refresh page"
                    className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-zinc-500 hover:bg-zinc-200 dark:text-zinc-300 dark:hover:bg-white/10"
                  >
                    <RotateCw className={`h-3.5 w-3.5 ${activeTab.isLoading ? 'animate-spin' : ''}`} />
                  </button>
                )}
              </div>
            </form>

            {/* Home (Right) */}
            <button
              type="button"
              onClick={() => {
                onGoHome();
                setSheet('none');
              }}
              aria-label="Home"
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-zinc-700 transition-colors hover:bg-zinc-200/70 dark:text-zinc-200 dark:hover:bg-white/[0.08]"
            >
              <Home className="h-4.5 w-4.5" />
            </button>
            </div>
          </div>
        </div>
      </div>

      <p className="mt-3 text-center text-[11px] font-medium text-zinc-500 dark:text-zinc-400">
        बॉटम बार में 0.25s होल्ड करें → टैब्स खुलेंगे · कार्ड ऊपर स्वाइप करके बंद करें
      </p>
    </div>
  );
}
