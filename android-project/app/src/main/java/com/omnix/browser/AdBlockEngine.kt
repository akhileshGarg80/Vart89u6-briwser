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

        // Fast-path: let clean video/image/font CDN chunks fly straight through without heavy keyword scanning
        // (Known ad servers & trackers above are already strictly blocked!)
        if (
            host.endsWith("ytimg.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("cdninstagram.com") ||
            host.endsWith("fbcdn.net") ||
            host.endsWith("twimg.com") ||
            host.endsWith("whatsapp.net") ||
            host.endsWith("googleusercontent.com")
        ) {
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
                    origins = ['https://i.ytimg.com','https://yt3.ggpht.com','https://redirector.googlevideo.com','https://www.gstatic.com'];
                } else if (h.indexOf('instagram.com') >= 0) {
                    origins = ['https://static.cdninstagram.com','https://scontent.cdninstagram.com'];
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

            // Fetch interceptor (blocks real ad beacons + strips /player ad payloads without touching BotGuard/PO-token)
            try {
                var origFetch = window.fetch;
                if (typeof origFetch === 'function') {
                    window.fetch = function() {
                        var urlArg = arguments[0];
                        var urlStr = typeof urlArg === 'string' ? urlArg : (urlArg && urlArg.url ? urlArg.url : '');
                        var isAdPing = /\/pagead\/|\/api\/stats\/ads|\/ptracking|\/ad_break|doubleclick|googlesyndication|imasdk\.googleapis/i.test(urlStr);
                        if (isAdPing) {
                            return Promise.resolve(new Response('', { status: 204 }));
                        }
                        return origFetch.apply(this, arguments).then(function(res) {
                            // Only rewrite tiny /player payloads so multi-MB browse/search/next responses stream at full native speed!
                            if (res && res.ok && /\/youtubei\/v1\/player\b/i.test(urlStr)) {
                                return res.clone().json().then(function(data) {
                                    stripAdsObj(data);
                                    return new Response(JSON.stringify(data), {
                                        status: res.status,
                                        statusText: res.statusText,
                                        headers: res.headers
                                    });
                                }).catch(function() { return res; });
                            }
                            return res;
                        });
                    };
                }
            } catch (e) {}

            // XMLHttpRequest interceptor (catches legacy YouTube mobile requests bypassing fetch)
            try {
                var origOpen = XMLHttpRequest.prototype.open;
                var origSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__tbUrl = typeof url === 'string' ? url : '';
                    return origOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    if (this.__tbUrl && /\/pagead\/|\/api\/stats\/ads|\/ptracking|\/ad_break|doubleclick|googlesyndication/i.test(this.__tbUrl)) {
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
                var attach = function() {
                    var target = document.querySelector('#movie_player, .html5-video-player') || document.body || document.documentElement;
                    if (target) mo.observe(target, { attributes: true, attributeFilter: ['class'], childList: true, subtree: true });
                };
                if (document.body || document.documentElement) attach();
                else document.addEventListener('DOMContentLoaded', attach, { once: true });
            } catch (e) {}

            cleanYouTubeAds();
            setInterval(cleanYouTubeAds, 1200);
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
