# Architecture

Tadu is a single-module Android app that follows MVVM with a repository layer. The
local Room database is the primary source of truth for reads; Firestore holds a
per-user cloud copy that is pulled on sign-in and updated on writes.

## Layers

```mermaid
flowchart LR
    UI["Compose UI<br/>screens, components"] --> VM["ViewModels<br/>TaskViewModel, AuthViewModel, SettingsViewModel"]
    VM --> Repo["Repositories<br/>TaskRepository, UserRepository"]
    Repo --> Room[("Room<br/>task-table")]
    Repo --> Firestore[("Cloud Firestore<br/>users/{uid}/tasks")]
    VM --> Scheduler["ReminderScheduler"]
    Scheduler --> Alarm["AlarmManager"]
    Alarm --> Receiver["ReminderReceiver"]
    Receiver --> Notification["Notification"]
    Boot["BootReceiver"] --> Scheduler
    VM --> Settings["SettingsRepository<br/>DataStore"]
```

| Layer | Responsibility | Key types |
| --- | --- | --- |
| UI | Render state, forward user events | `MainActivity`, `HomeView`, `BottomNavScreens`, `AddTaskSpecifics`, `TaskCalendarView`, `TaskHistoryView`, `TaskReminderView`, `TaskSettingsView` |
| Presentation | Hold screen state, orchestrate use cases | `TaskViewModel`, `AuthViewModel`, `SettingsViewModel` |
| Domain/data | Read/write tasks, decide local vs. remote | `TaskRepository`, `UserRepository`, `TaskCloudService` |
| Persistence | Local database and preferences | `TaskDatabase`, `TaskDao`, `SettingsRepository` |
| Platform | Alarms, notifications, boot handling | `AndroidReminderScheduler`, `ReminderReceiver`, `BootReceiver` |

Dependencies are wired manually in `Graph` (application-scoped database, repository,
and scheduler) and through ViewModel factories. There is no DI framework; the graph is
small enough that adding one is optional.

## Data flows

### App start and authentication

1. `TaskListApp.onCreate()` creates the notification channel (API 26+ only) and calls
   `Graph.provide(context)`.
2. `MainActivity` observes the Firebase auth state through `AuthViewModel`.
3. When a user is present, `MainActivity` asks `SyncViewModel.sync()`, which calls
   `TaskRepository.syncFromCloud()`. That reads `users/{uid}/tasks` from Firestore and
   upserts each document into Room. The ViewModel exposes `SyncState`, so the UI shows
   a progress bar during the pull and a snackbar with Retry when it fails. When the
   pull finishes, `MainActivity` rebuilds the alarm schedule from Room.
4. On logout or account deletion, `TaskRepository.clearLocalTasks()` wipes the local
   task table so the next user starts clean. The repository keeps a session version, so
   a pull that was in flight before the wipe drops its rows instead of writing them back.

### Task writes

`TaskViewModel` launches repository calls on `Dispatchers.IO`. `TaskRepository`
performs the Room operation first, then mirrors the resulting task to Firestore via
`TaskCloudService.saveTask()` (or `deleteTask()` for hard deletes). Reminder
scheduling is handled by the ViewModel around those calls.

`TaskRepository.addTask()` assigns the task id and returns the stored task, so the
ViewModel schedules the reminder from the instance that has the real id.
`FirestoreTaskCloudService` catches Firestore failures and returns `Result.Error`, so a
failed mirror never reaches the UI as an exception and the local write still stands.
There is no retry queue yet (see debt below).

### Task reads

Room exposes `Flow<List<Task>>` queries for pending, completed, deleted, finished,
reminder, label, and per-id views. ViewModels expose those flows directly and Compose
collects them, so database changes recompose the UI automatically.

### Current date and time

`CurrentDate` (`time/`) is the only source of "today" for the screens. It emits a new date
at midnight and when the system reports a time, date, or time zone change.
`TaskViewModel.today` exposes it only while a screen is visible, so the clock is read again
when the app returns to the foreground. Composables take `today` from there instead of
calling `LocalDate.now()`. Tests pass their own clock.

`CurrentDate.minutes` does the same for the time. It ticks at the start of every minute, and
`TaskViewModel.now` exposes it only while a screen reads it. The Reminders screen, the
reminder card in the task sheet, and the bell on a task row compare reminders with that
value through `isReminderExpired` and `reminderTimeLeft`, not with
`System.currentTimeMillis()`. A task row reads it through `derivedStateOf`, so it
recomposes only when its reminder expires.

### Reminders

1. `TaskViewModel.addTask` / `updateTask` / `restoreTask` call
   `ReminderScheduler.schedule(task)` when `reminderTime` is in the future.
2. `AndroidReminderScheduler` checks the DataStore notification toggle and the
   `POST_NOTIFICATIONS` permission, then schedules an exact alarm (falling back to an
   inexact alarm when exact alarms are not permitted).
3. The `PendingIntent` request code is `task.id.toInt()`, so a task's alarm can be
   replaced or cancelled deterministically.
4. `ReminderReceiver` builds and posts the notification. It is private, with a public
   version that holds no task text for lock screens that hide sensitive content. `BootReceiver` and app start
   call `ReminderRescheduleManager.rescheduleAll()`, which cancels every tracked alarm
   and schedules each future reminder again. It runs after a reboot, an app update, a
   clock change, a time zone change, and when notifications are disabled or enabled.
5. `AndroidReminderScheduler` records the request code of every alarm it sets, so
   `cancelAll()` can clear alarms whose task rows are already gone.

## Data model

`Task` is a Room entity stored in the `task-table` table. Column names use kebab-case
and are quoted in DAO queries.

| Field | Type | Notes |
| --- | --- | --- |
| `id` | `Long` | Primary key, auto-generated by Room; used as the Firestore document ID |
| `title`, `description` | `String` | Free text |
| `date` | `Long` | Creation timestamp (epoch millis) |
| `address` | `String` | Optional location tag |
| `priority` | `String` | Priority level, from `1` (high) to `4` (normal) |
| `deadline` | `String` | Display deadline |
| `isDeleted`, `deletionDate` | `Boolean`, `Long?` | Soft-delete state |
| `isCompleted`, `completionDate` | `Boolean`, `Long?` | Completion state |
| `label` | `String` | User-defined label |
| `reminderTime` | `Long?` | Epoch millis for the alarm |
| `reminderText` | `String?` | Custom reminder text |
| `ownerUid` | `String` | Account that owns the row |
| `updatedAt` | `Long` | Last write time; the newest copy wins a merge |
| `cloudVersion` | `Long?` | `updatedAt` value confirmed in Firestore; local only |

### Firestore layout

```
users/{uid}                         User profile (User model)
users/{uid}/tasks/{taskId}          Task document (Task model, id = taskId)
```

The included [`firestore.rules`](../firestore.rules) restrict every document to its
owning user. Deploy them with `firebase deploy --only firestore:rules`.

## Settings

`SettingsRepository` wraps a Preferences DataStore named `settings` and stores:

- `theme_mode` — `SYSTEM`, `LIGHT`, or `DARK`
- `accent_color_index` — palette index (never a raw colour)
- `notifications_enabled` — global reminder toggle

The picked accent is used as it is for fills (`DynamicColors.niceColor`). Text and icons on
it use `onAccent`, and accent-coloured text and icons use `accentText`, which is also
`colorScheme.primary`. `AccentContrast.kt` derives both with a contrast of at least 4.5:1, so
new accents need no hand-picked text colours.

Priority colours come from `DynamicColors.priority()`: `fill` for the open checkbox, `icon`
(at least 3:1) for rings, flags, and stripes, and `text` (at least 4.5:1). Colours that ignore
the theme do not belong in `colors.xml`.

## Backup

Android Auto Backup is off (`android:allowBackup="false"`). The Room database holds
private task text and the app preferences hold the Firebase auth state, so neither is
eligible for cloud backup or device-to-device transfer. Tadu relies on Firestore for
cross-device data instead.

## Testing strategy

- **Unit tests** (`app/src/test`) target pure logic and repository/ViewModel behaviour
  using fakes for `TaskDao`, `TaskCloudService`, and `ReminderScheduler`.
- **Instrumentation tests** (`app/src/androidTest`) target Compose UI and device-only
  behaviour such as alarms and notifications.
  UI tests use `createUiTestRule()` and the waits in `UiWaits.kt`, which run effects on
  the main thread and allow for a slow device.
  Their in-memory database is never closed, because a write can outlive the screen.
- CI runs lint, JVM unit tests, and `assembleDebug`. Instrumentation tests require a
  device or emulator and are run locally.

## Key decisions

- **Room-first reads** — the UI never waits on the network to show data.
- **Write-through sync** — writes go local then remote. This keeps the common case
  simple, at the cost of no retry queue (see debt below).
- **Manual DI** — `Graph` and ViewModel factories keep the build simple for a
  single-module app.
- **AlarmManager for reminders** — reminders need exact, user-visible timing, so they
  are scheduled with `AlarmManager` rather than WorkManager.
- **Sealed `Screen` routes** — type-safe navigation destinations instead of raw strings
  at call sites.

## Known technical debt

These are deliberate starting points for future improvements, not blockers:

1. **Best-effort cloud sync.** Firestore failures are caught and returned as
   `Result.Error`, but writes are not queued or retried. A write made offline is only
   mirrored on the next successful repository call; there is no conflict resolution or
   `updatedAt` field. An outbox table plus WorkManager would make sync durable.
2. **Mutable `Task` model.** The entity uses `var` properties. Prefer immutable `val`
   properties with `copy()` to reduce accidental shared-state bugs.
3. **Full-pull sync.** Every pull reads all task documents. The merge uses `updatedAt`
   and `cloudVersion` (the write time the cloud confirmed) to order edits and to detect
   permanent deletes, but it does not read only the changes since the last pull.
4. **Long task IDs derived from UUID bits.** IDs are generated with
   `UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE`. Collisions are unlikely
   but not impossible; a string UUID would remove the risk.
5. **Reminder policy in three owners.** The "future only + notifications on" rule is
   checked in `ReminderRescheduleManager`, `AndroidReminderScheduler`, and the
   `TaskViewModel` write methods. Move it into one place.
6. **No alarm reconciliation by id.** `rescheduleAll()` cancels and rebuilds the whole
   schedule. Tracking which task needs which alarm would avoid resetting every alarm on
   each launch.
7. **Hardcoded strings.** Only `app_name` lives in `strings.xml`. Extract user-facing
   text for localisation and lint cleanliness.
8. **Material 2 and Material 3 coexist.** Plan a single design-system migration.
9. **Boilerplate instrumentation test.** `ExampleInstrumentedTest` is still a
   generated sample; replace it with behaviour tests as features change.
10. **Release signing is opt-in.** Release builds are unsigned unless a local
    `keystore.properties` exists; see the development guide before publishing.
