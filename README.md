# Purrdo

A to-do app for Android that keeps everything on your phone.

- Tasks with dates, times and reminders (Mark done and Snooze 10 min right from the notification)
- Subtasks: break a task into steps, tick them off one by one, and see how far you are (2/5) in the list
- Your own lists, and an app colour you choose (or match your wallpaper on Android 12+)
- Ramble: talk or type everything on your mind and Purrdo turns it into tasks. On phones that have Gemini Nano (for example Pixel 9 and later, Galaxy S25) the AI runs on the phone; on other phones simple rules on the phone do the sorting.
- Two home-screen widgets: a small one with today's progress, and a wide one you can tick tasks off in. Long-press the wide one to choose which list it shows.
- Photos of your own at the top, or a short video that plays silently while the app is open.
- Motion on every action: the check draws itself, rows slide and settle, the task opens out of its row, colours fade between themes.

Built with Kotlin, Jetpack Compose, Room, DataStore, Glance and ML Kit GenAI.

## Install on your phone

1. On your phone, open this repository's **Releases** page (signed in to GitHub) and download **purrdo.apk** from the newest version, such as v1.4.0. Ones marked **Pre-release** are test versions.
2. Open the downloaded file.
3. Android asks whether to allow installing apps from that source. Allow it for the app you opened the file with, then tap **Install**.
4. Open Purrdo and allow notifications so reminders can show.

Later versions install over the old one and keep your tasks. To make a new version, see [RELEASING.md](RELEASING.md).

## Build it yourself

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (API 35).
