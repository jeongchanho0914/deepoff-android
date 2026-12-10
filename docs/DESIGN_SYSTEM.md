# Design system (Compose)

The approved design is the HTML mockup and its implementer spec `DESIGN.md` (final, 2026-12-09), kept outside this repository by the mission. This page says where each part of that spec lives in the app and how to use it. Screens are rebuilt on top of it in a later step; until then the old screens use the compatibility layer described at the end.

## Where things are

| Part | Code |
|---|---|
| Colour tokens (3 palettes × dark/light), contrast math | `ui/theme/DeepOffTokens.kt`, `ui/theme/ColorMath.kt` |
| Theme settings (palette, mode, card shape, reduce transparency) | `ui/theme/ThemeSettings.kt`, stored by `AppSettingPreference.themeSettingsFlow` / `setThemeSettings` |
| Theme entry point and `DeepOff.colors / type / motion / glassMode / settings` | `ui/theme/DeepOffTheme.kt` |
| Fonts and type scale | `ui/theme/Type.kt`, `res/font/`, licences in `assets/licenses/` |
| Glass, shapes, backdrop wash | `ui/theme/Glass.kt`, `ui/theme/GlassPolicy.kt` |
| Motion curves, durations, springs, reduce motion | `ui/theme/Motion.kt`, `ui/theme/MotionPolicy.kt` |
| Components | `ui/components/` |
| Debug gallery (debug builds only) | `app/src/debug/.../debug/DesignGalleryActivity.kt` |

## Theme

Wrap a screen in `DeepOffTheme(settings)`. It resolves:

- **Colours**: `DeepOffTokens.of(palette, dark)`. `ThemeMode.SYSTEM` (the default) follows the system dark setting. Text on the accent is the palette's ink for Vermillion and Purple and white for Blue. The accent used as small text or a thin mark is `accentText` (`--vt`), which stays at or above 4.5:1 on the ground in every palette and mode (Blue on black uses `#667CFD`).
- **Glass mode**: `GlassMode.BLUR` on API 31+; `GlassMode.SOLID` on API 28–30, with 투명도 줄이기 on, or with battery saver on.
- **Motion**: the system animator scale. At 0 ("Remove animations") every spec snaps and the character stops its idle loops. Compose already scales its own animation durations by the animator scale, so the specs use the base durations.
- It also provides the old `LocalDeepOffPalette` and a Material colour scheme built from the tokens.

Stored keys in the app-settings DataStore: `theme_palette`, `theme_mode`, `home_card_shape`, `reduce_transparency`. When `theme_mode` was never written, the old `dark_theme_enabled` switch decides (on → dark, off → light); with neither, the mode is system. The old settings switch now also writes `theme_mode`.

## Fonts

Pretendard Variable (UI text) and Inter Tight (numbers, timers, Latin display) are bundled as variable TrueType in `res/font/` and selected by weight with `FontVariation` (API 26+). They are the mockup's woff2 files decompressed to TrueType without changing glyphs. Both are under the SIL Open Font License; the licence texts ship in `assets/licenses/`. Compose cannot chain two families per glyph the way the CSS stack does, so UI text uses Pretendard (its Latin comes from Inter) and numbers use Inter Tight. Timers use tabular figures (`DeepOffType.timer`, `TextStyle.tabular()`). The two fonts add about 6.8 MB to the APK.

## Glass

- `GlassBackdrop { … }` draws the ground and the colour wash (four radial blobs). In blur mode the wash is blurred with a RenderEffect. The wash is static, so the blurred layer is drawn once and cached.
- `Modifier.glass(glassStyle(raised, hero, solid), shape)` or `GlassSurface { … }` gives a frosted layer: a soft shadow, a translucent fill (or the solid `--glass-solid` in solid mode), an optional hero wash gradient, and the 1 dp rim light.
- Pass `solid = true` for anything that moves under the finger (the front card of the stack), because blur must not run on moving content.
- Keep three glass layers or fewer on screen (`GlassPolicy.MAX_LAYERS`).

Not done: the glass does not blur the screen content behind it. Compose 1.7 has no backdrop filter, so the frost comes from the blurred wash under a translucent fill, as the Android notes in `DESIGN.md` allow.

## Components (`ui/components/`)

| Component | Notes |
|---|---|
| `Character(variant, stage, live, sleeping, praise, glance)` | 10 variants (`CharacterCatalog`), eyes only. `live = false` draws a still avatar. The eyes follow device tilt (`rememberDeviceTilt`): the game rotation vector, or the accelerometer as a fallback, at `SENSOR_DELAY_UI`. The sensor is registered only while the character is composed, the screen is on and the lifecycle is RESUMED. For 2.5 s after a touch on the character the eyes follow the finger instead. Each character registers its own listener, so screens should show one live character at a time. Stages 0–4 (`MoodStages`, `EmotionVisuals`; which stage applies comes from `core/usage/EmotionEngine`, pass `EmotionState.stage.level`) bring warming colour, narrower slanted eyes, tremble, steam, vein, flames, heat haze, glow and squash-stretch, all clipped to the composable's bounds. `Modifier.angerShake(stage)` shakes the card on each 폭발 bang. Reduce motion gives a still pose. |
| `CardStack(items, state, cardHeight)` | The front-facing 3D stack. A drag tilts the front card by at most 8°. A tap, a long drag or a fling swaps it; a cancelled gesture springs back. `CardStackState.bringToFront` is the path for the tab row and for TalkBack, which also gets a "다음 카드" action. |
| `ToastStack(items, onDismiss)` | Three toasts show collapsed with a 14 dp peek; a tap opens the list. Everything moves on one spring (380/34). Dismissing slides the toast out in 220 ms. |
| `WheelSheet` / `DurationWheel` / `WheelColumn` + `DurationWheelState`, `WheelMath` | The 시간/분 wheel picker (version B: no band, 56 sp centre digits in the accent text colour, ≈33 sp neighbours curving away on a 22° drum, 54 dp rows, unit labels on the digits' baseline). Drag 1:1, fling + snap (`pos + v·380 ms`, 220–1100 ms ease-out), the hours wheel stops at its ends with a 0.35 rubber band, the minutes wheel loops, tap a neighbour to jump, a tick (pulse + `CLOCK_TICK` haptic) per step. Past the maximum the minutes settle back (24시간 → 00). Quick chips (the lock sheet adds 하루). A value outside the range shows the reason, and 완료 stays disabled. 취소 is text only and 완료 is twice its width (`.drow`); the lock sheet's title is 직접 정하기. The sheet state only takes settled or outside values (`WheelGoal`); the numbers a wheel passes feed the live end line only. Keys: ↑/↓ ±1, PgUp/PgDn ±5, Home/End (hours), Enter, Esc. TalkBack: each wheel is an adjustable node ("2시간"), swipe up/down moves one item. Reduce motion: no fling and no pulse. Ranges: lock 1분–24시간, emergency wait 5분–3시간, daily and app goals up to 12시간, alarm time of day. |
| `FloatingTabBar` | Five icon tabs with a sliding glass indicator, plus the round 바로 잠그기 button, 8 dp above the navigation bar. Screens leave `TabBarDefaults.ContentBottomPadding` (132 dp) at the bottom. |
| `ListGroup`, `ListRow`, `ListDivider`, `RowIconTile` | Toss-style settings rows. A row can end in a value, a chevron, a check or a switch. `below` stacks a control under the row header. |
| `SegmentedControl`, `DeepOffChip`, `TimeChip`, `DeepOffSwitch`, `PrimaryButton`, `GlassButton`, `TextActionButton`, `RoundGlassButton` | Chips and segments give a light haptic tick when they change. |

Every component file has `@Preview`s that use `PreviewSurface`.

## Debug gallery

Debug builds include `DesignGalleryActivity`, which shows the theme controls and every component. Its intent extras write the real theme settings:

```sh
adb shell am start -n pony.tothemoon.focusguard/pony.tothemoon.focusguard.debug.DesignGalleryActivity \
  --es palette purple --es mode light --es section characters
```

| Extra | Values |
|---|---|
| `palette` | `vermillion`, `purple`, `blue` |
| `mode` | `system`, `dark`, `light` |
| `card` | `1`, `2`, `3` |
| `reduce` | `true`, `false` |
| `section` | `all`, `theme`, `characters`, `stages`, `cards`, `toasts`, `wheel`, `list`, `controls` |
| `stage` | `0`–`4` (the large character) |
| `sheet` | `true` opens the wheel sheet |

## App screens (`ui/screens/`)

`MainActivity` shows `DeepOffAppShell` after onboarding and sign-in: five tabs under `FloatingTabBar` (홈 · 예약 · 차단 · 친구 · 설정) and, above them, 프로필, 사용 목표, 알람 and 알람 보내기. The screen rules live in pure models under `ui/screens/model/` with JVM tests (`docs/specs/ui-screens.feature`); the composables only draw them.

| Screen | File | Mockup |
|---|---|---|
| 홈 (card stack 사용 · 기록 · character · 잠그기, 이번 주, 막은 것) | `HomeScreen.kt`, `HomeCardsUi.kt` | `home.html` |
| Lock-confirm sheet (before every manual lock, DESIGN.md §9) | `LockConfirmSheet.kt` | `home.html` (`.lcf`) |
| 예약 | `ScheduleScreen.kt` (editor: the existing `ReservationEditorScreen`) | `schedule.html` |
| 차단 (숏폼, 열어 둘 앱, app picker sheet) | `BlocksScreen.kt` | `blocks.html` |
| 친구, 프로필 | `FriendsScreens.kt` | `friends.html`, `profile.html` |
| 사용 목표, 알람, 알람 보내기 | `GoalsAlarmsScreens.kt` | `goals.html`, `alarms.html`, `alarm-send.html` |
| 설정 | `SettingsScreen.kt` | `settings.html` |
| Lock overlay and emergency wait | `LockOverlayScreens.kt` (drawn by `LockScreenService`) | `lock.html`, `emergency-wait.html` |
| Friend alarm ring | `core/friendalarm/FriendAlarmRingActivity.kt` | `alarm-ring.html` |

Older screens without a mockup stay reachable and unchanged: 설정 › 더 보기 › 통계 / 고급 설정 (`StatsTab`, `ProtectionSettingsTab`) and 차단 › 조절 버튼 (`BlockTab`: app limits, websites, keywords).

The lock overlay keeps its timing, pomodoro break banner and completion screen; only the in-lock face changed. It now follows the stored theme, shows the user's character (kept on the phone by `LocalCharacter`), and hides the hold button with "긴급 해제를 꺼 두었어요 (설정에서 켤 수 있어요)" when emergency unlock is off. 긴급전화 · 전화 · 알람 are on the lock and the wait screen in every state.

## Screen gallery (screenshots)

Debug builds open any screen with sample data (no account needed) through `MainActivity` extras. Theme extras write the real theme settings, so the overlay follows too.

```sh
adb shell am start -S -n pony.tothemoon.focusguard/.MainActivity \
  --ez sample true --es screen settings --es palette purple --es mode dark
```

| Extra | Values |
|---|---|
| `screen` | `home`, `week`, `schedule`, `blocks`, `blocks-apps`, `friends`, `settings`, `profile`, `goals`, `alarms`, `alarm-send`, `confirm`, `confirm-off`, `lock`, `lock-off`, `lock-wait`, `lock-ready`, `alarm-ring` |
| `card` | `use`, `rec`, `char`, `lock` (front card on 홈) |
| `stage` | `0`–`4` (character mood); `--es stage 3` and `--ei stage 3` both work |
| `sample` | `true` shows sample data and skips onboarding and sign-in |
| `palette` / `mode` | as above |
| `shape` | `1`, `2`, `3` (잠그기 card graph) |

Add `-S` to `am start` (or `am force-stop pony.tothemoon.focusguard` first) when switching screens: a running app keeps the screen it was opened with. Release builds ignore these extras (`BuildConfig.DEBUG`).

Characters on these screens use `MockCharacter(variant, box)`, where `box` is the mockup's `.eyes` / `.avs` size: the body fills 88 % of it, as in the mockup. `Character` itself draws the body at 59 % of its size to leave room for accessories and anger effects.

## Compatibility layer (older screens)

`ui/Theme.kt` keeps `FocusGuardProTheme`, `DeepOffPalette`, `LocalDeepOffPalette` and `FocusColors`, now derived from the Vermillion tokens or the user's settings.

`ui/LiquidGlass.kt` is retired: its functions are thin adapters over `GlassBackdrop` and `Modifier.glass`.

`MainActivity`, the lock overlay and the friend alarm ring all use the stored theme settings.
