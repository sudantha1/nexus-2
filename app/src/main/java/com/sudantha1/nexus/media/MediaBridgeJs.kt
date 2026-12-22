package com.sudantha1.nexus.media

object MediaBridgeJs {

    const val SCRIPT: String = """
        (function() {
            if (window.__nexusMediaInstalled) {
                if (window.__nexusMediaSync) window.__nexusMediaSync(false);
                return;
            }
            window.__nexusMediaInstalled = true;

            var isSubFrame = false;
            try { isSubFrame = (window.self !== window.top); } catch (e) { isSubFrame = true; }

            // 1. Keep page thinking it is always visible (background playback)
            try {
                Object.defineProperty(document, 'hidden', {
                    configurable: true,
                    get: function() { return false; }
                });
                Object.defineProperty(document, 'visibilityState', {
                    configurable: true,
                    get: function() { return 'visible'; }
                });
                Object.defineProperty(document, 'webkitHidden', {
                    configurable: true,
                    get: function() { return false; }
                });
                Object.defineProperty(document, 'webkitVisibilityState', {
                    configurable: true,
                    get: function() { return 'visible'; }
                });
            } catch (e) {}

            var blockEvent = function(e) {
                e.stopImmediatePropagation();
            };
            ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'].forEach(function(evt) {
                document.addEventListener(evt, blockEvent, true);
                window.addEventListener(evt, blockEvent, true);
            });

            // 2. Hook MediaSession early (before any site script runs)
            var msHandlers = {};
            var capturedMeta = null;
            var lastActiveMedia = null;
            var hasEverPlayed = false;
            var lastSignature = '';
            var pendingAutoResumeUntil = 0;

            function pickBestArtwork(artworkList) {
                if (!artworkList || !artworkList.length) return '';
                var bestSrc = '';
                var bestScore = -1;
                for (var i = 0; i < artworkList.length; i++) {
                    var item = artworkList[i];
                    if (!item || !item.src) continue;
                    var src = String(item.src);
                    var score = 100;
                    if (item.sizes) {
                        var m = String(item.sizes).match(/(\d+)x(\d+)/i);
                        if (m) {
                            var dim = parseInt(m[1], 10) || 0;
                            score = dim <= 512 ? dim : (1024 - Math.min(dim, 1000));
                        }
                    }
                    if (score >= bestScore) {
                        bestScore = score;
                        bestSrc = src;
                    }
                }
                return bestSrc;
            }

            function captureMetaObject(meta) {
                if (!meta) {
                    capturedMeta = null;
                    return;
                }
                capturedMeta = {
                    title: meta.title ? String(meta.title).trim() : '',
                    artist: meta.artist ? String(meta.artist).trim() : '',
                    album: meta.album ? String(meta.album).trim() : '',
                    artwork: pickBestArtwork(meta.artwork)
                };
            }

            try {
                var proto = (typeof MediaSession !== 'undefined' && MediaSession.prototype)
                    ? MediaSession.prototype : null;

                if (proto && typeof proto.setActionHandler === 'function') {
                    var origProtoSet = proto.setActionHandler;
                    proto.setActionHandler = function(action, handler) {
                        if (handler) {
                            msHandlers[action] = handler;
                        } else {
                            delete msHandlers[action];
                        }
                        try { return origProtoSet.call(this, action, handler); } catch (e) {}
                    };
                } else if (navigator.mediaSession && navigator.mediaSession.setActionHandler) {
                    var origInstSet = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
                    navigator.mediaSession.setActionHandler = function(action, handler) {
                        if (handler) {
                            msHandlers[action] = handler;
                        } else {
                            delete msHandlers[action];
                        }
                        try { return origInstSet(action, handler); } catch (e) {}
                    };
                }

                if (proto) {
                    var desc = Object.getOwnPropertyDescriptor(proto, 'metadata');
                    if (desc && desc.configurable && typeof desc.set === 'function') {
                        Object.defineProperty(proto, 'metadata', {
                            configurable: true,
                            enumerable: true,
                            get: function() {
                                return desc.get ? desc.get.call(this) : null;
                            },
                            set: function(val) {
                                captureMetaObject(val);
                                try { desc.set.call(this, val); } catch (e) {}
                                setTimeout(function() { syncMediaState(true); }, 60);
                            }
                        });
                    }
                }
            } catch (e) {}

            // 3. Fast media element finder (with lazy Shadow DOM fallback)
            function getAllMedia() {
                var direct = Array.prototype.slice.call(document.querySelectorAll('video, audio'));
                if (direct.length > 0) return direct;

                var results = [];
                try {
                    var all = document.querySelectorAll('*');
                    for (var i = 0; i < all.length; i++) {
                        if (all[i].shadowRoot) {
                            var inner = all[i].shadowRoot.querySelectorAll('video, audio');
                            for (var j = 0; j < inner.length; j++) results.push(inner[j]);
                        }
                    }
                } catch (e) {}
                return results;
            }

            function findPrimaryMedia() {
                var list = getAllMedia();
                for (var i = 0; i < list.length; i++) {
                    var el = list[i];
                    if (!el.paused && !el.ended && el.readyState > 0) {
                        lastActiveMedia = el;
                        return el;
                    }
                }
                if (lastActiveMedia && document.contains(lastActiveMedia)) {
                    return lastActiveMedia;
                }
                return list.length > 0 ? list[0] : null;
            }

            // 4. Live metadata extraction (never stuck on stale SPA meta tags)
            function getMetaContent(selector) {
                var node = document.querySelector(selector);
                return node ? (node.getAttribute('content') || '').trim() : '';
            }

            function getTextFromSelectors(selectors) {
                for (var i = 0; i < selectors.length; i++) {
                    var el = document.querySelector(selectors[i]);
                    if (el && el.textContent) {
                        var t = el.textContent.trim();
                        if (t) return t;
                    }
                }
                return '';
            }

            function isYouTubeHost(host) {
                return host === 'youtube.com' ||
                    host.slice(-12) === '.youtube.com' ||
                    host === 'youtu.be';
            }

            function getYouTubeVideoId() {
                try {
                    var search = window.location.search || '';
                    var m = search.match(/[?&]v=([a-zA-Z0-9_-]{11})/);
                    if (m) return m[1];
                    var path = window.location.pathname || '';
                    var p = path.match(/\/(?:shorts|embed|live)\/([a-zA-Z0-9_-]{11})/);
                    if (p) return p[1];
                } catch (e) {}
                return '';
            }

            function cleanTitle(raw) {
                if (!raw) return '';
                var s = String(raw).trim();
                var suffixes = [' - YouTube Music', ' - YouTube', ' | SoundCloud'];
                for (var i = 0; i < suffixes.length; i++) {
                    var suf = suffixes[i];
                    if (s.length > suf.length && s.slice(-suf.length).toLowerCase() === suf.toLowerCase()) {
                        s = s.slice(0, -suf.length).trim();
                    }
                }
                return s;
            }

            function isGenericTitle(t, host) {
                if (!t) return true;
                var low = t.toLowerCase();
                return low === 'youtube' ||
                    low === 'youtube music' ||
                    low === 'music' ||
                    low === 'video' ||
                    low === 'player' ||
                    low === host.toLowerCase();
            }

            function extractMetadata(mediaEl) {
                var host = (window.location.hostname || '').replace(/^www\./i, '');
                var yt = isYouTubeHost(host);

                var liveMs = null;
                try {
                    if (navigator.mediaSession && navigator.mediaSession.metadata) {
                        liveMs = navigator.mediaSession.metadata;
                    }
                } catch (e) {}

                var title = '';
                var artist = '';
                var artwork = '';

                if (liveMs) {
                    if (liveMs.title) title = cleanTitle(liveMs.title);
                    if (liveMs.artist) artist = String(liveMs.artist).trim();
                    artwork = pickBestArtwork(liveMs.artwork);
                }

                if (!title && capturedMeta && capturedMeta.title) {
                    title = cleanTitle(capturedMeta.title);
                }
                if (!artist && capturedMeta && capturedMeta.artist) {
                    artist = capturedMeta.artist;
                }
                if (!artwork && capturedMeta && capturedMeta.artwork) {
                    artwork = capturedMeta.artwork;
                }

                if (yt) {
                    if (isGenericTitle(title, host)) {
                        title = cleanTitle(getTextFromSelectors([
                            'ytmusic-player-bar .title',
                            'h2.slim-video-information-title .yt-core-attributed-string',
                            'h2.slim-video-information-title',
                            'ytm-slim-video-metadata-section-renderer h2',
                            '.slim-video-metadata-header h2',
                            'h1.ytd-watch-metadata yt-formatted-string',
                            'h1.ytd-watch-metadata'
                        ]));
                    }
                    if (!artist || artist.toLowerCase() === host.toLowerCase()) {
                        artist = getTextFromSelectors([
                            'ytmusic-player-bar .byline a',
                            'ytmusic-player-bar .byline',
                            'ytm-slim-owner-renderer .slim-owner-channel-name',
                            '.slim-owner-icon-and-title .yt-core-attributed-string',
                            'ytm-video-owner-renderer .yt-core-attributed-string',
                            '.slim-owner-bylines .subhead',
                            '#owner #channel-name a'
                        ]);
                    }
                    if (!artwork) {
                        var vid = getYouTubeVideoId();
                        if (vid) artwork = 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
                    }
                }

                if (isGenericTitle(title, host) && mediaEl) {
                    title = cleanTitle(mediaEl.getAttribute('title') || mediaEl.getAttribute('aria-label') || '');
                }

                if (isGenericTitle(title, host)) {
                    title = cleanTitle(document.title);
                }

                if (isGenericTitle(title, host)) {
                    title = cleanTitle(getMetaContent('meta[property="og:title"]'));
                }

                if (!artist) {
                    artist = getMetaContent('meta[name="author"]') || host;
                }

                if (!artwork) {
                    if (mediaEl && mediaEl.poster) {
                        artwork = mediaEl.poster;
                    } else if (!yt) {
                        artwork = getMetaContent('meta[property="og:image"]');
                    }
                }

                if (artwork && artwork.indexOf('//') === 0) {
                    artwork = 'https:' + artwork;
                }

                return {
                    title: title || 'Playing media',
                    artist: artist || host,
                    artwork: artwork || '',
                    host: host
                };
            }

            function syncMediaState(force) {
                if (!window.NexusMediaBridge || !window.NexusMediaBridge.onMediaState) return;
                var media = findPrimaryMedia();
                if (!media) return;

                var isPlaying = !media.paused && !media.ended;
                if (isPlaying) {
                    hasEverPlayed = true;
                } else if (Date.now() < pendingAutoResumeUntil && media.readyState >= 2) {
                    // Auto-resume newly switched track in background if paused by browser policy
                    pendingAutoResumeUntil = 0;
                    try { media.play(); } catch (e) {}
                }

                if (!hasEverPlayed) return;

                var meta = extractMetadata(media);
                var sig = meta.title + '|' + meta.artist + '|' + meta.artwork + '|' + isPlaying + '|' + meta.host;
                if (!force && sig === lastSignature) return;
                lastSignature = sig;

                try {
                    window.NexusMediaBridge.onMediaState(
                        meta.title,
                        meta.artist,
                        meta.artwork,
                        meta.host,
                        isPlaying,
                        isSubFrame
                    );
                } catch (e) {}
            }

            window.__nexusMediaSync = syncMediaState;

            // Media lifecycle listeners
            document.addEventListener('play', function(e) {
                if (e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
                    lastActiveMedia = e.target;
                    hasEverPlayed = true;
                    syncMediaState(true);
                }
            }, true);

            ['playing', 'pause', 'ended', 'loadedmetadata', 'loadeddata', 'durationchange', 'emptied'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                    if (e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
                        if (evt === 'playing') {
                            lastActiveMedia = e.target;
                            hasEverPlayed = true;
                        }
                        syncMediaState(true);
                    }
                }, true);
            });

            // SPA route & <title> change detection
            function onRouteChanged() {
                capturedMeta = null;
                lastSignature = '';
                setTimeout(function() { syncMediaState(true); }, 300);
                setTimeout(function() { syncMediaState(true); }, 900);
                setTimeout(function() { syncMediaState(true); }, 1800);
            }

            try {
                var origPush = history.pushState;
                history.pushState = function() {
                    var res = origPush.apply(this, arguments);
                    onRouteChanged();
                    return res;
                };
                var origReplace = history.replaceState;
                history.replaceState = function() {
                    var res = origReplace.apply(this, arguments);
                    onRouteChanged();
                    return res;
                };
            } catch (e) {}

            window.addEventListener('popstate', onRouteChanged, true);
            window.addEventListener('hashchange', onRouteChanged, true);

            function observeTitleChanges() {
                try {
                    var target = document.querySelector('title') || document.head;
                    if (!target || typeof MutationObserver === 'undefined') return;
                    var obs = new MutationObserver(function() {
                        if (hasEverPlayed) syncMediaState(true);
                    });
                    obs.observe(target, { childList: true, subtree: true, characterData: true });
                } catch (e) {}
            }

            if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', observeTitleChanges, { once: true });
            } else {
                observeTitleChanges();
            }

            setInterval(function() {
                if (hasEverPlayed) syncMediaState(false);
            }, 1000);

            // 5. Cross-frame command forwarding (for embedded players in iframes)
            function broadcastToIframes(action) {
                try {
                    var frames = document.querySelectorAll('iframe');
                    for (var i = 0; i < frames.length; i++) {
                        if (frames[i].contentWindow) {
                            frames[i].contentWindow.postMessage({ __nexusCmd: action }, '*');
                        }
                    }
                } catch (e) {}
            }

            window.addEventListener('message', function(e) {
                if (e.data && typeof e.data.__nexusCmd === 'string') {
                    window.__nexusMediaControl(e.data.__nexusCmd);
                }
            });

            // 6. Smart Next / Previous / Play / Pause / Stop controller
            function clickFirstMatching(selectors) {
                for (var i = 0; i < selectors.length; i++) {
                    var nodes = document.querySelectorAll(selectors[i]);
                    for (var j = 0; j < nodes.length; j++) {
                        var btn = nodes[j];
                        if (!btn || btn.disabled) continue;
                        if (btn.getAttribute('aria-disabled') === 'true') continue;
                        if (typeof btn.click === 'function') {
                            btn.click();
                            return true;
                        }
                    }
                }
                return false;
            }

            function triggerYouTubeNav(isNext, media) {
                var host = (window.location.hostname || '').replace(/^www\./i, '');
                if (!isYouTubeHost(host)) return false;

                var startUrl = window.location.href;
                var player = document.getElementById('movie_player') ||
                    document.querySelector('.html5-video-player');

                if (isNext) {
                    if (player && typeof player.nextVideo === 'function') {
                        try { player.nextVideo(); } catch (e) {}
                    }
                    // On mobile YouTube outside a playlist, nextVideo() can be a no-op -> click Up Next item
                    setTimeout(function() {
                        if (window.location.href === startUrl) {
                            clickFirstMatching([
                                'ytm-compact-autoplay-renderer a[href*="/watch?v="]',
                                'ytm-compact-video-renderer a[href*="/watch?v="]',
                                'ytm-video-with-context-renderer a[href*="/watch?v="]',
                                'a.compact-media-item-image[href*="/watch?v="]',
                                'ytd-compact-video-renderer a#thumbnail[href*="/watch?v="]'
                            ]);
                        }
                    }, 350);
                    return true;
                } else {
                    if (media && media.currentTime > 5) {
                        try { media.currentTime = 0; } catch (e) {}
                        return true;
                    }
                    if (player && typeof player.previousVideo === 'function') {
                        try { player.previousVideo(); } catch (e) {}
                        setTimeout(function() {
                            if (window.location.href === startUrl && window.history.length > 1) {
                                try { window.history.back(); } catch (e) {}
                            }
                        }, 350);
                        return true;
                    }
                    if (window.location.pathname.indexOf('/watch') === 0 && window.history.length > 1) {
                        try { window.history.back(); } catch (e) {}
                        return true;
                    }
                }
                return false;
            }

            function switchSiblingMedia(isNext, current) {
                var list = getAllMedia();
                if (list.length < 2 || !current) return false;
                var idx = list.indexOf(current);
                if (idx === -1) return false;
                var nextIdx = isNext ? (idx + 1) : (idx - 1);
                if (nextIdx < 0 || nextIdx >= list.length) return false;
                try { current.pause(); } catch (e) {}
                lastActiveMedia = list[nextIdx];
                try {
                    list[nextIdx].currentTime = 0;
                    list[nextIdx].play();
                    return true;
                } catch (e) {
                    return false;
                }
            }

            function schedulePostNavSync() {
                setTimeout(function() { syncMediaState(true); }, 350);
                setTimeout(function() { syncMediaState(true); }, 1000);
                setTimeout(function() { syncMediaState(true); }, 2200);
            }

            window.__nexusMediaControl = function(action) {
                var media = findPrimaryMedia();
                var hasLocalControl = hasEverPlayed || !!media || Object.keys(msHandlers).length > 0;

                if (action === 'stop') {
                    getAllMedia().forEach(function(el) {
                        try { el.pause(); } catch (e) {}
                    });
                    broadcastToIframes('stop');
                    hasEverPlayed = false;
                    lastSignature = '';
                    return;
                }

                if (!hasLocalControl) {
                    broadcastToIframes(action);
                    return;
                }

                if (action === 'play') {
                    if (typeof msHandlers['play'] === 'function') {
                        try { msHandlers['play']({ action: 'play' }); } catch (e) {}
                    }
                    if (media && media.paused) {
                        try { media.play(); } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 200);
                    return;
                }

                if (action === 'pause') {
                    if (typeof msHandlers['pause'] === 'function') {
                        try { msHandlers['pause']({ action: 'pause' }); } catch (e) {}
                    }
                    if (media && !media.paused) {
                        try { media.pause(); } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 200);
                    return;
                }

                if (action === 'toggle') {
                    if (media && !media.paused && !media.ended) {
                        window.__nexusMediaControl('pause');
                    } else {
                        window.__nexusMediaControl('play');
                    }
                    return;
                }

                if (action === 'next') {
                    pendingAutoResumeUntil = Date.now() + 5000;
                    var handled = false;
                    if (typeof msHandlers['nexttrack'] === 'function') {
                        try {
                            msHandlers['nexttrack']({ action: 'nexttrack' });
                            handled = true;
                        } catch (e) {}
                    }
                    if (!handled) {
                        handled = clickFirstMatching([
                            'ytmusic-player-bar .next-button',
                            '.ytp-next-button',
                            '.skipControl__next',
                            'button[data-testid="control-button-skip-forward"]',
                            'button[aria-label*="Next track" i]',
                            'button[aria-label*="Next video" i]',
                            'button[aria-label*="Next song" i]',
                            'button[aria-label="Next" i]',
                            'button[title*="Next" i]',
                            'a[aria-label*="Next" i]',
                            '[class*="player" i] button[class*="next" i]',
                            '[class*="controls" i] button[class*="next" i]'
                        ]);
                    }
                    if (!handled) {
                        handled = triggerYouTubeNav(true, media);
                    }
                    if (!handled) {
                        handled = switchSiblingMedia(true, media);
                    }
                    if (!handled && media) {
                        try {
                            var target = media.currentTime + 10;
                            media.currentTime = isFinite(media.duration)
                                ? Math.min(media.duration, target) : target;
                        } catch (e) {}
                    }
                    broadcastToIframes('next');
                    schedulePostNavSync();
                    return;
                }

                if (action === 'prev') {
                    pendingAutoResumeUntil = Date.now() + 5000;
                    var handledPrev = false;
                    if (typeof msHandlers['previoustrack'] === 'function') {
                        try {
                            msHandlers['previoustrack']({ action: 'previoustrack' });
                            handledPrev = true;
                        } catch (e) {}
                    }
                    if (!handledPrev) {
                        handledPrev = clickFirstMatching([
                            'ytmusic-player-bar .previous-button',
                            '.ytp-prev-button',
                            '.skipControl__previous',
                            'button[data-testid="control-button-skip-back"]',
                            'button[aria-label*="Previous track" i]',
                            'button[aria-label*="Previous video" i]',
                            'button[aria-label*="Previous song" i]',
                            'button[aria-label="Previous" i]',
                            'button[title*="Previous" i]',
                            'a[aria-label*="Previous" i]',
                            '[class*="player" i] button[class*="prev" i]',
                            '[class*="controls" i] button[class*="prev" i]'
                        ]);
                    }
                    if (!handledPrev) {
                        handledPrev = triggerYouTubeNav(false, media);
                    }
                    if (!handledPrev) {
                        handledPrev = switchSiblingMedia(false, media);
                    }
                    if (!handledPrev && media) {
                        try {
                            media.currentTime = Math.max(0, media.currentTime - 10);
                        } catch (e) {}
                    }
                    broadcastToIframes('prev');
                    schedulePostNavSync();
                }
            };
        })();
    """

    fun buildControlCall(action: String): String {
        return "window.__nexusMediaControl && window.__nexusMediaControl('$action');"
    }
}
