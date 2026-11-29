/**
 * Shared constants for the VOID Safari extension.
 */

export const MESSAGE = {
  getState: 'void:get-state',
  state: 'void:state',
  recordEvents: 'void:record-events',
  setPaused: 'void:set-paused',
  reportIssue: 'void:report-issue',
  refreshRules: 'void:refresh-rules',
  statsUpdate: 'void:stats-update',
  settingsChanged: 'void:settings-changed',
};

export const DEFAULT_SETTINGS = {
  protectionEnabled: true,
  cosmeticFilteringEnabled: true,
  heuristicDetectionEnabled: true,
  cleanupContainersEnabled: true,
  aggressiveness: 'balanced',
  hideNotificationBadge: false,
  customRules: '',
  pausedDomains: [],
  networkFilteringEnabled: true,
};

export const HEURISTIC_THRESHOLDS = {
  strict: 0.48,
  balanced: 0.62,
  conservative: 0.9,
};

/** Elements that must never be removed by the cleanup engine. */
export const PROTECTED_TAGS = new Set([
  'HTML', 'BODY', 'MAIN', 'ARTICLE', 'HEADER', 'FOOTER', 'NAV', 'FORM',
  'VIDEO', 'AUDIO', 'CANVAS', 'INPUT', 'BUTTON', 'SELECT', 'TEXTAREA',
]);

/** Ad-serving hosts used by the heuristic engine. Kept small on purpose: the
 * network engine owns the long list, this is a signal for DOM inspection. */
export const AD_HOSTS = [
  'doubleclick.net',
  'googlesyndication.com',
  'googleadservices.com',
  'adnxs.com',
  'adsrvr.org',
  'rubiconproject.com',
  'pubmatic.com',
  'openx.net',
  'criteo.com',
  'criteo.net',
  'taboola.com',
  'outbrain.com',
  'amazon-adsystem.com',
  'adsafeprotected.com',
  'moatads.com',
  'teads.tv',
  'spotx.tv',
  'smartadserver.com',
  'casalemedia.com',
  '33across.com',
  'sharethrough.com',
  'mgid.com',
  'revcontent.com',
  'adform.net',
  'zedo.com',
  'gumgum.com',
  'triplelift.com',
  'indexexchange.com',
];

export const AD_PATH_PATTERNS = [
  '/ads/',
  '/adserver/',
  '/adservice/',
  '/pagead/',
  '/gampad/',
  '/pubads/',
  '/adframe/',
  '/adbox/',
  '/banner/',
  '/sponsored/',
  '/prebid',
  '/vast.xml',
  '/vmap.xml',
];

/** Tokens that strongly indicate advertising when found in id/class/data-*. */
export const AD_TOKENS = [
  'advertisement', 'advertising', 'advert', 'ad-slot', 'ad_slot', 'adslot',
  'adunit', 'ad-unit', 'adcontainer', 'ad-container', 'ad-wrapper',
  'adwrapper', 'ad-banner', 'adbanner', 'ad-leaderboard', 'ad-rectangle',
  'ad-skyscraper', 'ad-placeholder', 'adsbygoogle', 'google-ads', 'googlead',
  'dfp-ad', 'gpt-ad', 'div-gpt-ad', 'native-ad', 'sponsored', 'sponsor',
  'promoted', 'paid-content', 'partner-content', 'taboola', 'outbrain',
  'zergnet', 'revcontent', 'adzone', 'ad-zone', 'adsense', 'adserver',
  'promo', 'promotion', 'sponsored-content', 'ad-rect', 'adbox',
];

/** Tokens that indicate legitimate content even when an ad token is present. */
export const CONTENT_TOKENS = [
  'article', 'content', 'comment', 'story', 'post-body', 'entry-content',
  'newsletter', 'search-results', 'product-gallery', 'player', 'video-player',
  'cookie', 'consent', 'login', 'signin', 'checkout', 'cart',
];

export const SPONSORED_TEXT = [
  'sponsored', 'advertisement', 'advertising', 'promoted', 'paid post',
  'publicité', 'annonce', 'anzeige', 'werbung', 'publicidad', 'anuncio',
  'sponsorizzato', 'reclame', 'advertorial',
];
