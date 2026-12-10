# ZXC Panel – floating overlay app

- Kotlin, minSdk 24, targetSdk 34, package `com.zarar.zxcoverlay`
- `MainActivity` asks for "Display over other apps" and has START / STOP
- `OverlayService` (foreground service) shows a draggable bubble; tap it to expand a panel with 4 buttons and a close (✕) button
- Put your own logic in `OverlayService.onButtonToggled(index, enabled)`

## Build
Push to GitHub -> Actions -> "Build Debug APK" -> download the `ZxcOverlay-debug-apk` artifact.
Or locally: open in Android Studio and press Run.
