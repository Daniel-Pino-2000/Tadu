# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and
this project intends to follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- MIT license.
- Contributor guide, code of conduct, security policy, and agent/house rules.
- Architecture and development documentation under `docs/`.
- December 2026 audit report (`docs/AUDIT-2026-12.md`) that verifies the open issues
  against the code and lists the remaining house-rule gaps.
- Ready-to-file issue backlog for the audit findings (`docs/AUDIT-2026-12-ISSUES.md`).
- Device tests for swipes, the task sheet, logout navigation, and the database upgrade.
- JVM tests for `TaskRepository` and `TaskViewModel`, with in-memory fakes for the task
  DAO, the cloud service, and the reminder scheduler.
- GitHub issue templates, pull request template, CODEOWNERS, and Dependabot config.
- CI workflow running lint, unit tests, and a debug build.
- Least-privilege Firestore security rules and Firebase CLI config.
- Example `google-services.json` for compile-only builds.
- Exported Room schema and optional release signing configuration.
- `.editorconfig` and `.gitattributes` for consistent formatting.
- A sync indicator while cloud tasks are pulled, and a retryable message when the
  pull fails. Local tasks stay untouched on failure, and a pull that was in flight
  when the local table was cleared writes nothing.

### Changed

- The task, history, calendar, and reminder screens read their remaining text from
  `strings.xml`. Counts use plurals, and the reminder subtitle and permission chip use
  string resources.
- The app no longer uses Material 2 components. Swipe to dismiss, the top bar, text
  fields, cards, dividers, menus, and the remaining icons use Material 3, and the
  `androidx.compose.material` dependency is gone.
- The auth, settings, and reminder screens read their text from `strings.xml`, so the
  copy can be translated and changed in one place.
- The battery prompt is shown once, after a future reminder exists. It explains battery
  optimization instead of notifications and opens the battery settings screen, so the app
  no longer asks for a direct exemption that Google Play restricts.
- System bar colours have one owner. The deprecated `statusBarColor` and
  `navigationBarColor` writes are gone, and `enableEdgeToEdge` plus the icon appearance
  flags handle the bars.
- The selected bottom tab is screen state, saved across rotation, and `TaskViewModel` no
  longer keeps navigation state. The tab bar and the top bar read the same value.
- `AuthViewModel` exposes every value as a `StateFlow`, and the settings header reads the
  account email from state, so it updates when the account changes.
- `Graph` owns the user repository and one reminder scheduler, and the ViewModels receive
  their repositories through factories. Compose code no longer listens to Firebase Auth,
  and the duplicate `Injection` service locator is gone.
- Screen state is collected only while the screen is visible, and the activity keeps one
  `SettingsViewModel` across configuration changes, so a rotation no longer recreates it.
- Enabled core library desugaring so `java.time` works on API 24 and 25.
- `TaskCloudService` is now an interface. `FirestoreTaskCloudService` catches cloud
  failures and returns `Result.Error` instead of throwing.
- `TaskRepository.addTask` returns the stored task so callers can use the generated id.
- Repository writes no longer wait for Firestore. The local write completes first and
  the mirror runs in the background.
- `TaskDao.addTask` no longer hides a duplicate id.
- Android Auto Backup is off. Task data and Firebase auth state are excluded from cloud
  backup and device transfer.
- CI now builds the release variant as well as the debug one.
- Upgraded the build to AGP 9.4.1 and Gradle 9.6.1, which support Kotlin 2.5. Builds no
  longer print Kotlin metadata warnings. Android Studio Quail 4 (2026.1.4) or newer is
  needed to open the project.
- Updated Jetpack Compose to one tested set of versions, the Compose BOM 2026.12.00 (Compose
  1.13.1, Material 3 1.5.0). The app is compiled against Android 37.1; the target and the
  minimum Android version stay the same. The task sheet now moves up as a whole when the
  keyboard opens, so all its fields and buttons stay in reach.
- Consolidated all dependency versions into the Gradle version catalog.
- Migrated Room's annotation processor from kapt to KSP.
- Enabled Gradle parallel builds, build caching, and configuration cache.
- Renamed the Gradle root project from `ToDoList` to `Tadu`.
- Updated the README to reflect Firestore (not Cloud Storage) and current setup steps.
- Replaced the generated unit-test sample with a real `Result` test.
- Removed the unused `READ_CALENDAR`, `WRITE_CALENDAR`, and `WAKE_LOCK` permissions.
- The reminder channel name and description come from `strings.xml`, and one function
  creates the channel.
- TalkBack announces the add-task, overflow, and delete-history buttons.

### Fixed

- A tap anywhere outside the "Discard changes?" card closes the dialog and keeps the task
  sheet with everything that was typed.
- The "Delete history" confirmation is a real dialog: Back and a tap outside close it without
  deleting anything, taps no longer reach the screen behind it, and a double tap on Delete
  deletes only once.
- The delete dialog of a task in Task History dims the screen evenly instead of showing a
  darker band behind the card, and tapping anywhere outside the card closes it.
- The Reminders list and the priority colours are readable in both themes (text at least 4.5:1,
  icons at least 3:1). Expired reminders and normal-priority reminders no longer use dark text
  on a dark card, checkboxes and calendar chips follow the dark theme, and orange and grey get
  a darker shade in the light theme. The back arrows and overflow menu icons follow the theme.
- Text and icons in or on the accent colour are readable with every accent in both themes
  (contrast of at least 4.5:1). Buttons, the selected tab, and the selected calendar day
  keep the picked accent and switch to black content where white is too faint. Orange,
  teal, green, cyan, and red get a darker shade for text in the light theme. The reminder
  card and the unselected tabs use theme colours instead of fixed grey and amber.
- The reminder bell on a task row changes when the reminder time passes while the list
  stays open.
- The Reminders screen counts down and marks a reminder as expired while it stays open. The
  reminder card in the task sheet does the same.
- The calendar month grid marks the days that have tasks again, and screen readers hear
  the count.
- Reminders no longer show task text on a lock screen that hides sensitive content. It says
  only "A task is due".
- Logs no longer contain task titles. Error logs for a failed maps launch or cloud sync keep
  the exception type and stack trace but drop its message, which could quote an address,
  a user id, or task text.
- The "Discard changes" and "Delete permanently" dialogs, the Search screen, the empty
  states, the date colours, and the history priority chips follow the dark theme. With the
  default accent colour, their text has a contrast of at least 4.5:1 in both themes.
- "Today" follows the clock while the app stays open. The task list, the date header, the
  date colours, the calendar, and the day on the Today tab change at midnight, after a
  time or time zone change, and when the app returns to the foreground.
- A task is deleted or rescheduled only after a swipe across half of the row. The
  Material 3 migration had lowered that to 56 dp, so scrolling could delete tasks.
- The save button in the task sheet shows its icon again, and the priority, deadline, and
  label buttons are back to their previous width.
- Opening Settings after logging out and in again no longer jumps to the login screen.
- The app is locked to portrait again, and a theme or font change while a task is open no
  longer erases the text that was typed.
- A reminder that was already opened does not open its task again when the activity is
  recreated.
- A task deleted for good on one device is no longer uploaded again by another device.
  Each row records the version the cloud confirmed (Room version 4, migration 3 → 4).
- Logging out uploads only the tasks the cloud does not have yet, so a long history no
  longer times out the logout.
- The label list follows the signed-in account after an account change.
- The Task History title is readable in dark mode.
- The bottom tab bar keeps clear of the system navigation bar, so its icons and labels
  stay fully visible on gesture and three-button navigation.
- The cloud-sync message sits above the bottom tab bar instead of covering it.
- Reminder notifications use a dedicated monochrome status-bar icon instead of the
  launcher icon, take the notification id and tap request code from the task, and open
  the related task when tapped. A tap no longer restarts the app or loses the screen the
  user was on, and two reminders cannot overwrite each other.
- The deadline picker belongs to the composition now. It closes in the composition's
  cleanup instead of being created in the composable body, so a rotation or a hidden
  screen no longer leaks a second dialog. Cancelling it leaves the task unchanged, and
  the "picker is open" flag changes only in the confirm and cancel callbacks, never
  during composition.
- A sign-in no longer stops on a failed profile read. Firebase Auth already accepted the
  password, so the app now falls back to the account in the session and reaches the task
  list; the name is filled in on the next start when the profile reads.
- Deleting an account no longer leaves it half-deleted. The profile is read before any
  deletion and written back if the final `user.delete()` step fails, so the user can
  still sign in and retry. Each failure names the step that stopped: task deletion,
  profile deletion, or the account itself, and the dialog explains what is left.
- The logout upload and the sync push-back only send the signed-in account's tasks to
  Firestore. A row left behind by an earlier account on the same device is no longer
  uploaded into the new account's cloud document.
- Sync merges the cloud copy into Room instead of overwriting it. Every write records
  `task-updated-at`, and the newer copy wins: an edit from another device replaces the
  older local row, a newer local edit is kept and pushed back, a delete on another
  device removes the task locally, and a task that exists only on the device is kept and
  uploaded. Two devices with the same write time settle on the cloud copy, so they
  converge instead of overwriting each other. Room moves to version 3 (migration 2 → 3
  adds the column).
- Local tasks are scoped to the signed-in account. Each row records its owner, and every
  read only returns the signed-in account's rows, so a second account on the same device
  no longer sees the previous account's tasks, even when process death or a failed clear
  interrupted the logout. Rows written by an older version are claimed by the signed-in
  user on the first start, and the database gains a `task-owner` column (migration 1 → 2).
- Startup crash on Android 7.0/7.1: `NotificationChannel` is created only on API 26+.
- Reminders for new tasks used task id `0`, so a second new reminder replaced the first.
- A Firestore failure during a task write or a sync no longer crashes the app.
- A failed profile write during sign-up no longer leaves an account that cannot sign in.
- Deleting, completing, or restoring a task whose row is already gone no longer
  crashes the app. The repository only mirrors a task when the row still exists.
- The settings and reminder screens use the dark accent palette in dark mode. They now
  derive the colour from the saved index and the effective theme, like the rest of the
  app, instead of reading a fixed light palette.
- A deadline that cannot be parsed, for example on a non-English device, no longer
  crashes the task list.
- Deadlines are stored as ISO local dates instead of locale-formatted display text, so
  they no longer break on a non-English device. Existing `Nov 21 2026`, `Nov 21`, and
  `Nov 21`-style values are migrated in place; a value that cannot be read asks the user
  to pick the date again instead of moving the task to today. A task with no deadline
  now stores an empty value instead of an unparseable `Date().toString()`.
- Reminders survive a reboot, an app update, a clock change, and a time zone change.
  The app reschedules them on start and when notifications are enabled again, and
  cancels pending alarms when notifications are turned off.
- Logging out no longer deletes a task that never reached the cloud. The logout
  uploads every local task first, ends the session second, and clears the local rows
  last. If an upload or the sign-out fails, the user stays signed in with their tasks,
  the reminders come back, and the dialog explains what happened. The Logout button is
disabled while the sequence runs, and the screen leaves only on success.
- Logging out cancels pending reminder alarms, so a signed-out account no longer gets
  notifications.

### Removed

- Stopped tracking the real `app/google-services.json`.
- Stopped tracking the built `app/release/app-release.aab` and `.kotlin/` error logs.
- Removed unused dependencies (Accompanist system UI controller, WorkManager, Firebase
  Analytics) and their dead imports.

## [2.0.0]

### Added

- Firebase Authentication: sign up, login, logout, password reset, and account
  deletion with re-authentication.
- Offline-first task storage with Room and per-user Firestore sync.
- Task deadlines, priority levels, labels, location tags, and custom reminder text.
- Reminder scheduling with `AlarmManager`, notification delivery, and rescheduling
  after device reboot.
- Today, Inbox, Search, Calendar, Reminders, History, and Settings screens.
- Add-to-device-calendar support.
- Theme modes, accent palettes, and a global notification toggle.
