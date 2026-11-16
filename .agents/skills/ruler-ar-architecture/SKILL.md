---
name: ruler-ar-architecture
description: >-
  Architecture, 3D ARCore/SceneView rendering, CameraX+IMU fallback mode,
  orange measurement line conventions, and Clean Architecture guidelines for the
  Ruler AR Android application. Activate before modifying any feature, UI, or
  measurement math in d:\Projects\Ruler.
---

# Ruler AR — Application Architecture & Design Skill

Use this skill whenever adding features, fixing bugs, or modifying UI/AR/math
in **Ruler AR** (`com.ruler.ar`).

## 1. Layer & Package Structure

- **Domain (`com.ruler.ar.domain`)** — Pure Kotlin, zero Android framework dependencies:
  - `model/MeasurementModels.kt`: `Point3D`, `MeasurementMode` (`TAPE`, `AREA`, `HEIGHT`, `RECTANGLE`, `LEVEL`), `UnitSystem`, `TrackingQuality`, `SnapMode`, `LevelReading`, `MeasurementSession`.
  - `math/GeometryCalculator.kt`: 3D Euclidean distance, Newell's 3D polygon area (`polygonArea3D`), `verticalHeight`, `rectangleDimensions`, `applySnap`, `planeSlopeDegrees`.
  - `math/TrigCalculator.kt`: Non-AR fallback trigonometry (`groundDistanceFromDepression`, `heightFromElevation`) and 2D reference calibration (`metersPerPixelFromReference`, `distance2DMeters`, `polygonArea2DSqMeters`).
  - `format/UnitFormatter.kt`: Metric (`mm`/`cm`/`m`/`m²`) and Imperial (`ft` + fractional `1/16"` `in` / `ft²`).
  - `repository/MeasurementRepository.kt`: Room persistence contract.
- **Data (`com.ruler.ar.data`)**:
  - `local/`: `RulerDatabase`, `MeasurementDao`, `MeasurementEntity`.
  - `sensor/ImuLevelMonitor.kt`: `TYPE_ROTATION_VECTOR` stream emitting `pitchDegrees`, `rollDegrees`, and `cameraElevationDegrees`.
  - `export/MeasurementExporter.kt`: Exports `PNG`, `PDF`, and `JSON` to `filesDir/exports/`.
- **UI (`com.ruler.ar.ui`)**:
  - `theme/Theme.kt`: Precision dark glassmorphic palette (`RulerObsidian`, `RulerGlassSurface`, `RulerGlassBorder`, `RulerCyan`, `RulerEmerald`, `RulerAmber`, `RulerOrange`, `RulerOrangeGlow`).
  - `ar/ArMeasureScreen.kt` & `ar/ArMeasureViewModel.kt`: Primary ARCore + SceneView (`2.2.1`) 3D measurement experience.
  - `fallback/FallbackMeasureScreen.kt`: CameraX + IMU Trigonometry + 2D Reference Calibration + Camera Spirit Level fallback when ARCore is unavailable.
  - `history/HistoryScreen.kt` & `history/HistoryViewModel.kt`: Saved sessions with `FloorplanMiniPreview` Canvas, `SnapshotThumbnail`, and share exports.

## 2. Mandatory Design & AR Contracts

1. **ARCore Must Remain Optional:**
   - Keep `android:required="false"` on `android.hardware.camera.ar` and `android:value="optional"` (with `tools:replace="android:value"`) on `com.google.ar.core` in `AndroidManifest.xml`.
   - Always check `ArCoreApk.getInstance().checkAvailability(context)` at startup and route unsupported devices to `FallbackMeasureScreen`.
2. **Vivid Orange Measurement Lines:**
   - Active distance/height measurement lines MUST use `RulerOrange` (`#FF6D00`) with `RulerOrangeGlow` (`#55FF6D00`) in both 2D Canvas overlays (`ArMeasureScreen`, `FallbackMeasureScreen`) and 3D Filament `CylinderNode` beams.
   - Support touch-and-drag line drawing in `FallbackMeasureScreen` (`TRIG_HEIGHT` and `REF_2D`) and pin dragging in `ArMeasureScreen`.
3. **Accurate 2D Segment Labels:**
   - Position projected segment distance badges using `Modifier.offset { IntOffset(...) }` centered on pixel coordinates (`onSizeChanged` width/height), never `dp`-divided padding.
4. **3D Glassmorphic HUD:**
   - Use `RulerGlassSurface` backgrounds with `1.dp` `RulerGlassBorder` outlines, `LocalHapticFeedback` on point placement/snapping, and `PixelCopy` window snapshots on Save.
5. **Test Coverage:**
   - Any new math or unit formatting function in `domain/` MUST have corresponding JUnit4 unit tests in `app/src/test/java/com/ruler/ar/domain/`.
