# SplitSwipe

A standalone, minimalist Android app that adds a **two-finger swipe-up split screen gesture** powered by [Shizuku](https://shizuku.rikka.app/).

Swipe up with 2 fingers from the bottom of the screen to split or unsplit the current app.

## How it works

1. **Shizuku** acts as the privileged backbone — SplitSwipe prompts for Shizuku access on launch.
2. Enabling the toggle binds a lightweight `AccessibilityService` (`SplitScreenShortcutService`) to Android's system two-finger accessibility gesture (`accessibility_gesture_targets`).
3. When triggered, SplitSwipe queries the top resumed task and toggles split screen directly through `WMShell` (`moveToSideStage` / `exitSplitScreen`).

## Requirements

- Android 8.0 (API 26) or newer (gesture navigation recommended)
- [Shizuku](https://shizuku.rikka.app/) installed and running

## Building

```bash
./gradlew assembleDebug
```

## Credits

Split-screen gesture mechanism cherry-picked from [Essentials](https://github.com/sameerasw/essentials) (MIT License).
