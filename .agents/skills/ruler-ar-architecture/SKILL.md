---
name: ruler-ar-architecture
description: >-
  Comprehensive Clean Architecture, Zero-Tap ML Kit + Depth/Plane 3D Auto-Object
  Dimensioning, 15-tool ARCore/SceneView studio, Auto-Wall Room Floor Planner,
  6-tool Unified Utility Suite, Room v2 persistence, DXF/PDF/PNG/CSV/JSON exporters,
  and Glance Widget deep-link contracts for Ruler AR v2.1. Activate before
  modifying any feature, UI, persistence, or geometry math in d:\Projects\Ruler.
---

# Ruler AR v2.1 — Application Architecture & Design Skill

Use this skill whenever adding features, fixing bugs, or modifying UI, zero-tap computer vision, 3D AR rendering, persistence, CAD exports, or geometry math in **Ruler AR** (`com.ruler.ar`, v2.1.0).

---

## 1. Clean Architecture Layer & Package Map

### 1.1 Domain Layer (`com.ruler.ar.domain`) — Pure Kotlin (Zero Android Imports)
- **`model/SceneModels.kt`**:
  - Primitives: `@Serializable Point3D(x, y, z, id)`, `Vector3D`, `QuaternionData`, `NormalizedPoint2D(u, v, id)`, `NormalizedRect2D`.
  - Tool Enums: `ArToolCategory` (`AUTO_AI`, `LINEAR`, `SHAPES_2D`, `VOLUMES_3D`, `ROOM_PLAN`), `ArTool` (15 3D tools, defaulting to `AUTO_OBJECT`), `UtilityTool` (6 non-AR tools, defaulting to `AUTO_CAMERA_OBJECT`).
  - Zero-Tap Detection Models: `DetectedShapeKind` (`BOX_3D`, `CYLINDER_3D`, `WALL_RECTANGLE`, `SURFACE_POLYGON`), `LiveAutoDetectedObject`, `AutoScannedWall`.
  - Settings & Units: `LengthUnit` (`MM`, `CM`, `M`, `AUTO_METRIC`, `INCH`, `FEET_INCHES`, `FEET_DECIMAL`, `YARD`), `InchFractionPrecision` (`1/8"`, `1/16"`, `1/32"`, `DECIMAL`), `VolumeUnit` (`m³`, `L`, `ft³`, `yd³`), `BeamColorPreset`, `UserSettings`.
  - Polymorphic Scene Hierarchy: `@Serializable sealed interface SceneItem` with 12 concrete types:
    - `Line`, `Polyline`, `RangefinderPin`, `Height`, `Angle`
    - `Rectangle`, `Circle`, `PolygonArea`
    - `BoxVolume`, `CylinderVolume`, `ExtrudedPolygonVolume`
    - `RoomPlan` (contains `floorCorners: List<Point3D>`, `ceilingHeightMeters: Float`, and `openings: List<WallOpening>` for `DOOR` and `WINDOW` cutouts).
  - Workspace Models: `ProjectFolder`, `SavedScene`, `SceneSourceType`, `TrackingQuality`, `LevelReading`, `SnapType`, `MagneticSnapResult`.
- **`math/SpatialGeometryEngine.kt`**:
  - Core 3D geometry: `distance`, `midpoint`, `totalPathLength`, `verticalHeight`, Newell's 3D planar `polygonArea3D`, `angleDegrees`, `angleArcPoints3D`.
  - Orthogonal & Curved Shapes: `buildOrthogonalRectangle` (projects 3rd point onto $\hat{\mathbf{n}} \times \hat{\mathbf{u}}$ for true $90^\circ$ corners at any room yaw), `rectangleMetrics`, `circleMetrics`, `sampleCirclePoints3D`.
  - 3D Volumes & Room Metrics: `boxVolumeMetrics`, `cylinderVolumeMetrics`, `extrudedPolygonVolumeMetrics`, `roomPlanMetrics` (computes floor area, perimeter, gross wall area, door/window cutout area, **net paintable wall area**, room volume, and per-wall `WallSegmentInfo`).
  - **Camera-Ray Vertical Axis Extrusion (`extrudeAlongVerticalAxis`)**: Intersects live camera center ray $\mathbf{R}(s) = \mathbf{C} + s\hat{\mathbf{v}}$ with gravity-aligned vertical axis $\mathbf{L}(t) = \mathbf{P}_{\text{base}} + t\hat{\mathbf{y}}$ via closest-point skew-line math ($t = \frac{b e - d}{1 - b^2}$, rejecting intersections behind camera where $s \le 0.05\text{ m}$).
  - **Surface-Normal Alignment (`normalToUpQuaternion`)**: Rotates $+Y$ onto any detected floor, vertical wall, sloped ramp, or ceiling normal $\hat{\mathbf{n}}$ (handling the $\hat{\mathbf{n}} = (0,-1,0)$ $180^\circ$ singularity).
  - **Magnetic Snap Solver (`solveMagneticSnap`)**: Strict priority order:
    1. `CLOSE_LOOP` (snap back onto `activePoints.first()` when `activePoints.size >= 3` within `6.8 cm`)
    2. `VERTEX` (existing `SceneItem` anchor points within `5.5 cm`)
    3. `MIDPOINT` (existing segment midpoints within `3.5 cm`)
    4. `RIGHT_ANGLE` ($90^\circ \pm 5^\circ$ relative to previous active segment)
    5. `VERTICAL` / `HORIZONTAL` world-axis alignment (`3.5 cm` threshold).
- **`math/AutoDimensionSolver.kt`**:
  - **Zero-Tap 3D Solvers**:
    1. `fit3DObjectFromPointCluster`: 2D covariance PCA oriented bounding box (or cylinder when `circularityHint >= 0.62f`) + 92nd-percentile height from ARCore 16-bit depth clusters.
    2. `solveFrom2DBoxAndPlane`: Intersects 2D object bounding-box rays with vertical wall planes (`WALL_RECTANGLE`) or horizontal floor/table planes + `extrudeAlongVerticalAxis` (`BOX_3D` / `CYLINDER_3D`).
    3. `solveFromNonArCameraBox`: CameraX + IMU depression/elevation + angular HFOV/VFOV 3D solver for non-AR devices.
  - **`computeTelemetry(SceneItem)`**: Exact `P=` (sum of wireframe edges, e.g. $4(W+D+H)$ for boxes, $4\pi r$ for cylinders), `S=` (surface/planar area), `H=` (height), and `V=` (volume) matching AR Ruler 3D's stacked violet capsules.
  - **`AutoDetectionStabilizer`**: Exponential Moving Average ($\alpha = 0.30$) smoother + `steadyFrames` counter for hands-free `autoPinSteadyHold`.
- **`math/UtilityCalculators.kt` & `math/TrigCalculator.kt`**:
  - `ScreenRulerCalculator`: True display scale via `xdpi`/`ydpi` + user `screenDpiScaleFactor` calibrated against an ISO/IEC 7810 ID-1 card (`85.60 mm × 53.98 mm`).
  - `PhotoScaleCalculator`: Isotropic 2D metric coordinate conversion accounting for `imageAspectRatio = width / height` so horizontal and vertical distances on non-square photos never distort.
  - `TrigCalculator`: Non-AR depression/elevation trigonometry (`groundDistanceFromDepression`, `heightFromElevation`).
- **`format/ProUnitFormatter.kt`**:
  - Uses `BigDecimal` (`RoundingMode.HALF_UP`) to avoid IEEE-754 float-to-double rounding drift, reduced GCD imperial fractions, `tickSpacingForSegment`, and `summarizeItem(SceneItem, UserSettings)`.
- **`serialization/SceneJsonCodec.kt` & `export/DxfCadGenerator.kt`**:
  - Reflection-free `kotlinx.serialization.json.Json` (`classDiscriminator = "itemType"`) + `migrateLegacyV1Points`.
  - Pure-Kotlin AutoCAD R12/2000 ASCII `DXF` writer (`$INSUNITS = 6` meters; maps ARCore Y-up `(x, y, z)` to CAD Z-up `(X = x, Y = -z, Z = y)` across layers `WALLS`, `OPENINGS`, `SHAPES`, `VOLUMES`, `DIMENSIONS`, `ANNOTATIONS`) and `CSV` Bill-of-Quantities generator.

---

### 1.2 Data & DI Layer (`com.ruler.ar.data`, `com.ruler.ar.di`)
- **`local/RulerDatabase.kt` (Room Version 2)**:
  - Tables: `projects` (`ProjectEntity`) and `saved_scenes` (`SavedSceneEntity` with `FOREIGN KEY(projectId) REFERENCES projects(id) ON DELETE CASCADE` and index `index_saved_scenes_projectId`).
  - **`MIGRATION_1_2`**: Automatically creates `projects` and `saved_scenes`, seeds `"My Measurements"` (`default_project`), converts any existing v1 `measurement_sessions` rows into `"Legacy Measurements"` (`legacy_v1_project`), and drops `measurement_sessions`.
- **`preferences/UserPreferencesRepository.kt`**: Jetpack Preferences DataStore (`ruler_user_preferences`) storing `UserSettings` and `activeProjectId`.
- **`vision/ArObjectAutoScanner.kt`**:
  - Copies ARCore `acquireCameraImage()` / CameraX `ImageProxy` into a compact NV21 + 4× downsampled upright luma buffer in `< 1 ms` and closes the hardware `Image` immediately to avoid starving the 60 FPS camera buffer queue.
  - Stage 1: Bundled on-device ML Kit `ObjectDetector` (`STREAM_MODE`, multi-object + classification).
  - Stage 2: Pure-Kotlin 16-ray radial Sobel gradient contour segmenter (catches wall frames, windows, doors, crates, and rugs) + radial variance circularity estimator.
  - Stage 3: Fuses 2D target with ARCore 16-bit depth cloud (`acquireDepthImage16Bits`), ray-plane frustum projection, or bounded `Plane` extents, plus `extractAutoScannedWalls` & `buildAutoRoomPlanFromSession`.
- **`sensor/ImuLevelMonitor.kt`**: Rotation-vector IMU stream (`pitchDegrees`, `rollDegrees`, `cameraElevationDegrees`) with low-pass smoothing ($\alpha = 0.2$).
- **`export/ProExporter.kt`**: Writes `PDF` (multi-section blueprint + schedule + snapshot), `PNG`, `DXF`, `CSV`, and `JSON` to `filesDir/exports/` for `FileProvider` sharing.

---

### 1.3 UI & Widget Layer (`com.ruler.ar.ui`, `com.ruler.ar.widget`)
- **`ar/` (Multi-Measurement 3D AR Studio)**:
  - `ArStudioViewModel.kt`: Defaults to `ArTool.AUTO_OBJECT`, manages heterogeneous `List<SceneItem>`, live `liveAutoObject`, `autoScannedWalls`, Undo/Redo stacks, pin dragging, smooth freehand sampling, and the 2-phase `DraftPhase` state machine (`PLACING_BASE_POINTS` -> `EXTRUDING_HEIGHT`).
  - `ArScene3DRenderer.kt`: SceneView/Filament 3D scene graph (`CylinderNode` beams, `SphereNode` pins, live zero-tap 3D cuboid & **12-rib cylinder** wireframes, 3D door/window wall cutouts, and surface-tilted reticle assembly).
  - `ArOverlay2DRenderer.kt`: `WorldScreenProjector` (`4×4` `proj * view` clip-space guard `w > 0.05f`), **vibrant yellow (`#FFD600`) edge capsules**, **stacked violet (`#6366F1`) `P/S/H/V` + `🗑` capsules**, **blue (`#3B82F6`) auto-wall architectural grids**, `Mini3DRoomMaquette`, 4-arc broken white reticle + dotted surface matrix, 3D perspective-foreshortened ticks, `PrecisionCornerLoupe`, and HUD-free `CleanArSnapshotCapturer`.
  - `ArStudioScreen.kt`: Minimalist 3-button camera dock (`[Shutter Ring] [Yellow +/✓] [Tool Circle]`), **Generate Plan** pill in `ROOM_PLAN` mode, floating top-right action circles, and full-screen 3-column `VisualToolGridOverlay`.
- **`roomplan/RoomPlanDesignerScreen.kt`**: Dual-mode **2D CAD Blueprint** (pan/zoom, door swing arcs, window symbols) and **3D Isometric Orbit** (touch yaw/pitch turntable) + Door/Window wall cutout editor.
- **`tools/` (Unified 6-Tool Utility Suite)**:
  - `UtilityToolkitScreen.kt` + `ToolkitHubViewModel.kt` (defaults to `AUTO_CAMERA_OBJECT`)
  - `CameraAutoObjectScreen.kt` (Zero-tap CameraX `ImageAnalysis` + ML Kit + Sobel + IMU 3D object dimensioner)
  - `OnScreenRulerScreen.kt`, `PhotoRulerScreen.kt`, `BubbleProtractorTrigTools.kt`
- **`projects/` & `settings/`**: `ProjectsWorkspaceScreen.kt`, `ProjectsViewModel.kt`, `SettingsScreen.kt` (includes `autoPinSteadyHold` toggle).
- **`widget/RulerQuickToolsWidget.kt` & `MainActivity.kt`**:
  - Jetpack Glance Home Screen Widget + `res/xml/shortcuts.xml` static launcher shortcuts passing `WidgetLaunchTargets.EXTRA_KEY = "launch_target"` (`ar_tape` -> `AUTO_OBJECT`, `room_plan`, `screen_ruler`, `photo_ruler`, `bubble_level`) handled in `MainActivity.onCreate` and `onNewIntent` (`launchMode="singleTop"`).

---

## 2. 15-Tool AR State Machine Reference

| `ArTool` | Base / Live Phase | Extrusion Phase (`EXTRUDING_HEIGHT`) | Commit Output |
| :--- | :--- | :--- | :--- |
| `AUTO_OBJECT` | **Zero-tap live** 3D Box / 12-rib Cylinder / Wall Frame; Tap `+` (or steady-hold) | — | `BoxVolume` / `CylinderVolume` / `Rectangle` |
| `LINE` | Tap 1: start; Tap 2: end | — | `SceneItem.Line` |
| `POLYLINE` | Tap 1..N: vertices; Tap `✓` (`N ≥ 2`) | — | `SceneItem.Polyline` |
| `POLYLINE_SMOOTH` | Tap 1: start; glide phone (`≥ 4.5 cm` auto-step); Tap `✓` | — | `SceneItem.Polyline` |
| `RANGEFINDER` | Continuous camera-to-surface readout; Tap `+` | — | `SceneItem.RangefinderPin` |
| `HEIGHT` | Tap 1: base anchor | Tilt camera up/down; Tap `✓` | `SceneItem.Height` |
| `ANGLE` | Tap 1: arm A; Tap 2: vertex; Tap 3: arm B | — | `SceneItem.Angle` |
| `RECTANGLE` | Tap 1: C0; Tap 2: width edge C1; Tap 3: orthogonal depth | — | `SceneItem.Rectangle` |
| `CIRCLE` | Tap 1: center; Tap 2: radius edge | — | `SceneItem.Circle` |
| `POLYGON_AREA` | Tap 3..N: vertices; Tap `✓` or `CLOSE_LOOP` snap | — | `SceneItem.PolygonArea` |
| `POLY_SMOOTH` | Tap 1: start; glide phone around contour; Tap `✓` | — | `SceneItem.PolygonArea` |
| `BOX_VOLUME` | 3-tap orthogonal base rectangle | Tilt camera to extrude height; Tap `✓` | `SceneItem.BoxVolume` |
| `CYLINDER_VOLUME` | Tap 1: center; Tap 2: radius edge | Tilt camera to extrude height; Tap `✓` | `SceneItem.CylinderVolume` |
| `EXTRUDED_POLY_VOLUME` | Tap 3..N base vertices + `✓` / `CLOSE_LOOP` | Tilt camera to extrude height; Tap `✓` | `SceneItem.ExtrudedPolygonVolume` |
| `ROOM_PLAN` | **Auto-wall pan** + **Generate Plan** (or manual floor corners + `✓`) | Optional manual ceiling tilt + `✓` | `SceneItem.RoomPlan` |

---

## 3. Mandatory Invariants & Design Contracts

1. **ARCore Remains Strictly Optional:**
   - Never change `android:required="false"` on `android.hardware.camera.ar` or `android:value="optional"` on `com.google.ar.core` in `AndroidManifest.xml`.
   - When `ArCoreApk.getInstance().checkAvailability(context)` is unsupported, route automatically to `UtilityToolkitScreen(UtilityTool.AUTO_CAMERA_OBJECT)` so non-AR phones open directly into zero-tap object dimensioning with full access to all 6 utility tools.
2. **Signature Tape-Yellow & Violet-Summary Visual Hierarchy:**
   - Keep `RulerObsidian` (`#0B1120`), `RulerTapeYellow` (`#FFD600`) edge dimension capsules, `RulerSummaryViolet` (`#6366F1`) stacked `P/S/H/V` + `🗑` summary capsules, and `RulerWallScanBlue` (`#3B82F6`) wall scan grids, while honoring `UserSettings.beamColor`.
3. **Pixel-Exact Floating Badges & 3D World-Stepped Ticks:**
   - Always position 2D projected badges via `Modifier.offset { IntOffset(...) }` using measured `IntSize` (`onSizeChanged`), never `dp`-divided padding.
   - Always step ruler graduation ticks in 3D world space before projecting to 2D so perspective foreshortening remains physically accurate.
4. **Pure-Kotlin Domain Test Coverage:**
   - Every addition to `domain/math`, `domain/format`, `domain/serialization`, or `domain/export` MUST include JUnit4 tests under `app/src/test/java/com/ruler/ar/domain/`.
