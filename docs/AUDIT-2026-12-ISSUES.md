# Audit issue backlog — December 2026

The findings in [AUDIT-2026-12.md](AUDIT-2026-12.md) that were not in the tracker when
the audit ran.

All 17 are filed as GitHub issues #35–#51, in the milestone
**App audit - December 2026**:

| Draft | Issue | Draft | Issue | Draft | Issue |
| --- | --- | --- | --- | --- | --- |
| N1 | #35 | N7 | #41 | N13 | #47 |
| N2 | #36 | N8 | #42 | N14 | #48 |
| N3 | #37 | N9 | #43 | N15 | #49 |
| N4 | #38 | N10 | #44 | N16 | #50 |
| N5 | #39 | N11 | #45 | N17 | #51 |
| N6 | #40 | N12 | #46 | | |

Each issue carries the suggested labels, and its body is the block below with the
`Status` line kept, so a reader can see which findings are already fixed on the branch.

The blocks below stay as the canonical write-up: evidence, proposed fix and acceptance
criteria.

Labels used here already exist in the repository: `bug`, `enhancement`, `tech-debt`,
`audit`, `priority: high`, `priority: medium`, `priority: low`, and `area: data`,
`area: ui`, `area: auth`, `area: notifications`, `area: build`.

---

## N1 — Reminders for new tasks are scheduled with task id 0

**Suggested labels:** `bug`, `priority: high`, `area: notifications`, `audit`
**Status:** fixed on `freebuff/739e5ebd4d9340adc4d65bd9` (pending PR)

### Summary

`TaskViewModel.addTask` schedules the reminder with the task the caller passed in. That
task still has id `0`, because `TaskRepository.addTask` assigns the id internally and
returns `Unit`.

### Why it matters

Every new task's `PendingIntent` uses request code `0`, so each new reminder replaces the
previous one. The broadcast also carries `TASK_ID = 0`, and the alarm can never be
cancelled with the real id.

### Evidence

- `app/src/main/java/com/myapp/tadu/view_model/TaskViewModel.kt:163`
- `app/src/main/java/com/myapp/tadu/data/TaskRepository.kt:20`
- `app/src/main/java/com/myapp/tadu/notifications/AndroidReminderScheduler.kt:67`

### Proposed fix

Return the stored `Task` from `TaskRepository.addTask` and schedule that instance.

### Acceptance criteria

- [ ] A new task's alarm uses the same id as the stored task.
- [ ] Two new reminders do not overwrite each other.
- [ ] A repository test covers the returned id.

---

## N2 — A Firestore error takes the app down

**Suggested labels:** `bug`, `priority: high`, `area: data`, `audit`
**Status:** fixed on `freebuff/739e5ebd4d9340adc4d65bd9` (pending PR)

### Summary

No write or sync path caught exceptions. `TaskViewModel` launched repository calls in
`viewModelScope` without a handler, and `MainActivity` called `syncFromCloud()` from a
`LaunchedEffect`.

### Why it matters

A permission error, a quota error, or an unavailable backend after retries becomes an
uncaught exception and kills the process — at startup, when a rules change is deployed.

### Evidence

- `app/src/main/java/com/myapp/tadu/view_model/TaskViewModel.kt` (`addTask`, `updateTask`,
  `deleteTask`, `completeTask`, `restoreTask`)
- `app/src/main/java/com/myapp/tadu/MainActivity.kt:189-194`
- `app/src/main/java/com/myapp/tadu/data/remote/TaskCloudService.kt` (was a concrete class)

### Proposed fix

Make `TaskCloudService` an interface, catch failures in the Firestore implementation, and
return `Result.Error` instead of throwing. Keep the local write.

### Acceptance criteria

- [ ] A cloud read or write failure does not throw into the UI.
- [ ] The local database keeps the task when the mirror write fails.
- [ ] Repository tests cover both paths.
- [ ] The UI shows a sync state (still open).

---

## N3 — A failed profile read leaves the user signed in but stuck

**Suggested labels:** `bug`, `priority: medium`, `area: auth`, `audit`

### Summary

`UserRepository.login()` signs in, then reads `users/{uid}`. If the read fails, it returns
`Result.Error` while Firebase already has a signed-in user. The app stays on the login
screen because `NavHost` takes `startDestination` once.

### Why it matters

The user is authenticated but cannot continue, and the next launch starts on Home with no
profile loaded. A missing profile document (see #18) produces the same dead end.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/remote/UserRepository.kt:50-60`
- `app/src/main/java/com/myapp/tadu/navigation/Navigation.kt:80`

### Proposed fix

Treat the profile as optional: build it from `FirebaseUser` when the read fails. Drive the
start destination from the auth state instead of a fixed value.

### Acceptance criteria

- [ ] A failed profile read still signs the user in.
- [ ] The user reaches Home after a successful sign-in.
- [ ] Tests cover a failing profile read.

---

## N4 — `getTaskById` can throw after a concurrent delete

**Suggested labels:** `bug`, `priority: medium`, `area: data`, `audit`

### Summary

`TaskDao.getTaskById` returns a non-null `Flow<Task>`, and the repository calls `.first()`
after updating. Room throws `EmptyResultSetException` when the row is gone.

### Why it matters

Two quick deletes, or a delete followed by a restore, crash the app.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/TaskDao.kt:43`
- `app/src/main/java/com/myapp/tadu/data/TaskRepository.kt:48, 55, 62, 69`
- `app/src/main/java/com/myapp/tadu/HomeView.kt:123`
- `app/src/main/java/com/myapp/tadu/AddTaskView.kt:154`

### Proposed fix

Return `Flow<Task?>` and handle a missing row in the repository and the UI.

### Acceptance criteria

- [ ] Deleting a task that is already gone does not crash.
- [ ] A test covers the missing-row path.

---

## N5 — `addTask` cannot report the generated id, and a failed insert is hidden

**Suggested labels:** `bug`, `priority: low`, `area: data`, `audit`
**Status:** fixed on `freebuff/739e5ebd4d9340adc4d65bd9` (pending PR)

### Summary

`TaskDao.addTask` used `OnConflictStrategy.IGNORE` and returned `Unit`, while the
repository generated a random `Long`.

### Why it matters

On collision the local row was dropped without an error, and the caller could never learn
the new id. `syncFromCloud()` pulled the row back later, so the failure was invisible.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/TaskDao.kt:15-17`
- `app/src/main/java/com/myapp/tadu/data/TaskRepository.kt:20`

### Proposed fix

Return the row id from `@Insert` and let a duplicate fail loudly (`ABORT`).

### Acceptance criteria

- [ ] A duplicate id fails the insert instead of dropping the row.
- [ ] `addTask` returns the stored task.
- [ ] A test covers both.

---

## N6 — Unused calendar and wake-lock permissions

**Suggested labels:** `bug`, `priority: medium`, `area: build`, `audit`

### Summary

The manifest requests `READ_CALENDAR`, `WRITE_CALENDAR`, and `WAKE_LOCK`. The app only
sends an `ACTION_INSERT` intent, which the calendar app handles, and `AlarmManager` keeps
its own wake lock.

### Why it matters

Unnecessary access scares users and needs justification in the Play Console.

### Evidence

- `app/src/main/AndroidManifest.xml:46-53`

### Proposed fix

Remove the three permissions. Keep `SCHEDULE_EXACT_ALARM`, `POST_NOTIFICATIONS`, and
`RECEIVE_BOOT_COMPLETED`.

### Acceptance criteria

- [ ] The manifest no longer requests calendar or wake-lock access.
- [ ] "Add to Calendar" still opens the calendar app.

---

## N7 — Wrong accent colour in dark mode on two screens

**Suggested labels:** `bug`, `priority: medium`, `area: ui`, `audit`

### Summary

`SettingsViewModel.accentColor` always returns the light palette. `TaskSettingsView` and
`TaskReminderCard` use it.

### Why it matters

The accent colour and its contrast are wrong in dark mode.

### Evidence

- `app/src/main/java/com/myapp/tadu/settings/SettingsViewModel.kt:56-62`
- `app/src/main/java/com/myapp/tadu/TaskSettingsView.kt:79`
- `app/src/main/java/com/myapp/tadu/TaskReminderCard.kt:57`

### Proposed fix

Delete the compatibility flow. Derive the colour from `accentColorIndex` and
`isDarkTheme`, as `MainActivity` already does.

### Acceptance criteria

- [ ] No screen reads a fixed-palette accent colour.
- [ ] Dark mode uses the dark palette.

---

## N8 — `UiState.taskToUpdate` default passes arguments by position

**Suggested labels:** `bug`, `priority: low`, `area: ui`, `audit`

### Summary

`UiState.taskToUpdate = Task(0, "", "", 0L, "4", "")` sets `address = "4"` and
`priority = ""`.

### Why it matters

Any code that reads the default sees a fake address and the wrong priority.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/UIState.kt:6`

### Proposed fix

Use named arguments, or `Task()`.

### Acceptance criteria

- [ ] The default has an empty address and the default priority.

---

## N9 — Dead navigation state in `HomeView` and `TaskViewModel`

**Suggested labels:** `tech-debt`, `priority: low`, `area: ui`, `audit`

### Summary

`HomeView` reads `navBackStackEntry` and never uses it. `TaskViewModel` keeps
`currentScreen` and `currentRoute`, which duplicate `NavController` state.

### Why it matters

Two sources of truth for the selected tab, and a ViewModel that knows about navigation.

### Evidence

- `app/src/main/java/com/myapp/tadu/HomeView.kt:48`
- `app/src/main/java/com/myapp/tadu/view_model/TaskViewModel.kt:41-50`

### Proposed fix

Delete the unused value. Keep the tab selection in the navigation graph.

### Acceptance criteria

- [ ] No unused `navBackStackEntry`.
- [ ] One source of truth for the selected tab.

---

## N10 — The notification channel is created twice with different names

**Suggested labels:** `bug`, `priority: low`, `area: notifications`, `audit`

### Summary

`TaskListApp` creates the channel as "Channel Name"; `NotificationsUtils` creates the same
id as "Task Reminders".

### Why it matters

The first name wins on a new install, so users see a generic label.

### Evidence

- `app/src/main/java/com/myapp/tadu/TaskListApp.kt:26`
- `app/src/main/java/com/myapp/tadu/notifications/NotificationsUtils.kt:16-18`

### Proposed fix

Create the channel in one place, with a name from `strings.xml`.

### Acceptance criteria

- [ ] One channel creation site.
- [ ] The name comes from a string resource.

---

## N11 — A fixed 500 ms delay before the app content appears

**Suggested labels:** `tech-debt`, `priority: low`, `area: ui`, `audit`

### Summary

`MainActivity` waits `delay(500)` after the settings load, even when they are ready.

### Why it matters

Every launch takes half a second longer than needed.

### Evidence

- `app/src/main/java/com/myapp/tadu/MainActivity.kt:85-90`

### Proposed fix

Show the content as soon as `settingsLoaded` is true.

### Acceptance criteria

- [ ] No artificial delay on startup.

---

## N12 — The status bar colour is set twice, with a deprecated API

**Suggested labels:** `tech-debt`, `priority: low`, `area: ui`, `audit`

### Summary

`MainActivity.SetSystemBarsColor` and `MyTodoAppTheme` both write
`window.statusBarColor`, which is deprecated and ignored on Android 15+ with
edge-to-edge.

### Why it matters

Dead code, and the two writers can disagree.

### Evidence

- `app/src/main/java/com/myapp/tadu/MainActivity.kt:383`
- `app/src/main/java/com/myapp/tadu/ui/theme/MyTodoAppTheme.kt:156`

### Proposed fix

Keep `enableEdgeToEdge()` plus the appearance flags, and delete the colour writes.

### Acceptance criteria

- [ ] One place controls the system bars.
- [ ] No deprecated window colour calls.

---

## N13 — Clickable icons have no accessibility label

**Suggested labels:** `bug`, `priority: medium`, `area: ui`, `audit`

### Summary

There are 33 `contentDescription = null` sites. Some sit on controls with no text: the
add-task FAB and the overflow menu button.

### Why it matters

TalkBack announces an unlabeled button, so screen-reader users cannot use the main
actions. `android:screenOrientation="portrait"` also blocks rotation and large-screen use.

### Evidence

- `app/src/main/java/com/myapp/tadu/HomeView.kt:100`
- `app/src/main/java/com/myapp/tadu/AppBar.kt:57`
- `app/src/main/AndroidManifest.xml:66`

### Proposed fix

Add labels from `strings.xml` to interactive icons. Remove the portrait lock.

### Acceptance criteria

- [ ] Every clickable icon has a label.
- [ ] The app rotates.
- [ ] TalkBack can reach add, overflow, and back.

---

## N14 — `Task.deadline` defaults to a string that cannot be parsed

**Suggested labels:** `bug`, `priority: medium`, `area: data`, `audit`

### Summary

`Task.deadline` defaults to `Date().toString()` ("Tue Dec 10 …"). `DeadlineItem` parses
`"MMM dd yyyy"`, retries once in the `catch`, and then throws.

### Why it matters

Any `Task()` built without a deadline crashes the list. All current call sites pass a
deadline, so it is latent, but it is the same crash class as #20.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/Task.kt:23`
- `app/src/main/java/com/myapp/tadu/TaskItemSpecifics.kt:274-280`

### Proposed fix

Default to `""` now, and store the deadline as epoch millis when #20 is done.

### Acceptance criteria

- [ ] A task with no deadline renders without a parse attempt.
- [ ] A test covers the empty value.

---

## N15 — Account deletion removes data before it removes the account

**Suggested labels:** `bug`, `priority: medium`, `area: auth`, `audit`

### Summary

`deleteUserAccount` deletes the task documents and the profile before `user.delete()`.

### Why it matters

If the last step fails, the account still exists with no data.

### Evidence

- `app/src/main/java/com/myapp/tadu/data/remote/UserRepository.kt:142-164`

### Proposed fix

Keep the data deletion first: once `user.delete()` runs, `firestore.rules` denies writes
to `users/{uid}`, so the data could never be removed afterwards. Make the sequence
retryable instead: record the intent, retry the remaining deletions on the next launch,
and report the partial state to the user.

### Acceptance criteria

- [ ] A failure at any step leaves a recoverable state.
- [ ] The error message says what happened.

---

## N16 — The "add to calendar" flag is never set

**Suggested labels:** `tech-debt`, `priority: low`, `area: ui`, `audit`

### Summary

`AddTaskView` declares `addToCalendar` and reads it, but nothing sets it to `true`.

### Why it matters

Dead branch, and the checkbox or toggle the code expects does not exist.

### Evidence

- `app/src/main/java/com/myapp/tadu/AddTaskView.kt:343, 477`

### Proposed fix

Remove the flag and the branch, or add the control the code expects.

### Acceptance criteria

- [ ] No dead state in `AddTaskView`.

---

## N17 — The auth screen mixes `LiveData`, `StateFlow`, and a direct read

**Suggested labels:** `tech-debt`, `priority: low`, `area: ui`, `audit`

### Summary

`AuthViewModel` exposes `LiveData` while the other ViewModels use `StateFlow`.
`TaskSettingsView` calls `getCurrentUserEmail()` during composition, so the header never
updates.

### Why it matters

Two state mechanisms, and a header that shows a stale email.

### Evidence

- `app/src/main/java/com/myapp/tadu/view_model/AuthViewModel.kt:33-39`
- `app/src/main/java/com/myapp/tadu/TaskSettingsView.kt:89`

### Proposed fix

Use `StateFlow` for auth state and expose the email as state.

### Acceptance criteria

- [ ] One state type per ViewModel.
- [ ] The header updates when the account changes.
