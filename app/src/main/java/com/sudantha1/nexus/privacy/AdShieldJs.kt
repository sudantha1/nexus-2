package com.sudantha1.nexus.privacy

object AdShieldJs {

    const val SCRIPT: String = """
        (function() {
            if (window.__nexusPopupGuardInstalled) return;
            window.__nexusPopupGuardInstalled = true;

            function isPopupBlockActive() {
                try {
                    return !!(window.NexusAdShield && window.NexusAdShield.isPopupBlockEnabled());
                } catch (e) {
                    return false;
                }
            }

            function notifyPopupBlocked() {
                try {
                    if (window.NexusAdShield && window.NexusAdShield.onPopupBlocked) {
                        window.NexusAdShield.onPopupBlocked();
                    }
                } catch (e) {}
            }

            // Only block automatic script popups; allow genuine user-tapped buttons
            var origOpen = window.open;
            window.open = function(url, target, features) {
                if (isPopupBlockActive()) {
                    try {
                        if (navigator.userActivation && !navigator.userActivation.isActive) {
                            notifyPopupBlocked();
                            return null;
                        }
                    } catch (e) {}
                }
                return origOpen ? origOpen.apply(window, arguments) : null;
            };
        })();
    """
}
