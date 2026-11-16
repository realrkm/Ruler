---
name: ruler-ar-build-and-deploy
description: >-
  Build, unit-test, R8/ProGuard verification, release APK signing, ADB device
  deployment, and GitHub push workflow for the Ruler AR Android project.
  Activate whenever building, testing, or deploying d:\Projects\Ruler.
---

# Ruler AR — Build, Test & Deploy Skill

Follow this runbook when compiling, testing, packaging, or installing **Ruler AR** on a physical Android device.

## 1. Environment & JDK Requirements

- **Gradle JDK:** Always use **JDK 17** (`C:\Program Files\Java\jdk-17`). `gradle.properties` sets `org.gradle.java.home`, and shell commands should set:
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
  ```
- **Android SDK:** `local.properties` points to `C:\Users\ADMIN\AppData\Local\Android\Sdk` (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`).

## 2. Standard Verification Commands

1. **Compile & Run Unit Tests:**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat testDebugUnitTest --no-daemon
   ```
2. **Build Signed Production Release APK (R8 + Resource Shrinking):**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat assembleRelease --no-daemon
   ```
   - Output APK: `app\build\outputs\apk\release\app-release.apk`
   - Keep `app\proguard-rules.pro` updated for ARCore, SceneView, Filament, Room, and Hilt whenever adding new reflected/JNI classes.

## 3. Device Installation & Smoke Check (ADB)

1. **List Connected Devices:**
   ```powershell
   $env:PATH += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
   adb devices -l
   ```
2. **Install & Launch Release APK:**
   ```powershell
   adb -s <SERIAL> install -r "d:\Projects\Ruler\app\build\outputs\apk\release\app-release.apk"
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity
   ```
3. **Verify Process & Crash Logs:**
   ```powershell
   adb -s <SERIAL> shell pidof com.ruler.ar
   adb -s <SERIAL> logcat -d -t 80 *:E | Select-String -Pattern "com.ruler.ar|AndroidRuntime|FATAL"
   ```
   - *Note:* OPPO/ColorOS devices block `adb shell pm grant` over ADB by default; grant `CAMERA` permission on-device via the app's `PermissionGate` UI.

## 4. Git & GitHub Hygiene

- Commit and push verified changes to `origin/main` after each milestone.
- **Never commit** `*.jks` / `*.keystore` (`app/ruler-release.jks`) or `local.properties` (both are excluded by `.gitignore`).
