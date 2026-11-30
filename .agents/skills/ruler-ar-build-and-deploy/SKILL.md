---
name: ruler-ar-build-and-deploy
description: >-
  Build, JUnit4 domain test suite, R8/ProGuard verification (Kotlinx Serialization,
  ML Kit Object Detection, Glance, ARCore/Filament, Room v2), signed release APK
  packaging, ADB installation, Room v1->v2 migration smoke checks, and widget/shortcut
  deep-link testing for Ruler AR v2.1 in d:\Projects\Ruler.
---

# Ruler AR v2.1 — Build, Test & Deploy Skill

Follow this runbook whenever compiling, unit-testing, packaging, or deploying **Ruler AR** (`com.ruler.ar`, `versionName = "2.1.0"`, `versionCode = 3`).

---

## 1. Toolchain & SDK Environment

- **Gradle JDK:** Always use **JDK 17** (`C:\Program Files\Java\jdk-17`). `gradle.properties` configures `org.gradle.java.home`, and PowerShell invocations MUST set:
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
  ```
- **Android SDK & Versions:**
  - SDK Path (`local.properties`): `C:\Users\ADMIN\AppData\Local\Android\Sdk`
  - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`
  - Kotlin `2.0.21` + Compose Compiler + `kotlin-serialization` + KSP `2.0.21-1.0.28` + AGP `8.7.3` + Gradle `8.13`

---

## 2. Standard Build & Unit-Test Verification

1. **Run All Domain JUnit4 Unit Tests:**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat testDebugUnitTest --no-daemon
   ```
   - Exercises:
     - `AutoDimensionSolverTest` (unified `P/S/H/V` telemetry, PCA rotated 3D box & cylinder point-cloud fit, 2D-box + support-plane solver, non-AR IMU camera solver, EMA stabilizer)
     - `SpatialGeometryEngineTest` (orthogonal $90^\circ$ rectangles, camera-ray vertical extrusion, 3D volumes, room net/gross wall areas, surface-normal quaternions, magnetic snapping)
     - `ProUnitFormatterTest` (metric/imperial units, `BigDecimal` rounding, `1/8"`/`1/16"`/`1/32"`/decimal fractions, volume units)
     - `UtilityAndCodecTest` (screen DPI credit-card calibration, isotropic Photo Ruler scaling, polymorphic `SceneJsonCodec` round-trip, legacy v1 migration)
     - `DxfCadGeneratorTest` (AutoCAD `DXF` layers/entities & `CSV` schedule generation)
     - `TrigCalculatorTest` (IMU depression/elevation trigonometry)

2. **Run a Single Targeted Test Class:**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat testDebugUnitTest --tests "com.ruler.ar.domain.math.AutoDimensionSolverTest" --no-daemon
   ```

3. **Build Signed Production Release APK (R8 Minification + Resource Shrinking + Lint Vital):**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat assembleRelease --no-daemon
   ```
   - Signed Output APK: `d:\Projects\Ruler\app\build\outputs\apk\release\app-release.apk`
   - Signing Config: Uses `app/ruler-release.jks` (`RULER_KEYSTORE_PASS` / `RULER_KEY_PASS` env vars with fallback defaults in `app/build.gradle.kts`).

---

## 3. R8 / ProGuard Checklist (`app/proguard-rules.pro`)

Whenever adding new serialized models, native dependencies, Room entities, or Glance widgets, ensure `app/proguard-rules.pro` keeps:
- **Kotlinx Serialization:** `@Serializable` classes, `Companion`, `KSerializer`, `$$serializer` generated classes, and `com.ruler.ar.domain.model.**` (required for polymorphic `SceneItem` JSON persistence in Room & exports).
- **Jetpack Glance AppWidget:** `androidx.glance.**` and `com.ruler.ar.widget.**` (`RulerQuickToolsWidgetReceiver` is instantiated by the Android launcher).
- **ML Kit On-Device Object Detection:** `com.google.mlkit.**`, `com.google.android.gms.**`, and `com.google.android.odml.**`.
- **ARCore, SceneView & Filament JNI:** `com.google.ar.core.**`, `io.github.sceneview.**`, `dev.romainguy.kotlin.math.**`, and `com.google.android.filament.**`.
- **Room v2 & Hilt:** `ProjectEntity`, `SavedSceneEntity`, `ProjectWithCountRow`, `ProjectDao`, and `@HiltViewModel` / `@AndroidEntryPoint` classes.

---

## 4. ADB Device Deployment & Live Smoke Testing

1. **Detect Connected Android Devices:**
   ```powershell
   $env:PATH += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
   adb devices -l
   ```

2. **Stream-Install Release APK (Preserving App Data to Verify `MIGRATION_1_2`):**
   ```powershell
   adb -s <SERIAL> logcat -c
   adb -s <SERIAL> install -r "d:\Projects\Ruler\app\build\outputs\apk\release\app-release.apk"
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity
   ```

3. **Verify Live Process & Zero Crash Logs:**
   ```powershell
   adb -s <SERIAL> shell pidof com.ruler.ar
   adb -s <SERIAL> logcat -d -t 80 *:E | Select-String -Pattern "com.ruler.ar|AndroidRuntime|FATAL"
   ```
   - *Note:* OPPO/ColorOS devices restrict `adb shell pm grant`; grant `CAMERA` permission interactively via `CameraPermissionGate` on-device (or tap *"Use On-Screen 2D Ruler Instead"* to verify camera-free utility mode).

4. **Smoke-Test Widget & App-Shortcut Deep-Link Targets via ADB:**
   ```powershell
   # Launch directly into Room Floor Plan scanner
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target room_plan

   # Launch directly into On-Screen 2D Physical Ruler
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target screen_ruler

   # Launch directly into Photo Ruler
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target photo_ruler

   # Launch directly into Spirit & Laser Level
   adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target bubble_level
   ```

---

## 5. Git & GitHub Hygiene

- Run `git status --short` before committing to ensure temporary build outputs are ignored.
- **Never commit** `*.jks` / `*.keystore` (`app/ruler-release.jks`) or `local.properties` (both are git-ignored in `.gitignore`).
- Commit and push verified milestones to `origin/main` only when requested by the user.
