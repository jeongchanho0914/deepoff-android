Feature: Profile character and friend alarms
  A user picks one of ten characters that friends see. A user can send an alarm to a friend only: a "now" alarm or a
  scheduled one (up to 7 days ahead). Nothing paid is used (Firebase Spark, no push, no Cloud Functions), so delivery is
  honest about its delay: scheduled alarms are fetched while the recipient's app is awake and set with AlarmManager;
  "now" alarms ring right away only while the DeepOff UI or lock screen is showing, otherwise on the next wake.
  The ring is a real alarm: it also rings during an active DeepOff lock. Messages and friend-approved unlock do not exist.

  # Firestore rules scenarios: firestore-tests/test/profile-alarm-rules.test.cjs, test with the same title.
  # Android scenarios: JUnit tests with the same title (backticks) under app/src/test/java/pony/tothemoon/.
  #   ProfileCharacterTest, FriendAlarmPolicyTest, FriendAlarmSlotsTest, FriendAlarmTextTest,
  #   FriendAlarmLockPolicyTest, FriendAlarmLivePolicyTest.
  # Not a unit test (device only, run by the mission checker on an emulator): the ring screen over an active lock.

  # ── c1: profile character ──
  Scenario: characterId is stored on users and publicProfiles for every allow-listed id
    Given a verified user with a profile and a public profile
    When the user writes each of the ten allow-listed character ids to both documents in one batch
    Then every write is accepted

  Scenario: an unknown characterId is rejected
    Given a verified user with a profile and a public profile
    When the user writes a character id that is not on the allow-list to either document
    Then both writes are refused

  Scenario: publicProfiles characterId must match the users document
    Given a verified user with a profile and a public profile
    When the two documents disagree on the character id
    Then the batch is refused

  Scenario: a friend sees the friend's characterId
    Given two verified users who are friends and a character chosen by one of them
    When the other one reads the profile and the public profile
    Then both reads return the same character id

  Scenario: the ten character ids in the app match the rules allow-list
    Given the character ids declared in the app
    When they are compared with the allow-list in firestore.rules
    Then they are the same ten ids

  # ── c2: sending (rules) ──
  Scenario: a preset alarm to a friend is accepted
    Given two verified users who are friends in both directions
    When the sender writes an alarm with a preset id and fireAt now (server time)
    Then the write is accepted

  Scenario: a custom alarm of at most 16 characters is accepted
    Given two verified users who are friends
    When the sender writes an alarm with a 16 character custom text
    Then the write is accepted

  Scenario: an alarm to someone who is not a friend is refused
    Given two verified users who are not friends
    When one writes an alarm to the other
    Then the write is refused

  Scenario: an alarm to a user who removed the sender is refused
    Given the recipient no longer lists the sender as a friend
    When the sender writes an alarm to the recipient
    Then the write is refused

  Scenario: an alarm with any extra field is refused
    Given two verified users who are friends
    When the alarm carries an extra field such as an app name
    Then the write is refused

  Scenario: custom text longer than 16 characters or blank is refused
    Given two verified users who are friends
    When the alarm text is 17 characters or only spaces
    Then the write is refused

  Scenario: an unknown preset id is refused
    Given two verified users who are friends
    When the alarm names a preset that is not on the allow-list
    Then the write is refused

  Scenario: fireAt in the past or more than 7 days ahead is refused
    Given two verified users who are friends
    When fireAt is one hour ago, or 7 days and one hour ahead
    Then both writes are refused, and 6 days ahead is accepted

  Scenario: createdAt must be the server time
    Given two verified users who are friends
    When createdAt is a client time instead of the server time
    Then the write is refused

  Scenario: an alarm must start as pending and carry the sender as from
    Given two verified users who are friends
    When the alarm is already delivered, or names another user as from
    Then the write is refused

  Scenario: a sender cannot keep more than 20 stored alarms
    Given a sender with 20 stored alarms in their 20 slots
    When the sender writes one more alarm
    Then the write is refused because every slot is taken

  Scenario: a slot is reusable once its alarm is finished
    Given a stored alarm that the recipient dismissed
    When the sender writes a new alarm into the same slot
    Then the write is accepted, but not while the old alarm is still pending

  Scenario: an unverified user cannot send an alarm
    Given a sender whose email is not verified
    When the sender writes an alarm to a friend
    Then the write is refused

  # ── c2: reading and updating (rules) ──
  Scenario: only the recipient and the sender can read an alarm
    Given an alarm from alice to bob and a third user
    When alice, bob and the third user read it
    Then alice and bob succeed and the third user is refused, as for a list of bob's alarms

  Scenario: the recipient can set the status but not change the content
    Given a pending alarm
    When the recipient sets delivered, snoozed and dismissed with the server time, and tries to edit text or fireAt
    Then the status changes are accepted and the content edits are refused

  Scenario: the sender cannot change the status
    Given a pending alarm
    When the sender sets the status to dismissed
    Then the write is refused

  Scenario: a dismissed alarm cannot be reopened
    Given a dismissed alarm
    When the recipient sets the status back to pending or snoozed
    Then the write is refused

  Scenario: the reply 일어났어요 is accepted once
    Given a dismissed alarm without a reply
    When the recipient writes the reply, then writes it again, or writes another text
    Then only the first 일어났어요 reply is accepted

  Scenario: the sender can delete a finished alarm but not a pending one, and the recipient cannot
    Given a pending alarm, a dismissed alarm and a stale one that fired days ago
    When the recipient and then the sender try to delete them
    Then the recipient is refused, and the sender can delete only the dismissed and the stale one

  # ── c2: receiving, scheduling, dedupe (JUnit) ──
  Scenario: a pending alarm in the future is scheduled at its time
    Given a pending alarm that fires in 20 minutes and nothing scheduled
    When the app plans the sync
    Then the alarm is scheduled at fireAt

  Scenario: an alarm that is already scheduled at the same time is left alone
    Given a pending alarm that is already scheduled at its fireAt
    When the app plans the sync again
    Then nothing is changed, so it cannot ring twice

  Scenario: a changed fireAt reschedules the alarm
    Given an alarm scheduled at one time whose fireAt moved
    When the app plans the sync
    Then the alarm is scheduled again at the new time

  Scenario: a due now alarm rings immediately once
    Given a pending alarm whose fireAt has just passed
    When the app plans the sync
    Then it rings now

  Scenario: an alarm that already rang or was dismissed here does not ring again
    Given an alarm id the phone already handled, and one the server shows as dismissed
    When the app plans the sync
    Then neither rings and a scheduled one is cancelled

  Scenario: an expired alarm is skipped and marked missed
    Given a pending alarm whose fireAt passed more than 30 minutes ago
    When the app plans the sync
    Then it does not ring and is marked missed

  Scenario: a snoozed alarm rings again after five minutes
    Given the user snoozed a ringing alarm
    When the app plans the snooze
    Then it is scheduled 5 minutes later and the server status is snoozed

  Scenario: a snooze that came due rings, and a snooze that expired is skipped
    Given snoozed alarms whose snooze time passed a minute ago and 31 minutes ago
    When the app plans the sync
    Then the first rings and the second is marked missed

  Scenario: two triggers for the same alarm start one ring
    Given an alarm already ringing
    When the scheduler and the live listener both ask to ring it
    Then only one ring starts

  Scenario: slots are picked so a sender never has more than 20
    Given the sender's stored alarms
    When the app picks a slot for a new alarm
    Then it takes the lowest free slot, a finished or stale one when all are taken, and none when all 20 are active

  Scenario: custom alarm text is trimmed and limited to 16 characters
    Given a custom text
    When the app validates it
    Then blank text and text over 16 characters are refused and the rest is trimmed

  Scenario: the live listener runs only while the app UI or the lock screen is showing
    Given the app is in the background with the screen on, or the screen is off
    When the app decides whether to listen
    Then it listens only with the screen on and the app UI or the lock overlay showing

  # ── c2: the ring and the lock (JUnit; the full screen is verified on the emulator) ──
  Scenario: the lock engine never force-stops or covers DeepOff's own alarm screen
    Given an active DeepOff lock and the alarm ring screen of DeepOff in front
    When the lock engine decides about that window
    Then it is not force-stopped, not sent home, and the lock overlay steps aside

  Scenario: leaving the ring screen restores the lock and snoozes unanswered alarms
    Given the lock overlay stepped aside for a ring that is still unanswered
    When the user presses HOME, back, recents or the screen turns off
    Then the unanswered alarms are snoozed for 5 minutes, the ring ends and the lock overlay is back at once, and rotation does not count as leaving

  Scenario: the lock overlay comes back when the ring ends
    Given the lock overlay stepped aside for a ring
    When the ring is dismissed, or the safety timeout passes
    Then the lock overlay is restored

  Scenario: no lock means no overlay change
    Given no DeepOff lock is active
    When an alarm rings
    Then the lock service is not touched

  Scenario: a scheduled time of day maps to the next occurrence within 24 hours
    Given the sender picks a time of day such as 오전 7:30 and it is 오후 10:00 in KST
    When the app turns it into a fireAt
    Then it is the next time the clock shows it, tomorrow when it already passed, and never the current minute
