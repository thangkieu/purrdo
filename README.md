# Tick

A to-do app for Android that keeps everything on your phone.

- Tasks with dates, times and reminders (Mark done and Snooze 10 min right from the notification)
- Your own lists, and an app colour you choose (or match your wallpaper on Android 12+)
- Ramble: talk or type everything on your mind and Tick turns it into tasks. On phones that have Gemini Nano (for example Pixel 9 and later, Galaxy S25) the AI runs on the phone; on other phones simple rules on the phone do the sorting.
- Two home-screen widgets: a small one with today's progress, and a wide one you can tick tasks off in. Long-press the wide one to choose which list it shows.
- Motion on every action: the check draws itself, rows slide and settle, the task opens out of its row, colours fade between themes.

Built with Kotlin, Jetpack Compose, Room, DataStore, Glance and ML Kit GenAI.

## Install on your phone

1. Open the latest run under **Actions** in this repository and download **tick-apk**. Unzip it to get `app-debug.apk`.
2. Copy the APK to your phone (or download it there) and open it.
3. Android asks whether to allow installing apps from that source. Allow it for the app you opened the file with, then tap **Install**.
4. Open Tick and allow notifications so reminders can show.

Each new build is signed with the same key, so later versions install over the old one and keep your tasks.

## Build it yourself

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (API 35).
