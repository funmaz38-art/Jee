# JEE 360

A native Kotlin Android syllabus and marks tracker built from the supplied `index.html` blueprint. It includes all 86 Physics, Chemistry, and Mathematics chapters, the fixed chapter weightages, per-chapter accuracy, local progress storage, and a resizable home-screen widget that mirrors the full dashboard. The checklist is opened only by tapping **CHE LEFT**.

The app has no WebView, ads, external app dependencies, or Internet permission. Checklist changes are stored on-device in `SharedPreferences` and immediately refresh the widget.

## Build

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub Actions workflow at `.github/workflows/build-apk.yml` builds it on Ubuntu with JDK 17 and uploads it as the `app-debug` artifact.

## Download

[Download the verified APK](https://raw.githubusercontent.com/funmaz38-art/Jee/main/downloads/app-debug.apk)
