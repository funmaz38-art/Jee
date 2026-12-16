# JEE Syllabus 4x2 Widget

An offline Kotlin Android app centered on an interactive, resizable home-screen widget. The widget contains both the dashboard and the syllabus checklist; chapter actions, filters, and accuracy controls run in place without opening the launcher activity. Only the custom-chapter `+` control opens the small input dialog.

All 86 fixed chapter records and default completed chapters are ported from the supplied `JEE Syllabus 4x2 Widget.html`. User state, custom chapters, filters, and widget mode are kept locally in `SharedPreferences`. The app requests no Internet permission and uses no WebView, ads, or network services.

## Build

```sh
./gradlew assembleDebug --no-daemon
```

GitHub Actions builds the debug APK on Ubuntu with Temurin JDK 17 and uploads it as `JEE-Syllabus-4x2-Widget-APK`.
