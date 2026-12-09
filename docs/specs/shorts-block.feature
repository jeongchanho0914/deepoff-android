Feature: Precise short-form blocking, URL normalization and in-app browsers
  Each scenario title is the name of the JUnit test that proves it
  (app/src/test/java/pony/tothemoon/core/web/).

  # ---- URL normalization (UrlNormalizerTest) ----
  Scenario: scheme, www, m, case, port, userinfo and trailing dot are removed
  Scenario: query and fragment never change the match
  Scenario: dot segments and repeated slashes are resolved
  Scenario: percent-encoded and double-encoded paths are decoded
  Scenario: percent-encoded and full-width hosts are decoded
  Scenario: internationalized hosts become punycode
  Scenario: country second-level domains keep their registrable domain
  Scenario: a public suffix alone is not a valid rule
  Scenario: path rule matches mobile host and deeper paths but not a different path
  Scenario: path rule does not match a longer first segment
  Scenario: host rule matches subdomains but not look-alike hosts
  Scenario: backslashes tabs and view-source prefix do not bypass
  Scenario: normalization is idempotent for 500 seeded random urls
  Scenario: decorated variants of one url all normalize identically for 500 seeded random urls
  Scenario: rule matching follows segment prefixes for 500 seeded random urls
  Scenario: random garbage never throws and never yields an invalid host

  # ---- Short-form URL rules (ShortFormUrlRulesTest) ----
  Scenario: youtube shorts urls are blocked on every host spelling
  Scenario: normal youtube urls stay allowed
  Scenario: instagram reels are blocked but feed and direct messages stay allowed
  Scenario: tiktok is blocked on the whole domain including subdomains and country domains
  Scenario: naver clip and facebook reels are blocked by url
  Scenario: platforms that are switched off never match

  # ---- Browser and in-app browser surfaces (BrowserSurfacesTest) ----
  Scenario: webapk packages are treated as browsers
  Scenario: custom tabs run in the provider browser package
  Scenario: in-app browser needs a visible web view before urls are read
  Scenario: kakaotalk chat with a link is not treated as a browser
  Scenario: url is read from the known address bar id
  Scenario: url is read from a toolbar text node when the id is unknown
  Scenario: url text inside the web content is ignored
  Scenario: address bar being edited is not read
  Scenario: incognito does not suppress url inspection

  # ---- Short-form screens (ShortFormScreenDetectorTest) ----
  Scenario: youtube shorts player is detected by its strong view id
  Scenario: youtube shorts player is detected after the strong id is renamed
  Scenario: youtube home feed with a shorts shelf is allowed
  Scenario: youtube watch page is allowed
  Scenario: instagram reels viewer is detected
  Scenario: instagram feed and direct messages are allowed
  Scenario: instagram reels tab is detected after the viewer id is renamed
  Scenario: tiktok is blocked on every screen
  Scenario: naver clip tab inside the naver app is detected but search is allowed
  Scenario: facebook reels are detected but the news feed is allowed
  Scenario: offscreen nodes do not count
  Scenario: a package of another platform never matches

  # ---- Emulator-only (named in the check evidence, not unit-testable) ----
  Scenario: shorts are blocked inside the real apps and in-app browsers
