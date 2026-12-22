package com.sudantha1.nexus.media

object MediaBridgeJs {

    const val SCRIPT: String = """
        (function() {
            if (window.__nexusMediaInstalled) {
                if (window.__nexusMediaSync) window.__nexusMediaSync(false);
                return;
            }
            window.__nexusMediaInstalled = true;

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

            var msHandlers = {};
            try {
                if (navigator.mediaSession && navigator.mediaSession.setActionHandler) {
                    var origSet = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
                    navigator.mediaSession.setActionHandler = function(action, handler) {
                        msHandlers[action] = handler;
                        try { return origSet(action, handler); } catch (e) {}
                    };
                }
            } catch (e) {}

            var lastActiveMedia = null;
            var hasEverPlayed = false;
            var lastSignature = '';

            function getAllMedia() {
                return Array.prototype.slice.call(document.querySelectorAll('video, audio'));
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

            function getMetaContent(selector) {
                var node = document.querySelector(selector);
                return node ? (node.getAttribute('content') || '').trim() : '';
            }

            function cleanTitle(raw) {
                if (!raw) return '';
                return raw.replace(/\s*-\s*YouTube$/i, '').trim();
            }

            function extractMetadata(mediaEl) {
                var host = (window.location.hostname || '').replace(/^www\./i, '');
                var ms = (navigator.mediaSession && navigator.mediaSession.metadata)
                    ? navigator.mediaSession.metadata : null;

                var title = '';
                var artist = '';
                var artwork = '';

                if (ms) {
                    if (ms.title) title = String(ms.title).trim();
                    if (ms.artist) artist = String(ms.artist).trim();
                    if (ms.artwork && ms.artwork.length > 0) {
                        var best = ms.artwork[ms.artwork.length - 1];
                        if (best && best.src) artwork = String(best.src);
                    }
                }

                if (!title) {
                    title = cleanTitle(getMetaContent('meta[property="og:title"]') || document.title || host);
                } else {
                    title = cleanTitle(title);
                }

                if (!artist) {
                    var ytOwner = document.querySelector(
                        'ytm-slim-owner-renderer .slim-owner-channel-name, ytm-video-owner-renderer .yt-core-attributed-string, .slim-owner-bylines .subhead'
                    );
                    artist = (ytOwner && ytOwner.textContent)
                        ? ytOwner.textContent.trim()
                        : (getMetaContent('meta[name="author"]') || host);
                }

                if (!artwork) {
                    if (mediaEl && mediaEl.poster) {
                        artwork = mediaEl.poster;
                    } else {
                        artwork = getMetaContent('meta[property="og:image"]');
                    }
                }

                if (artwork && artwork.indexOf('//') === 0) {
                    artwork = 'https:' + artwork;
                }

                return { title: title || 'Playing media', artist: artist || host, artwork: artwork || '', host: host };
            }

            function syncMediaState(force) {
                if (!window.NexusMediaBridge || !window.NexusMediaBridge.onMediaState) return;
                var media = findPrimaryMedia();
                if (!media) return;

                var isPlaying = !media.paused && !media.ended;
                if (isPlaying) hasEverPlayed = true;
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
                        isPlaying
                    );
                } catch (e) {}
            }

            window.__nexusMediaSync = syncMediaState;

            document.addEventListener('play', function(e) {
                if (e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
                    lastActiveMedia = e.target;
                    hasEverPlayed = true;
                    syncMediaState(true);
                }
            }, true);

            ['pause', 'ended', 'loadedmetadata', 'emptied'].forEach(function(evt) {
                document.addEventListener(evt, function(e) {
                    if (e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
                        syncMediaState(true);
                    }
                }, true);
            });

            setInterval(function() {
                if (hasEverPlayed) syncMediaState(false);
            }, 1500);

            function clickFirstMatching(selectors) {
                for (var i = 0; i < selectors.length; i++) {
                    var btn = document.querySelector(selectors[i]);
                    if (btn && typeof btn.click === 'function') {
                        btn.click();
                        return true;
                    }
                }
                return false;
            }

            window.__nexusMediaControl = function(action) {
                var media = findPrimaryMedia();
                if (action === 'stop') {
                    getAllMedia().forEach(function(el) {
                        try { el.pause(); } catch (e) {}
                    });
                    hasEverPlayed = false;
                    lastSignature = '';
                    return;
                }
                if (action === 'play') {
                    if (typeof msHandlers['play'] === 'function') {
                        try { msHandlers['play'](); } catch (e) {}
                    } else if (media) {
                        try { media.play(); } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 250);
                    return;
                }
                if (action === 'pause') {
                    if (typeof msHandlers['pause'] === 'function') {
                        try { msHandlers['pause'](); } catch (e) {}
                    } else if (media) {
                        try { media.pause(); } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 250);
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
                    if (typeof msHandlers['nexttrack'] === 'function') {
                        try { msHandlers['nexttrack'](); } catch (e) {}
                    } else if (!clickFirstMatching([
                        '.ytp-next-button',
                        'button[aria-label*="Next" i]',
                        'a[aria-label*="Next" i]'
                    ]) && media) {
                        try {
                            var target = media.currentTime + 10;
                            media.currentTime = isFinite(media.duration)
                                ? Math.min(media.duration, target) : target;
                        } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 500);
                    return;
                }
                if (action === 'prev') {
                    if (typeof msHandlers['previoustrack'] === 'function') {
                        try { msHandlers['previoustrack'](); } catch (e) {}
                    } else if (!clickFirstMatching([
                        '.ytp-prev-button',
                        'button[aria-label*="Previous" i]',
                        'a[aria-label*="Previous" i]'
                    ]) && media) {
                        try {
                            media.currentTime = Math.max(0, media.currentTime - 10);
                        } catch (e) {}
                    }
                    setTimeout(function() { syncMediaState(true); }, 500);
                }
            };
        })();
    """

    fun buildControlCall(action: String): String {
        return "window.__nexusMediaControl && window.__nexusMediaControl('$action');"
    }
}
