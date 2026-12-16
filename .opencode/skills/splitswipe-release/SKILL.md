---
name: splitswipe-release
description: Build R8 release APKs for SplitSwipe, publish a GitHub Release with notes comparing changes since the previous version, and install and verify the release on the developer's Pixel phone. Use when cutting/publishing a new version, building release APKs, or installing R8 builds on the Pixel.
---

# SplitSwipe Release

Build the R8-minified phone release, publish a GitHub Release with merged notes comparing changes since the previous release, and install the release on the developer's Pixel phone.

### Preconditions

- Clean `main` synced with `origin` (`git status --short --branch`), on JDK 21 (SplitSwipe compiles with JVM 21).
- `app/build.gradle.kts` has the next `versionCode` (+1) and matching `versionName`. SplitSwipe has a single `:app` module — there is no Wear OS companion to bump or build.
- Release signing: `app/build.gradle.kts` currently has no `signingConfig`, so `assembleRelease` produces an unsigned APK. Sign it with `apksigner` using the release keystore (keystores are gitignored; never commit keys or passwords), or configure a release signing config first.
- `gh` is authenticated for the repo (`gh auth status`) and `adb` sees the phone (`adb devices -l`).

### 1. Build the release APK

```bash
./gradlew :app:assembleRelease
```

This runs `minifyReleaseWithR8`, resource shrinking and `lintVitalRelease`.

Output:

- `app/build/outputs/apk/release/app-release.apk`

### 2. Sign and verify the APK

If Gradle did not sign it, sign the output with your release keystore, then verify the signature:

```bash
APKSIGNER=$(ls -d ~/Android/Sdk/build-tools/*/apksigner | sort -V | tail -1)
"$APKSIGNER" verify --print-certs app/build/outputs/apk/release/app-release.apk | grep -E "certificate SHA-256|DN"
```

Do not publish or install an unsigned release APK.

### 3. Stage the release asset

```bash
VERSION=1.0.0    # versionName from app/build.gradle.kts
TAG="v${VERSION}"
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk "dist/splitswipe-${TAG}.apk"
```

### 4. Tag and publish the GitHub Release

Inspect what changed since the previous release tag so the notes summarise the delta honestly:

```bash
PREV=v0.9.0     # previous release tag (`git tag --sort=-creatordate | head -1` or `gh release list -L 3`)
git log --oneline "${PREV}..HEAD"
```

Write the release notes to a temp file (e.g. `/tmp/opencode/release-notes-${VERSION}.md`). Follow the `## Changes since <prev>` format with short sections for the user-visible changes and a `### Downloads` section listing `splitswipe-${TAG}.apk`. For the first release, list the initial feature set instead of a diff.

Publish:

```bash
git tag "$TAG"
git push origin "$TAG"
gh release create "$TAG" \
  "dist/splitswipe-${TAG}.apk" \
  --title "$VERSION" \
  --notes-file "/tmp/opencode/release-notes-${VERSION}.md" \
  --latest
```

Verify the release and its asset (do not use unsupported `--json isLatest`; `isLatest` is not a field):

```bash
gh release view "$TAG" --json tagName,name,isPrerelease,isDraft,publishedAt,url,assets
gh release list -L 3
```

### 5. Install the R8 release on the Pixel phone

Discover the serial from `adb devices -l` by model (`Pixel_9`) — serials change between sessions. The package id is `com.splitswipe.app`:

```bash
PIXEL=adb-52220DLAQ001KK-Yiyw5t._adb-tls-connect._tcp

adb -s "$PIXEL" install -r "dist/splitswipe-${TAG}.apk"
adb -s "$PIXEL" shell am start -n com.splitswipe.app/.MainActivity
adb -s "$PIXEL" shell dumpsys package com.splitswipe.app | grep -m2 -E "versionCode|versionName"
```

Confirm on the device:

- Install prints `Success`.
- `dumpsys package` shows the new `versionCode` and `versionName` (no `-debug` suffix).
- The app launches (`pidof com.splitswipe.app` non-empty) and, because SplitSwipe is powered by Shizuku, check the Shizuku permission prompt/access works before announcing success.

### 6. Commit follow-up docs

If this skill or other docs were edited after tagging, commit and push them on `main` without moving the release tag. Keep `dist/` untracked/uncommitted (build artifact).

### Gotchas

- Release builds are minified + shrunk; verify R8 output on device (launch and check logcat) before announcing success — Shizuku/accessibility-service reflection is the kind of code R8 can strip.
- SplitSwipe has no debug `applicationIdSuffix`, so debug and release both use `com.splitswipe.app`. Installing release with `-r` over a debug build signed with the debug keystore fails with a signature mismatch; uninstall the debug copy first if needed.
- Never commit signing keystores (`*.keystore` / `*.jks`) or passwords.
