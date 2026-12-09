# Short-form blocking, URL matching and in-app browsers

Spec: `docs/specs/shorts-block.feature`. Every scenario title is the name of a JUnit test in `app/src/test/java/pony/tothemoon/core/web/`. The decisions live in pure Kotlin under `core/web/`; `LockAccessibilityService` only copies the screen into a `ScreenSnapshot` and acts on the answer.

## URL normalization (`UrlNormalizer`)

`UrlNormalizer.normalize(raw)` is the single place that turns address-bar text or a block-list entry into `NormalizedUrl(host, registrableDomain, segments)`:

- lowercases, strips the scheme, userinfo, port, trailing dots and `www.` / `m.` / `mobile.` prefixes (never down to a bare public suffix);
- decodes percent-encoding in host and path (repeatedly, so `%2573` works), full-width characters (NFKC) and IDN hosts (punycode);
- drops query and fragment, turns `\` into `/`, ignores tab/newline, removes `;params`, and resolves `.`, `..` and `//` in the path;
- returns null for search text, `javascript:`-style schemes, IPv6 literals, and hosts that are only a public suffix (`co.kr`). The registrable domain uses a small built-in subset of the Public Suffix List (Korean, UK, Japanese, Australian and other common second-level suffixes), not the full list.

`UrlNormalizer.matches(url, rule)`: a host-only rule (`youtube.com`) matches that registrable domain and its subdomains; a path rule (`youtube.com/shorts`) needs the same host (after prefix stripping) and its path segments as a prefix, so `/shortsx` and `/watch` do not match. `WebsiteBlockStore.isUrlBlocked`, the linked-app domain check and the short-form URL check all use it. Stored rules keep their old `host` / `host/path` string form.

## Short-form URLs (`ShortFormUrlRules`)

YouTube `youtube.com/shorts`, Instagram `instagram.com/reels` and `/reel`, TikTok the whole `tiktok.com` domain, Naver Clip `clip.naver.com`, Facebook `facebook.com/reel`, `/reels` and `fb.watch`. The Naver Clip and Facebook addresses are best effort and unverified against the live sites.

## Where URLs are read (`BrowserSurfaces`)

The address is read in browsers, in Chrome/Samsung WebAPK PWAs (`org.chromium.webapk.*`) and in Custom Tabs (they run inside the provider browser's package). KakaoTalk, Instagram, Facebook, Messenger, Naver Band, LINE, X, LinkedIn, Pinterest and the Naver and Daum cafe apps are in-app browsers: their address is read only while a web view covers the screen or the activity name looks like an in-app browser, so a link in a chat message is never mistaken for a page. Text inside web content is never used as the address. Incognito and secret tabs use the same packages and are inspected exactly like normal tabs; the incognito blocker only adds a back action.

Known limit: Custom Tabs and some in-app browsers show only the host in their bar, so path rules such as `youtube.com/shorts` cannot match there. Host rules, and the in-app screen detector below for native apps, still apply.

## Short-form screens (`ShortFormScreenDetector`)

A screen is blocked when weighted signals reach 3: a known player view id (3), a full-screen container whose id contains a platform keyword such as `reel`, `clips`, `shorts` (2), three or more distinct keyword ids (1), a selected Shorts/Reels/Clip tab at the top or bottom of the screen (1). A renamed pager id therefore still matches through the tab and the container; the YouTube home shelf, a watch page, the Instagram feed and DMs, the Naver search page and the Facebook news feed score below the threshold. TikTok is blocked on every screen. The view ids come from earlier app versions and could not be re-checked against the current store builds.
