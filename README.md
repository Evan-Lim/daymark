# Daymark

A minimalist, light-mode daily task manager for Android built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**.

Daymark is designed around a simple daily discipline: every task you add is automatically due **today**, and anything left unchecked rolls into a dedicated **Overdue** section the next morning—keeping your focus calm, honest, and uncluttered.

---

## Features

- **Automatic Today Due Dates** — Capture tasks in seconds with zero date-picking overhead; every new task defaults to today's local calendar date.
- **Dedicated Overdue Rollover** — Unchecked tasks from previous days automatically appear in an Overdue section pinned above Today, complete with days-overdue tags, quick check-off, and one-tap **Move to today** (individually or all at once).
- **Dual-Mode Local Reminders**
  - **Per-task reminders** with quick presets (*In 1 hr*, *5:00 PM*, *8:00 PM*) or a custom Material 3 time picker, plus an inline **Mark done** notification action.
  - **Daily evening nudge** (configurable time, notifies only if unchecked tasks remain) and optional **morning overdue check-in**.
  - Automatic rescheduling across device reboots and timezone/date changes.
- **Interactive Home Screen Widget** — Warm-paper Material You checklist widget showing overdue counts and active tasks that you can check off directly from your home screen, paired with a **Quick Add (`+`)** button that opens the task composer immediately.
- **Offline-First Local Storage** — Powered by **Room** (SQLite) for tasks and **Jetpack DataStore** for reminder preferences. Zero accounts, zero cloud tracking, instant startup.
- **Warm Paper & Sage Aesthetic** — Light-mode Material 3 palette paired with locally bundled **Inter** typography, subtle hairline borders, collapsible **Completed Today** section, and a **History** archive for past days.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 (`enableEdgeToEdge()`) |
| Typography | Inter (bundled static font resource) |
| Architecture | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| Local Persistence | Room Database (KSP) + Jetpack DataStore Preferences |
| Reminders | `AlarmManager`, `NotificationCompat`, `BroadcastReceiver` |
| Home Screen Widget | `AppWidgetProvider`, `RemoteViewsService` (`ListView`) |
| Testing | JUnit 4, Robolectric, Kotlin Coroutines Test |

---

## Architecture Overview

```text
UI (Compose Screens & Sheets)
 ├── TodayScreen (Overdue, Due Today, Completed Today)
 ├── TaskComposerSheet (Auto Due Today + Per-Task Reminder)
 ├── RemindersScreen (Daily Nudge, Morning Overdue, Pin Widget)
 └── HistoryScreen (Archived Past Days)
        │
        ▼
DaymarkViewModel (StateFlow + Date Rollover Sync)
        │
        ├──▶ TaskRepository ──▶ Room (AppDatabase / TaskDao)
        ├──▶ ReminderPreferencesRepository ──▶ DataStore
        ├──▶ ReminderScheduler ──▶ AlarmManager & ReminderReceiver
        └──▶ DaymarkWidgetProvider ──▶ DaymarkWidgetService (Home Screen)
```

---

## Getting Started

### Prerequisites

- **Android Studio** (Meerkat / Narwhal or newer recommended)
- **JDK 11+**
- **Android SDK** (`compileSdk 37`, `minSdk 24`)

### Download Pre-built APK

A ready-to-install debug APK is included directly in this repository:

- [`releases/daymark-v1.0-debug.apk`](releases/daymark-v1.0-debug.apk)

### Build & Run

1. Clone the repository:
   ```bash
   git clone https://github.com/<your-username>/daymark.git
   cd daymark
   ```
2. Open the project in Android Studio and run on an emulator or physical device, or build the debug APK from the command line:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   The output APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Run Tests

```bash
./gradlew :app:testDebugUnitTest
```

---

## Permissions

Daymark follows a strict least-privilege, offline-only permission model:

- `POST_NOTIFICATIONS` *(runtime, Android 13+)* — Used only when you enable daily nudges or per-task reminders.
- `RECEIVE_BOOT_COMPLETED` — Restores scheduled local reminders and refreshes the home screen widget after a device reboot.

No internet, location, or external storage permissions are required.

---

## License

This project is open source and available under the [MIT License](LICENSE).
