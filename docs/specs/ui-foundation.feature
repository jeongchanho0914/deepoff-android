# language: en
# Design system foundation (mission-2 node `ui-foundation`).
# Source of truth for values: the implementer spec DESIGN.md (final, 2026-12-09) and the mockup it points to.
# Every scenario title is the backticked name of one JVM JUnit test under
# app/src/test/java/pony/tothemoon/focusguard/ui/ (theme/ and components/).

Feature: DeepOff design system tokens, theme settings, motion and component logic

  # ── c1: tokens, theme settings, glass, motion ──

  Scenario: each palette uses exactly its three brand colours
    Given the palettes Vermillion, Purple and Blue
    When the dark tokens are built
    Then ground, text and accent are #0B0501/#F4EDE8/#FD340F, #070707/#F3ECFA/#E46701 and #000000/#FEFEFE/#0026FC

  Scenario: light mode swaps ground and text
    Given any palette
    When the light tokens are built
    Then the ground is the palette's light colour and the text is its black

  Scenario: text on accent is black for vermillion and purple and white for blue
    Given each palette in both modes
    When the on-accent colour is chosen
    Then it is the palette's black for Vermillion and Purple and #FEFEFE for Blue

  Scenario: accent as small text stays above 4 point 5 to 1 in every palette and mode
    Given each palette in both modes
    When the accent-text colour is composited over the ground
    Then its contrast ratio is at least 4.5 and Blue dark uses #667CFD

  Scenario: primary and secondary text pass AA over the ground in every palette and mode
    Given each palette in both modes
    When text, text-2 and text-3 are composited over the ground
    Then each contrast ratio is at least 4.5 and text is at least 7

  Scenario: button text on the accent passes AA in every palette
    Given each palette
    When on-accent text sits on the accent fill
    Then the contrast ratio is at least 4.5

  Scenario: system mode follows the system dark flag
    Given theme mode SYSTEM
    When the system reports dark or light
    Then the resolved mode is dark or light, and DARK or LIGHT ignore the system flag

  Scenario: theme settings default to vermillion, system mode and card shape 1
    Given an empty settings store
    When the theme settings are decoded
    Then palette is Vermillion, mode is SYSTEM, card shape is 1 and reduce transparency is off

  Scenario: the legacy dark-theme switch migrates to an explicit mode
    Given no new theme mode is stored and the old dark-theme switch is off
    When the theme settings are decoded
    Then the mode is LIGHT, and with the old switch on it is DARK

  Scenario: unknown stored values fall back to defaults
    Given a stored palette "neon", a mode "sepia" and a card shape 9
    When the theme settings are decoded
    Then palette, mode and card shape fall back to Vermillion, SYSTEM and 1

  Scenario: theme settings round-trip through their stored form
    Given every palette, mode and card shape
    When they are encoded and decoded
    Then the decoded settings equal the original

  Scenario: glass blurs only on API 31 and up without reduce transparency or battery saver
    Given the API level, the reduce-transparency setting and battery saver
    When the glass mode is chosen
    Then it is BLUR only for API 31+ with both off, otherwise SOLID

  Scenario: motion durations scale with the system animator scale and drop to zero when animations are off
    Given the base durations 160, 200, 260 and 550 ms (press, colour, switch, enter)
    When the animator scale is 1, 0.5 or 0
    Then the durations are unchanged, halved, or zero and reduce motion is on at 0

  Scenario: the toast spring matches stiffness 380 damping 34 mass 1
    Given the bencho toast spring
    When it is converted to a Compose damping ratio
    Then the ratio is 34 over 2 times the square root of 380

  # ── c2: components ──

  Scenario: keypad digits enter from the right
    Given the keypad opened at 30 minutes
    When the user presses 1, 2 and 5
    Then the value is 1 hour 25 minutes

  Scenario: the first digit replaces the starting value
    Given the keypad opened at 2 hours
    When the user presses 4
    Then the value is 4 minutes

  Scenario: minutes above 59 roll over into hours
    Given the keypad opened fresh
    When the user presses 9 and 0
    Then the value is 1 hour 30 minutes

  Scenario: backspace removes the last digit and on a fresh keypad clears it
    Given the keypad opened at 45 minutes
    When the user presses backspace
    Then the value is 0; after entering 1, 2, 5 and backspace it is 12 minutes

  Scenario: the keypad keeps at most four digits and ignores leading zeros
    Given the keypad opened fresh
    When the user presses 0, 0, 1, 2, 3, 4 and 5
    Then the digits are "1234"

  Scenario: values outside the range disable confirm with the reason
    Given the range 1 minute to 12 hours
    When the value is 0 or 12 hours 1 minute
    Then 완료 is disabled with "1분 이상으로 정해 주세요" or "12시간까지만 정할 수 있어요"

  Scenario: a quick chip sets the value and the next digit appends
    Given the keypad opened at 30 minutes
    When the user taps the 90-minute chip and then presses 5
    Then the value is 1 hour 30 minutes after the chip and 13 hours 5 minutes after the digit

  Scenario: emotion stage follows usage against the goal
    Given a daily goal of 180 minutes
    When usage is 100, 144, 180, 210 or 240 minutes, or two app goals are over
    Then the stage is 0, 1, 2, 3, 4 and 4

  Scenario: emotion visuals escalate with the stage
    Given stages 0 to 4
    When the visual parameters are read
    Then warmth rises, breathing speeds up, the eyes narrow and slant, tremble starts at 3 and flames and the bang only at 4

  Scenario: eye shape eases between stages
    Given stage 1.5
    When the mood shape is read
    Then it is halfway between the shapes of stages 1 and 2

  Scenario: reduce motion gives a still pose with the same colour and eyes
    Given stage 4 with reduce motion on
    When the visual parameters are read
    Then there is no tremble, breathing or bang, and warmth, eye shape, white eyes and flames stay

  Scenario: ten character variants with distinct names
    Given the character catalogue
    When it is listed
    Then there are ten variants named 까망이 to 달무리 and an out-of-range index falls back to 까망이

  Scenario: tilt maps pitch and roll to the eye look point within one
    Given the phone held at 40 degrees pitch and 0 roll
    When the pitch or roll moves by 28 degrees or more
    Then the look point is centred at rest and clamps to plus or minus one

  Scenario: tilt changes below half a degree are skipped
    Given a last applied tilt
    When the next reading differs by less than 0.5 degrees
    Then the reading is skipped

  Scenario: eyes stay inside the character bounds for any look point
    Given look points across the full range
    When the eye geometry is computed
    Then both eye centres stay inside the 100 by 100 box

  Scenario: swiping the front card sends it to the back
    Given the card order A, B, C, D
    When the front card is swapped
    Then the order is B, C, D, A and bringing D to the front gives D, A, B, C

  Scenario: release decides between swap and spring back
    Given a drag of a given distance and speed
    When it is released
    Then a tap under 6, a drag over 70 or a quick fling over 24 swaps, a cancel never swaps, and anything else springs back

  Scenario: drag tilt never exceeds 8 degrees and the card stays near its slot
    Given any drag distance
    When the front card transform is computed
    Then rotation is within 8 degrees, x within 26 and y within 40

  Scenario: back cards step down, darken and the fourth fades out
    Given slot depths 0 to 4
    When the slot transform is computed
    Then y is 16 per step, brightness drops 14 percent per step and depth 3 and beyond fade out

  Scenario: toast stack offsets match the stacked and open formulas
    Given three toasts
    When stacked and opened
    Then offsets are (N-1-k) times 14 stacked, (N-1-k) times 74 open, and scale is 1 - 0.05 k
