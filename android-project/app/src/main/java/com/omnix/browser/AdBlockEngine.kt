package com.omnix.browser

import android.webkit.WebResourceRequest

object AdBlockEngine {

    @Volatile
    var blockedCount: Int = 0
        private set

    fun resetCount() {
        blockedCount = 0
    }

    private val blockedHosts = setOf(
        "doubleclick.net",
        "ad.doubleclick.net",
        "static.doubleclick.net",
        "googleads.g.doubleclick.net",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ade.googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.co.in",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "fundingchoicesmessages.google.com",
        "ads.youtube.com",
        "adnxs.com",
        "pubmatic.com",
        "ads.pubmatic.com",
        "rubiconproject.com",
        "taboola.com",
        "cdn.taboola.com",
        "outbrain.com",
        "widgets.outbrain.com",
        "outbrainimg.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "adsterra.com",
        "exoclick.com",
        "mgid.com",
        "criteo.com",
        "criteo.net",
        "amazon-adsystem.com",
        "scorecardresearch.com",
        "quantserve.com",
        "moatads.com",
        "advertising.com",
        "adform.net",
        "openx.net",
        "casalemedia.com",
        "media.net",
        "unityads.unity3d.com",
        "applovin.com",
        "ironsrc.com",
        "vungle.com",
        "chartboost.com",
        "inmobi.com",
        "flurry.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "fullstory.com",
        "zedo.com",
        "revcontent.com",
        "adroll.com",
        "smartadserver.com",
        "sharethrough.com",
        "bidswitch.net",
        "yieldmo.com",
        "undertone.com",
        "adcolony.com",
        "tapjoy.com",
        "fyber.com",
        "adsafeprotected.com",
        "2mdn.net",
        "admob.com",
        "imrworldwide.com",
        "statcounter.com",
        "histats.com",
        "clickadu.com",
        "trafficjunky.net",
        "juicyads.com",
        "hilltopads.net",
        "monetag.com",
        "yllix.com",
        "ads.tiktok.com",
        "analytics.tiktok.com",
        "bat.bing.com",
        "bidvertiser.com",
        "adsystem.com",
        "adservice.google",
        "adsco.re",
        "a-ads.com",
        "coinzilla.com",
        "pushwoosh.com",
        "onesignal.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/adserver/",
        "/popunder",
        "/banner_ad",
        "/doubleclick/",
        "doubleclick.net",
        "/api/stats/ads",
        "/ptracking",
        "/pcs/activeview",
        "/ad_status",
        "/adclick",
        "/adview",
        "/youtubei/v1/player/ad_break",
        "get_midroll_info",
        "imasdk.googleapis.com",
        "s0.2mdn.net",
        "adformat=",
        "ad_type=",
        "adunit=",
        "&oad="
    )

    fun isYouTubeHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("youtube.com") || lower.contains("youtu.be")
    }

    private fun isBlockedHost(rawHost: String): Boolean {
        var idx = 0
        var candidate = rawHost
        while (true) {
            if (blockedHosts.contains(candidate)) return true
            val dot = rawHost.indexOf('.', idx)
            if (dot < 0 || dot >= rawHost.length - 1) return false
            idx = dot + 1
            candidate = rawHost.substring(idx)
        }
    }

    fun shouldBlock(request: WebResourceRequest?): Boolean {
        if (request == null || request.isForMainFrame) return false
        val uri = request.url ?: return false
        val host = uri.host?.lowercase() ?: return false

        // Ultra-fast O(1) bypass BEFORE allocating full URL string — zero CPU overhead on every Reel/Short video chunk!
        if (
            host.endsWith("cdninstagram.com") ||
            host.endsWith("fbcdn.net") ||
            host.endsWith("ytimg.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("twimg.com") ||
            host.endsWith("whatsapp.net") ||
            host.endsWith("googleusercontent.com") ||
            host.endsWith("igcdn.com")
        ) {
            return false
        }

        if (isBlockedHost(host)) {
            blockedCount += 1
            return true
        }

        val fullUrl = uri.toString().lowercase()
        // Never break legitimate YouTube video streams; only block tagged ad requests
        if (host.endsWith("googlevideo.com")) {
            if (fullUrl.contains("adformat=") || fullUrl.contains("&oad=")) {
                blockedCount += 1
                return true
            }
            return false
        }

        val qIdx = fullUrl.indexOf('?')
        val pathOnly = if (qIdx > 0) fullUrl.substring(0, qIdx) else fullUrl
        if (
            pathOnly.endsWith(".mp4") ||
            pathOnly.endsWith(".m4s") ||
            pathOnly.endsWith(".webm") ||
            pathOnly.endsWith(".woff2") ||
            pathOnly.endsWith(".webp") ||
            pathOnly.endsWith(".avif") ||
            pathOnly.endsWith(".jpg") ||
            pathOnly.endsWith(".jpeg") ||
            pathOnly.endsWith(".png")
        ) {
            // Still guard against obvious ad paths on generic hosts
            if (!pathOnly.contains("/ads/") && !pathOnly.contains("pagead") && !pathOnly.contains("adservice")) {
                return false
            }
        }

        if (blockedPathKeywords.any { fullUrl.contains(it) }) {
            blockedCount += 1
            return true
        }
        return false
    }

    /** Injects DNS + TLS preconnect hints so YouTube, Instagram, FB, X, WA & Gmail load dramatically faster. */
    val preconnectJs: String = """
        (function() {
            if (window.__tbPreconnectDone) return;
            window.__tbPreconnectDone = true;
            try {
                var h = location.hostname || '';
                var origins = [];
                if (h.indexOf('youtube.com') >= 0) {
                    origins = [
                        'https://redirector.googlevideo.com',
                        'https://youtubei.googleapis.com',
                        'https://i.ytimg.com',
                        'https://yt3.ggpht.com',
                        'https://jnn-pa.googleapis.com',
                        'https://www.gstatic.com',
                        'https://fonts.gstatic.com',
                        'https://suggestqueries-clients6.youtube.com'
                    ];
                } else if (h.indexOf('instagram.com') >= 0) {
                    origins = [
                        'https://static.cdninstagram.com',
                        'https://scontent.cdninstagram.com',
                        'https://graph.instagram.com',
                        'https://i.instagram.com'
                    ];
                } else if (h.indexOf('facebook.com') >= 0) {
                    origins = ['https://static.xx.fbcdn.net','https://scontent.xx.fbcdn.net'];
                } else if (h.indexOf('x.com') >= 0 || h.indexOf('twitter.com') >= 0) {
                    origins = ['https://pbs.twimg.com','https://video.twimg.com','https://abs.twimg.com'];
                } else if (h.indexOf('whatsapp.com') >= 0) {
                    origins = ['https://static.whatsapp.net','https://mmg.whatsapp.net'];
                } else if (h.indexOf('mail.google.com') >= 0) {
                    origins = ['https://ssl.gstatic.com','https://www.gstatic.com','https://lh3.googleusercontent.com'];
                }
                if (!origins.length) return;
                var head = document.head || document.documentElement;
                if (!head) return;
                for (var i = 0; i < origins.length; i++) {
                    var l = document.createElement('link');
                    l.rel = 'preconnect';
                    l.href = origins[i];
                    l.crossOrigin = 'anonymous';
                    head.appendChild(l);
                    var d = document.createElement('link');
                    d.rel = 'dns-prefetch';
                    d.href = origins[i];
                    head.appendChild(d);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Ultra-smooth zero-lag engine specifically tuned for Instagram Reels/Feed & YouTube Shorts/Feed.
     * - Removes heavy WebView GPU-killing backdrop-filter blurs during scroll
     * - Forces GPU hardware layer promotion on active video & smooth touch scrolling
     * - Automatically pre-buffers the NEXT upcoming Reel/Short in the background
     * - Pauses far-offscreen videos immediately so hardware decoders never choke
     */
    val socialTurboJs: String = """
        (function() {
            if (window.__omnixSocialTurboInstalled) return;
            var h = location.hostname || '';
            var isIG = h.indexOf('instagram.com') >= 0;
            var isYT = h.indexOf('youtube.com') >= 0;
            if (!isIG && !isYT) return;
            window.__omnixSocialTurboInstalled = true;

            function injectTurboCss() {
                if (document.getElementById('__omnix_turbo_css')) return;
                var head = document.head || document.documentElement;
                if (!head) return;
                var st = document.createElement('style');
                st.id = '__omnix_turbo_css';
                st.textContent = [
                    'html, body { overscroll-behavior-y: contain !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y; }',
                    'video { transform: translateZ(0); backface-visibility: hidden; -webkit-backface-visibility: hidden; will-change: transform; }',
                    'img { decoding: async; content-visibility: auto; }',
                    /* Disable GPU-killing frosted blurs on Reels/Shorts overlays during fast scroll */
                    isIG ? 'div[style*="backdrop-filter"], nav[style*="backdrop-filter"], button[style*="backdrop-filter"] { backdrop-filter: none !important; -webkit-backdrop-filter: none !important; }' : '',
                    isYT ? 'ytm-reel-player-overlay-renderer, .reel-player-overlay-actions, ytm-pivot-bar-renderer { backdrop-filter: none !important; -webkit-backdrop-filter: none !important; }' : ''
                ].join('\n');
                head.appendChild(st);
            }

            injectTurboCss();
            document.addEventListener('DOMContentLoaded', injectTurboCss, { once: true });

            var timer = null;
            function optimizeVideos() {
                try {
                    var vh = window.innerHeight || 800;
                    var vids = document.getElementsByTagName('video');
                    if (!vids || !vids.length) return;
                    var isYtWatch = isYT && location.pathname.indexOf('/watch') === 0;
                    var isYtMusic = isYT && h.indexOf('music.youtube.com') >= 0;
                    // CRITICAL: Never pause or downgrade main movie/song player on YouTube /watch or YT Music when scrolling comments/suggestions!
                    if (isYtWatch || isYtMusic) {
                        for (var k = 0; k < vids.length; k++) {
                            if (vids[k].preload !== 'auto') vids[k].preload = 'auto';
                        }
                        return;
                    }
                    var nextPreloaded = 0;
                    for (var i = 0; i < vids.length; i++) {
                        var v = vids[i];
                        if (v.closest && v.closest('#movie_player, .html5-video-player')) {
                            if (v.preload !== 'auto') v.preload = 'auto';
                            continue;
                        }
                        var r = v.getBoundingClientRect();
                        if (r.width < 20 || r.height < 20) continue;
                        var distTop = r.bottom;
                        var distBot = r.top - vh;
                        var inView = distTop > 40 && distBot < -40;
                        var justBelow = r.top >= vh - 80 && r.top <= vh * 2.1;
                        if (inView) {
                            if (v.preload !== 'auto') v.preload = 'auto';
                        } else if (justBelow && nextPreloaded < 2) {
                            // Pre-buffer next upcoming Reel / Short BEFORE the user even swipes!
                            if (v.preload !== 'auto') v.preload = 'auto';
                            nextPreloaded += 1;
                        } else if (r.bottom < -vh * 0.9 || r.top > vh * 2.4) {
                            // Release far-offscreen hardware decoders immediately in Shorts/Reels feeds only
                            if (!v.paused && !document.hidden) {
                                try { v.pause(); } catch (e) {}
                            }
                            if (v.preload === 'auto') v.preload = 'metadata';
                        }
                    }
                    // Speed up upcoming feed images on Instagram
                    if (isIG) {
                        var imgs = document.querySelectorAll('img[loading="lazy"]');
                        for (var j = 0; j < imgs.length && j < 18; j++) {
                            var ir = imgs[j].getBoundingClientRect();
                            if (ir.top < vh * 2.4 && ir.bottom > -vh) {
                                imgs[j].loading = 'eager';
                                imgs[j].decoding = 'async';
                            }
                        }
                    }
                } catch (e) {}
            }

            function scheduleOptimize() {
                if (timer) return;
                timer = setTimeout(function() {
                    timer = null;
                    optimizeVideos();
                }, 110);
            }

            window.addEventListener('scroll', scheduleOptimize, { passive: true, capture: true });
            window.addEventListener('touchend', scheduleOptimize, { passive: true });
            window.addEventListener('resize', scheduleOptimize, { passive: true });
            setTimeout(optimizeVideos, 350);
            setTimeout(optimizeVideos, 1200);
        })();
    """.trimIndent()

    /**
     * Dedicated YouTube & YouTube Music Rocket Engine:
     * - Kills sluggish player spinner/fade delays & poster overlays
     * - Speculatively pre-warms video links on touchstart (100-250ms BEFORE click even fires!)
     * - Auto-starts <video> the exact millisecond first frame/audio data arrives (loadeddata/canplay)
     * - Hooks YouTube SPA navigation (yt-navigate-finish / popstate) for zero-lag instant play
     */
    val youtubeRocketJs: String = """
        (function() {
            if (window.__omnixYtRocketInstalled) return;
            var h = location.hostname || '';
            if (h.indexOf('youtube.com') < 0) return;
            window.__omnixYtRocketInstalled = true;

            function injectRocketCss() {
                if (document.getElementById('__omnix_yt_rocket_css')) return;
                var head = document.head || document.documentElement;
                if (!head) return;
                var st = document.createElement('style');
                st.id = '__omnix_yt_rocket_css';
                st.textContent = [
                    '.ytp-spinner, .ytp-cued-thumbnail-overlay-image, .player-loading-spinner, ytm-custom-control .spinner { transition: none !important; animation-duration: 0.45s !important; }',
                    '.ytp-bezel, .ytp-bezel-text-wrapper, ytm-mealbar-promo-renderer, .upsell-dialog-renderer { display: none !important; }',
                    '.html5-video-player, #movie_player, video { contain: layout style; transform: translateZ(0); backface-visibility: hidden; -webkit-backface-visibility: hidden; }',
                    'ytm-media-item, ytd-rich-item-renderer, ytd-compact-video-renderer, ytmusic-responsive-list-item-renderer { content-visibility: auto; contain-intrinsic-size: auto 260px; }'
                ].join('\n');
                head.appendChild(st);
            }
            injectRocketCss();
            document.addEventListener('DOMContentLoaded', injectRocketCss, { once: true });

            var userPaused = false;
            var lastVideoSrc = '';
            var touchStartX = 0;
            var touchStartY = 0;

            function isPlayableRoute() {
                return location.pathname.indexOf('/watch') === 0 ||
                    location.pathname.indexOf('/shorts') === 0 ||
                    h.indexOf('music.youtube.com') >= 0;
            }

            function bindInstantPlay(v) {
                if (!v || v.__omnixRocketBound) return;
                v.__omnixRocketBound = true;
                v.preload = 'auto';

                function kickPlay() {
                    if (userPaused || !isPlayableRoute()) return;
                    if (v.paused && !v.ended) {
                        var p = document.querySelector('#movie_player, .html5-video-player');
                        var isAd = p && (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting'));
                        if (!isAd) {
                            try { v.play().catch(function(){}); } catch (e) {}
                        }
                    }
                }

                v.addEventListener('pause', function() {
                    // Only treat as manual user pause when genuinely paused mid-video while visible
                    if (!document.hidden && !v.ended && v.currentTime > 0.35 && v.readyState >= 2) {
                        userPaused = true;
                    }
                }, { passive: true });
                v.addEventListener('play', function() {
                    userPaused = false;
                }, { passive: true });
                v.addEventListener('loadedmetadata', kickPlay, { passive: true });
                v.addEventListener('loadeddata', kickPlay, { passive: true });
                v.addEventListener('canplay', kickPlay, { passive: true });
                v.addEventListener('waiting', function() {
                    // Keep stream warm & ready without interrupting long 1-2h movie buffering
                    if (!userPaused && v.preload !== 'auto') v.preload = 'auto';
                }, { passive: true });
                v.addEventListener('loadstart', function() {
                    if (v.currentSrc && v.currentSrc !== lastVideoSrc) {
                        lastVideoSrc = v.currentSrc;
                        userPaused = false;
                    }
                }, { passive: true });
                kickPlay();
            }

            function scanAndKick() {
                try {
                    var vids = document.getElementsByTagName('video');
                    for (var i = 0; i < vids.length; i++) {
                        bindInstantPlay(vids[i]);
                    }
                    if (!userPaused && isPlayableRoute() && vids.length > 0) {
                        var v = vids[0];
                        if (v && v.paused && v.currentTime < 0.15 && !v.ended) {
                            var bigBtn = document.querySelector('.ytp-large-play-button, button[aria-label="Play"], .player-control-play-pause-icon[aria-pressed="false"]');
                            if (bigBtn && bigBtn.offsetParent !== null) {
                                try { bigBtn.click(); } catch (e) {}
                            }
                            try { v.play().catch(function(){}); } catch (e) {}
                        }
                    }
                } catch (e) {}
            }

            // ONLY reset pause & kick play on genuine short taps — NEVER flood document prefetches while scrolling!
            document.addEventListener('touchstart', function(ev) {
                var t = ev.touches && ev.touches[0];
                if (t) { touchStartX = t.clientX; touchStartY = t.clientY; }
            }, { passive: true, capture: true });

            function onRealTap(ev) {
                try {
                    var el = ev.target;
                    if (!el || !el.closest) return;
                    var a = el.closest('a[href*="/watch?v="], a[href*="/shorts/"], ytm-video-with-context-renderer, ytm-compact-video-renderer');
                    if (!a) return;
                    // User tapped a real video/movie card: reset pause state immediately so next video starts on frame 1!
                    userPaused = false;
                    setTimeout(scanAndKick, 30);
                    setTimeout(scanAndKick, 180);
                } catch (e) {}
            }
            document.addEventListener('touchend', function(ev) {
                var t = ev.changedTouches && ev.changedTouches[0];
                if (t) {
                    var dx = Math.abs(t.clientX - touchStartX);
                    var dy = Math.abs(t.clientY - touchStartY);
                    if (dx > 12 || dy > 12) return; // Ignore scroll swipes!
                }
                onRealTap(ev);
            }, { passive: true, capture: true });
            document.addEventListener('click', onRealTap, { passive: true, capture: true });

            // Instant SPA route transition hooks
            function onNav() {
                userPaused = false;
                setTimeout(scanAndKick, 15);
                setTimeout(scanAndKick, 110);
                setTimeout(scanAndKick, 300);
            }
            window.addEventListener('yt-navigate-start', function() { userPaused = false; }, true);
            window.addEventListener('yt-navigate-finish', onNav, true);
            window.addEventListener('popstate', onNav, true);

            // Lightweight observer: re-bind new <video> elements only when DOM actually adds video nodes
            try {
                var moPending = false;
                var mo = new MutationObserver(function(muts) {
                    if (moPending) return;
                    var hasAdded = false;
                    for (var i = 0; i < muts.length; i++) {
                        if (muts[i].addedNodes && muts[i].addedNodes.length > 0) { hasAdded = true; break; }
                    }
                    if (!hasAdded) return;
                    moPending = true;
                    setTimeout(function() {
                        moPending = false;
                        scanAndKick();
                    }, 60);
                });
                var startObs = function() {
                    var root = document.body || document.documentElement;
                    if (root) mo.observe(root, { childList: true, subtree: true });
                };
                if (document.body || document.documentElement) startObs();
                else document.addEventListener('DOMContentLoaded', startObs, { once: true });
            } catch (e) {}

            scanAndKick();
            setTimeout(scanAndKick, 120);
            setTimeout(scanAndKick, 450);
        })();
    """.trimIndent()

    val cosmeticFilterJs: String = """
        (function() {
            if (window.__tbCosmeticApplied) return;
            window.__tbCosmeticApplied = true;
            var css = [
                '.adsbygoogle',
                'ins.adsbygoogle',
                '[id^="google_ads_"]',
                '[id^="div-gpt-ad"]',
                '.ad-banner',
                '.ad-container',
                '.ad-slot',
                '.sponsored-content',
                '.taboola-widget',
                '.outbrain-widget',
                '[data-ad-slot]',
                'iframe[src*="doubleclick"]',
                'iframe[src*="googlesyndication"]',
                'iframe[src*="adservice"]',
                'ytd-ad-slot-renderer',
                'ytd-display-ad-renderer',
                'ytd-promoted-sparkles-web-renderer',
                'ytd-in-feed-ad-layout-renderer',
                'ytd-banner-promo-renderer',
                'ytd-player-legacy-desktop-watch-ads-renderer',
                'ytd-action-companion-ad-renderer',
                'ytd-companion-slot-renderer',
                'ytd-merch-shelf-renderer',
                'ytm-promoted-sparkles-web-renderer',
                'ytm-promoted-video-renderer',
                'ytm-companion-ad-renderer',
                'ytm-companion-slot-renderer',
                'ytm-statement-banner-renderer',
                'ytm-ad-slot-renderer',
                'ad-slot-renderer',
                'ytd-enforcement-message-view-model',
                'ytm-mealbar-promo-renderer',
                '.ytp-ad-module',
                '.ytp-ad-overlay-container',
                '.ytp-ad-player-overlay',
                '.ytp-ad-preview-container',
                'ytm-search-pyv-renderer',
                'ytm-feed-ad-unit-renderer',
                '.promoted-sparkles-text-search-root-container'
            ].join(',') + '{ display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }';
            var style = document.createElement('style');
            style.type = 'text/css';
            style.appendChild(document.createTextNode(css));
            (document.head || document.documentElement).appendChild(style);
        })();
    """.trimIndent()

    /**
     * Strong YouTube ad shield:
     * 1) Strips adPlacements/playerAds/adSlots from /youtubei/v1/player fetch responses and JSON.parse
     * 2) Instantly fast-forwards & skips any pre-roll / mid-roll video ads that slip through
     * 3) Dismisses anti-adblock / enforcement popups cleanly
     */
    val youtubeAdKillerJs: String = """
        (function() {
            if (window.__tbYtShieldApplied) return;
            window.__tbYtShieldApplied = true;

            var AD_KEYS = ['adPlacements','playerAds','adSlots','adBreakHeartbeatParams','adBreakParams','playerLegacyDesktopWatchAdsRenderer'];
            function stripAdsObj(obj) {
                try {
                    if (!obj || typeof obj !== 'object') return obj;
                    for (var k = 0; k < AD_KEYS.length; k++) {
                        var key = AD_KEYS[k];
                        if (key in obj) {
                            if (Array.isArray(obj[key])) obj[key] = [];
                            else delete obj[key];
                        }
                    }
                    if (obj.playerResponse && typeof obj.playerResponse === 'object') {
                        stripAdsObj(obj.playerResponse);
                    }
                } catch (e) {}
                return obj;
            }

            // Trap ytInitialPlayerResponse so ads can NEVER even be assigned at startup
            try {
                var _initPR = window.ytInitialPlayerResponse;
                if (_initPR) stripAdsObj(_initPR);
                Object.defineProperty(window, 'ytInitialPlayerResponse', {
                    configurable: true,
                    get: function() { return _initPR; },
                    set: function(v) { _initPR = stripAdsObj(v); }
                });
            } catch (e) {}

            // Fast JSON.parse stripper (only touches player objects containing ad keys)
            try {
                var origParse = JSON.parse;
                JSON.parse = function() {
                    var res = origParse.apply(this, arguments);
                    if (res && typeof res === 'object' && (res.adPlacements || res.playerAds || res.adSlots || (res.playerResponse && (res.playerResponse.adPlacements || res.playerResponse.playerAds)))) {
                        stripAdsObj(res);
                    }
                    return res;
                };
            } catch (e) {}

            // Lightweight preconnect hints so YouTube thumbnails, avatars & API connect faster
            try {
                var head = document.head || document.documentElement;
                if (head && !window.__tbYtPreconnected) {
                    window.__tbYtPreconnected = true;
                    ['https://i.ytimg.com','https://yt3.ggpht.com','https://youtubei.googleapis.com'].forEach(function(origin) {
                        var l = document.createElement('link');
                        l.rel = 'preconnect';
                        l.href = origin;
                        l.crossOrigin = 'anonymous';
                        head.appendChild(l);
                    });
                }
            } catch (e) {}

            // Fetch interceptor (O(1) instant bypass for videoplayback/ytimg chunks + strips /player ad payloads)
            try {
                var origFetch = window.fetch;
                if (typeof origFetch === 'function') {
                    window.fetch = function() {
                        var urlArg = arguments[0];
                        var urlStr = typeof urlArg === 'string' ? urlArg : (urlArg && urlArg.url ? urlArg.url : '');
                        // Zero-overhead fast path: NEVER wrap streaming video/audio chunks or thumbnails in regex/Promise chains!
                        if (urlStr && (urlStr.indexOf('videoplayback') >= 0 || urlStr.indexOf('i.ytimg.com') >= 0 || urlStr.indexOf('yt3.ggpht.com') >= 0) && urlStr.indexOf('adformat=') < 0 && urlStr.indexOf('&oad=') < 0) {
                            return origFetch.apply(this, arguments);
                        }
                        var isAdPing = /\/pagead\/|\/api\/stats\/ads|\/ptracking|\/ad_break|doubleclick|googlesyndication|imasdk\.googleapis/i.test(urlStr);
                        if (isAdPing) {
                            return Promise.resolve(new Response('', { status: 204 }));
                        }
                        if (urlStr.indexOf('/youtubei/v1/player') >= 0) {
                            return origFetch.apply(this, arguments).then(function(res) {
                                if (res && res.ok) {
                                    return res.clone().json().then(function(data) {
                                        stripAdsObj(data);
                                        var cleanHeaders = new Headers(res.headers);
                                        // CRITICAL FIX: Remove stale compressed headers so Chromium never stalls/retries /player JSON!
                                        cleanHeaders.delete('content-length');
                                        cleanHeaders.delete('content-encoding');
                                        cleanHeaders.set('content-type', 'application/json; charset=UTF-8');
                                        return new Response(JSON.stringify(data), {
                                            status: res.status,
                                            statusText: res.statusText,
                                            headers: cleanHeaders
                                        });
                                    }).catch(function() { return res; });
                                }
                                return res;
                            });
                        }
                        return origFetch.apply(this, arguments);
                    };
                }
            } catch (e) {}

            // XMLHttpRequest interceptor (O(1) fast path for streaming video/audio chunks)
            try {
                var origOpen = XMLHttpRequest.prototype.open;
                var origSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__tbUrl = typeof url === 'string' ? url : '';
                    return origOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    var u = this.__tbUrl;
                    if (u && (u.indexOf('videoplayback') >= 0 || u.indexOf('i.ytimg.com') >= 0) && u.indexOf('adformat=') < 0) {
                        return origSend.apply(this, arguments);
                    }
                    if (u && /\/pagead\/|\/api\/stats\/ads|\/ptracking|\/ad_break|doubleclick|googlesyndication/i.test(u)) {
                        try { this.abort(); } catch (e) {}
                        return;
                    }
                    return origSend.apply(this, arguments);
                };
            } catch (e) {}

            var wasAdMuted = false;
            var prevPlaybackRate = 1;

            function cleanYouTubeAds() {
                try {
                    var skipSelectors = [
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        '.ytp-skip-ad-button',
                        '.videoAdUiSkipButton',
                        '.ytp-ad-overlay-close-button',
                        'button[aria-label*="Skip ad"]',
                        'button[aria-label*="Skip Ad"]'
                    ];
                    for (var i = 0; i < skipSelectors.length; i++) {
                        var btn = document.querySelector(skipSelectors[i]);
                        if (btn) { try { btn.click(); } catch (e) {} }
                    }

                    var player = document.querySelector('#movie_player, .html5-video-player');
                    var video = player ? player.querySelector('video') : document.querySelector('video');
                    var isAdPlaying = !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));

                    if (video && isAdPlaying) {
                        if (!wasAdMuted) {
                            prevPlaybackRate = video.playbackRate > 0 && video.playbackRate <= 4 ? video.playbackRate : 1;
                            wasAdMuted = true;
                        }
                        video.muted = true;
                        if (isFinite(video.duration) && video.duration > 0 && video.duration <= 600) {
                            video.playbackRate = 16;
                            var targetTime = Math.max(0, video.duration - 0.01);
                            if (video.currentTime < targetTime) video.currentTime = targetTime;
                        }
                    } else if (video && wasAdMuted) {
                        wasAdMuted = false;
                        video.muted = false;
                        video.playbackRate = prevPlaybackRate || 1;
                    }

                    var enforcement = document.querySelector('ytd-enforcement-message-view-model');
                    if (enforcement) {
                        var dialog = enforcement.closest('tp-yt-paper-dialog');
                        if (dialog) dialog.remove();
                        else enforcement.remove();
                        if (video && video.paused) {
                            try { video.play(); } catch (e) {}
                        }
                    }

                    // Safely mute & skip sponsored Shorts/Reels ads without leaving black screens or background audio
                    if (location.pathname.indexOf('/shorts') === 0) {
                        var nowMs = Date.now();
                        if (!window.__tbLastShortSkip || nowMs - window.__tbLastShortSkip > 900) {
                            var activeReel = document.querySelector('ytm-reel-video-renderer[is-active], ytd-reel-video-renderer[is-active], .reel-video-in-sequence[is-active]');
                            var hasReelAd = !!(activeReel && (
                                activeReel.querySelector('ad-slot-renderer, ytm-ad-slot-renderer, .ytp-ad-player-overlay, a[href*="googleadservices"], a[href*="doubleclick"]') ||
                                /\bSponsored\b/i.test((activeReel.querySelector('reel-player-header-renderer, .reel-player-overlay-main-content, [class*="ad-badge"], [class*="sponsored"]') || { textContent: '' }).textContent || '')
                            ));
                            if (hasReelAd) {
                                window.__tbLastShortSkip = nowMs;
                                var adVid = activeReel.querySelector('video');
                                if (adVid) { try { adVid.muted = true; adVid.pause(); } catch (e) {} }
                                var nextBtn = document.querySelector('#navigation-button-down button, button[aria-label="Next video"], button[aria-label*="Next"]');
                                if (nextBtn) {
                                    try { nextBtn.click(); } catch (e) {}
                                } else {
                                    var reelNode = document.querySelector('ytm-reel-video-renderer');
                                    var scroller = (reelNode && reelNode.parentElement) || document.scrollingElement || document.documentElement;
                                    try { scroller.scrollBy({ top: window.innerHeight, behavior: 'auto' }); } catch (e) {}
                                }
                            }
                        }
                    }
                } catch (e) {}
            }

            // Throttled MutationObserver (max 1 check per frame) so YouTube scrolling stays silky smooth
            try {
                var moScheduled = false;
                var mo = new MutationObserver(function() {
                    if (moScheduled) return;
                    moScheduled = true;
                    var run = function() {
                        moScheduled = false;
                        cleanYouTubeAds();
                    };
                    if (typeof requestAnimationFrame === 'function') requestAnimationFrame(run);
                    else setTimeout(run, 100);
                });
                var attachedToPlayer = false;
                var attach = function() {
                    var player = document.querySelector('#movie_player, .html5-video-player');
                    if (player && !attachedToPlayer) {
                        attachedToPlayer = true;
                        try { mo.disconnect(); } catch (e) {}
                        // Watch ONLY player class changes (zero CPU jank during 2-hour movie captions/progress!)
                        mo.observe(player, { attributes: true, attributeFilter: ['class'] });
                        return;
                    }
                    if (!attachedToPlayer) {
                        var root = document.body || document.documentElement;
                        if (root) mo.observe(root, { childList: true, subtree: false });
                        setTimeout(attach, 900);
                    }
                };
                if (document.body || document.documentElement) attach();
                else document.addEventListener('DOMContentLoaded', attach, { once: true });
            } catch (e) {}

            cleanYouTubeAds();
            setInterval(cleanYouTubeAds, 1400);
        })();
    """.trimIndent()

    val backgroundKeepAliveJs: String = """
        (function() {
            if (window.__tbBgPlayApplied) return;
            window.__tbBgPlayApplied = true;
            try {
                Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
                document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                window.addEventListener('blur', function(e) { e.stopImmediatePropagation(); }, true);
            } catch (e) {}
        })();
    """.trimIndent()
}
