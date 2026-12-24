# tick.sh

A minimalist, light-mode daily focus timer, task manager, statistics calendar, and timeline app for Android built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, and **Firebase Firestore**.

`tick.sh` pairs a distraction-free Warm Paper & Deep Sage aesthetic with a **5:00 AM daily reset**—keeping late-night study sessions and daily tasks cleanly anchored to the same study day.

---

## Features

- **5:00 AM Daily Reset** — Both focus session logging and task due-date rollover reset at **5:00 AM local time**. Sessions spanning 5:00 AM split automatically across study days, and a live clock strip shows exact `% of day left`.
- **Background-Safe Focus Timer & Dynamic Dark Mode** — Start and stop sessions with a single tap (no mandatory subject splitting). While the timer is running, the entire app smoothly shifts into a distraction-free **Warm Charcoal & Soft Sage** dark mode and returns to Warm Paper light mode when stopped. Powered by an Android **Foreground Service** (`specialUse`) with a live Chronometer status-bar notification and an inline **Stop & Save** action.
- **Exam D-Day Countdowns** — Add unlimited cloud-synced exam dates; the closest upcoming exam (`D-Day`, `D-14`, etc.) is automatically featured in a fixed-position slot on your Focus screen without shifting any layout elements.
- **Monthly & Weekly Statistics** — Defaults to a YPT-inspired monthly heatmap calendar in a 5-tier warm sage scale (`0+`, `4+`, `7+`, `10+`, `12+`) and switches cleanly to a **Weekly** calendar view (Mon–Sun, 5:00 AM reset) with a 7-day vertical bar chart, weekly summary (**Week total**, **Daily avg**, **Best day**), tap-any-day detailed breakdown (**Total focus time**, **Max focus time**, **Start time**, **End time**, session & task counts), and a 24-hour **5 AM – 5 AM hourly focus rhythm chart**.
- **Chronological 5 AM – 5 AM Timeline** — Review your entire study day with idle gap rows, `# break` markers, and proportional vertical sage session cards. Tap `+` on any gap to manually log missed sessions, or edit/label/delete any auto-logged session with Undo support.
- **Flexible Daily Tasks & Overdue Rollover** — New tasks default to today with one-tap **Today**, **Tomorrow**, or Material 3 **Date Picker** selection. Unchecked past tasks surface in a dedicated **Overdue** section pinned above **Tasks**, alongside **Upcoming**, collapsible **Completed**, and archived **History**.
- **Dual-Mode Reminders & Two Home Screen Widgets** — Per-task time reminders, daily evening nudge, morning overdue check-in, a compact **2×1 Focus Timer widget** with live time, closest exam `D-X` badge, and one-tap Start/Stop control, plus an interactive **Checklist widget** with Quick Add (`+`).
- **Leaderboard & Custom Teams** — Includes the global **Leaderboard** for all active members plus private invite-only **Custom Teams** with shareable `ticksh://join/CODE` links, 6-character join codes, and post-creation name/description editing for team creators. Switch between **Today** (default), **Weekly** (Mon–Sun), and **Monthly** views with real-time ticking teammate totals, compact live session countups, and proportional progress bars where 1st place = `100%` (while tasks, exam D-Days, and email stay strictly private), protected by anti-spam/anti-doxxing checks and Owner/Admin moderation tools.
- **Google Account Sign-In & Cloud Sync** — Sign in with Google via Jetpack **Credential Manager** to sync tasks, focus sessions, exam D-Days, stats, and Teams securely to **Cloud Firestore**, backed by a local Room mirror for instant widget updates.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 (`enableEdgeToEdge()`) |
| Typography | Inter + JetBrains Mono (bundled static fonts with tabular numerals) |
| Architecture | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| Cloud & Auth | Firebase Authentication (Google Sign-In via Credential Manager), Cloud Firestore |
| Local Mirror & Prefs | Room Database (KSP) + Jetpack DataStore Preferences |
| Background Timer | Android `ForegroundService` (`specialUse`) + live Chronometer notification |
| Reminders & Widget | `AlarmManager`, `NotificationCompat`, `AppWidgetProvider`, `RemoteViewsService` |

---

## Downloads & Multi-Platform Sync (Android · Web · Windows)

All three platforms connect to the exact same Firebase Firestore database and sync **tasks, focus sessions, Exam D-Days, Teams, and live studying status (including automatic dark mode)** in real time when signed in with the same Google account:

- **Android APK**: [`releases/tick-sh-v8-debug.apk`](releases/tick-sh-v8-debug.apk)
- **Windows Desktop (`.exe`)**: [`releases/tick-sh-windows-x64.exe`](releases/tick-sh-windows-x64.exe) (5.3 MB native Windows GUI executable) or zipped [`releases/tick-sh-windows-x64.zip`](releases/tick-sh-windows-x64.zip) (2.3 MB) — Double-click to launch a frameless desktop window (`http://localhost:45781`) with no console window, persistent Google sign-in, and zero installation required.
- **Static Website (Netlify Drag & Drop)**: [`web/`](web/) — Pure static HTML/CSS/ES-Modules with zero build step. Drag and drop the `web/` folder onto [Netlify Drop](https://app.netlify.com/drop) to publish immediately.
  > **One-time Firebase note for Netlify:** After deploying, add your new Netlify hostname (e.g., `your-site.netlify.app`) under **Firebase Console → Authentication → Settings → Authorized domains** for project `gen-lang-client-0318020251` so Google Sign-In works on your live domain. (`localhost` for the Windows `.exe` is already authorized by default.)

---

## Build & Run

1. Clone the repository:
   ```bash
   git clone https://github.com/<your-username>/tick-sh.git
   cd tick-sh
   ```
2. Build the Android debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   The output APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
3. Run Android unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Rebuild the Windows `.exe` (optional, requires Go 1.23+, or run the included GitHub Actions workflow `.github/workflows/build-windows.yml`):
   ```bash
   mkdir -p /tmp/ticksh-win-build && cp windows/main.go windows/go.mod /tmp/ticksh-win-build/ && cp -r web /tmp/ticksh-win-build/web
   (cd /tmp/ticksh-win-build && GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags="-s -w -H=windowsgui" -o "$OLDPWD/releases/tick-sh-windows-x64.exe" .)
   ```

---

## Permissions

- `INTERNET` — Cloud Firestore sync and Google Sign-In.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` — Keeps the active focus timer running reliably in the background with a visible status-bar timer notification.
- `POST_NOTIFICATIONS` *(runtime, Android 13+)* — Background focus timer status notification and optional task/daily reminders.
- `RECEIVE_BOOT_COMPLETED` — Restores scheduled local reminders and refreshes the home screen widget after a device reboot.

---

## License

This project is open source and available under the [MIT License](LICENSE).
