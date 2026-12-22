package com.sudantha1.nexus.privacy

object AdShieldJs {

    const val SCRIPT: String = """
        (function() {
            if (window.__nexusAdShieldInstalled) return;
            window.__nexusAdShieldInstalled = true;

            function isShieldActive() {
                try {
                    return !!(window.NexusAdShield && window.NexusAdShield.isShieldEnabled());
                } catch (e) {
                    return false;
                }
            }

            function isPopupBlockActive() {
                try {
                    return !!(window.NexusAdShield && window.NexusAdShield.isPopupBlockEnabled());
                } catch (e) {
                    return false;
                }
            }

            function isBlockedHref(href) {
                if (!href) return false;
                try {
                    return !!(window.NexusAdShield && window.NexusAdShield.shouldBlockUrl(String(href)));
                } catch (e) {
                    return false;
                }
            }

            function notifyBlocked() {
                try {
                    if (window.NexusAdShield && window.NexusAdShield.onPopupOrAdBlocked) {
                        window.NexusAdShield.onPopupOrAdBlocked();
                    }
                } catch (e) {}
            }

            var BAD_PATTERN = /(1xbet|1xlite|melbet|mostbet|linebet|megapari|betwinner|paripesa|pin-up|truepass|refpa|popads|popcash|adsterra|propellerads|monetag|onclickmax|onclickalgo|clickadu|hilltopads|exoclick|juicyads)/i;

            // 1. Kill JS window.open() popups & pop-unders
            var origOpen = window.open;
            window.open = function(url, target, features) {
                if (isPopupBlockActive()) {
                    var u = url ? String(url).trim() : '';
                    if (!u || u === 'about:blank' || BAD_PATTERN.test(u) || isBlockedHref(u)) {
                        notifyBlocked();
                        return { closed: false, focus: function(){}, blur: function(){}, close: function(){}, location: {} };
                    }
                    // Block cross-origin JS popups even on user click
                    try {
                        var parsed = new URL(u, window.location.href);
                        var curHost = window.location.hostname.replace(/^www\./i, '');
                        var tgtHost = parsed.hostname.replace(/^www\./i, '');
                        if (tgtHost && tgtHost !== curHost) {
                            notifyBlocked();
                            return { closed: false, focus: function(){}, blur: function(){}, close: function(){}, location: {} };
                        }
                    } catch (e) {
                        notifyBlocked();
                        return { closed: false, focus: function(){}, blur: function(){}, close: function(){}, location: {} };
                    }
                }
                return origOpen ? origOpen.apply(window, arguments) : null;
            };

            // 2. Capture-phase click guard (kills hijacked links & invisible overlay traps)
            document.addEventListener('click', function(e) {
                if (!isShieldActive()) return;
                var node = e.target;
                while (node && node !== document.documentElement) {
                    if (node.tagName === 'A' && node.href) {
                        if (BAD_PATTERN.test(node.href) || isBlockedHref(node.href)) {
                            e.preventDefault();
                            e.stopImmediatePropagation();
                            notifyBlocked();
                            return false;
                        }
                        break;
                    }
                    node = node.parentElement;
                }
            }, true);

            // 3. Cosmetic CSS rules (sticky betting banners, TruePass, ad slots)
            function injectCosmeticCss() {
                if (!isShieldActive() || document.getElementById('__nexus_cosmetic_css')) return;
                var style = document.createElement('style');
                style.id = '__nexus_cosmetic_css';
                style.textContent = [
                    'ins.adsbygoogle, [id^="google_ads_"], [id^="div-gpt-ad"],',
                    '[id*="truepass" i], [class*="truepass" i], iframe[src*="truepass" i],',
                    'a[href*="melbet" i], a[href*="1xbet" i], a[href*="1xlite" i],',
                    'a[href*="mostbet" i], a[href*="linebet" i], a[href*="betwinner" i], a[href*="refpa" i],',
                    'img[src*="melbet" i], img[src*="1xbet" i], img[alt*="melbet" i], img[alt*="1xbet" i],',
                    '[class*="sticky-ad" i], [id*="sticky-ad" i], [class*="floating-ad" i], [id*="floating-ad" i],',
                    '[class*="popunder" i], [id*="popunder" i], .ad-banner, .ads-banner, .bottom-ad',
                    '{ display: none !important; visibility: hidden !important; pointer-events: none !important; height: 0 !important; max-height: 0 !important; }'
                ].join(' ');
                (document.head || document.documentElement).appendChild(style);
            }

            // 4. Smart DOM Cleaner (removes fixed bottom ad bars, TruePass modals & click-hijack layers)
            var cleanScheduled = false;
            function cleanAdElements() {
                cleanScheduled = false;
                if (!isShieldActive()) return;
                injectCosmeticCss();

                var vw = window.innerWidth || 360;
                var vh = window.innerHeight || 640;

                // Hide parent containers of betting/ad links or images if fixed/sticky
                var badNodes = document.querySelectorAll(
                    'a[href*="melbet" i], a[href*="1xbet" i], a[href*="1xlite" i], a[href*="mostbet" i], a[href*="refpa" i], img[src*="melbet" i], img[src*="1xbet" i]'
                );
                for (var i = 0; i < badNodes.length; i++) {
                    var el = badNodes[i];
                    var container = el;
                    for (var step = 0; step < 4 && container && container.parentElement && container.parentElement !== document.body; step++) {
                        var cs = window.getComputedStyle(container);
                        if (cs.position === 'fixed' || cs.position === 'sticky') {
                            container.style.setProperty('display', 'none', 'important');
                            break;
                        }
                        container = container.parentElement;
                    }
                    el.style.setProperty('display', 'none', 'important');
                }

                // Scan fixed/overlay modals (TruePass, transparent click-traps, sticky bottom ads)
                var all = document.body ? document.body.querySelectorAll('div, section, aside, iframe') : [];
                var limit = Math.min(all.length, 350);
                for (var j = 0; j < limit; j++) {
                    var box = all[j];
                    if (box.dataset && box.dataset.nexusCleaned) continue;
                    var style = window.getComputedStyle(box);
                    if (style.display === 'none' || style.visibility === 'hidden') continue;
                    var pos = style.position;
                    if (pos !== 'fixed' && pos !== 'absolute') continue;

                    var z = parseInt(style.zIndex, 10) || 0;
                    var rect = box.getBoundingClientRect();
                    if (rect.width === 0 || rect.height === 0) continue;

                    // Case A: TruePass or betting modal popup
                    var txt = (box.innerText || '').slice(0, 260);
                    var html = (box.innerHTML || '').slice(0, 600);
                    if (/create my truepass|truepass|melbet|1xbet|1xlite|welcome bonus/i.test(txt) ||
                        BAD_PATTERN.test(html)) {
                        if (rect.height < vh * 0.96 || z >= 50) {
                            box.style.setProperty('display', 'none', 'important');
                            if (box.dataset) box.dataset.nexusCleaned = '1';
                            notifyBlocked();
                            continue;
                        }
                    }

                    // Case B: Transparent full-screen click-hijack overlay (no video inside)
                    if (z >= 999 && rect.width >= vw * 0.75 && rect.height >= vh * 0.65) {
                        var op = parseFloat(style.opacity);
                        var isTransparent = op < 0.05 ||
                            style.backgroundColor === 'rgba(0, 0, 0, 0)' ||
                            style.backgroundColor === 'transparent';
                        if (isTransparent && !box.querySelector('video, audio, input, form')) {
                            if (txt.trim().length < 5) {
                                box.style.setProperty('display', 'none', 'important');
                                box.style.setProperty('pointer-events', 'none', 'important');
                                if (box.dataset) box.dataset.nexusCleaned = '1';
                                notifyBlocked();
                            }
                        }
                    }
                }
            }

            function scheduleClean() {
                if (cleanScheduled) return;
                cleanScheduled = true;
                if (typeof requestAnimationFrame === 'function') {
                    requestAnimationFrame(cleanAdElements);
                } else {
                    setTimeout(cleanAdElements, 100);
                }
            }

            function startObserver() {
                injectCosmeticCss();
                scheduleClean();
                setTimeout(scheduleClean, 700);
                setTimeout(scheduleClean, 1800);
                try {
                    if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                        var obs = new MutationObserver(scheduleClean);
                        obs.observe(document.documentElement, { childList: true, subtree: true });
                    }
                } catch (e) {}
            }

            if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', startObserver, { once: true });
            } else {
                startObserver();
            }
        })();
    """
}
