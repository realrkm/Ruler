<div align="center">

![Ruler AR v2.1 Hero Banner](docs/assets/hero-banner.svg)

# Ruler AR v2.1 — Zero-Tap 3D Object Dimensioning, Volume Extruder & CAD Room Planner

**A native Android 3D Augmented Reality, On-Device Computer Vision & precision utility measurement studio built in Kotlin 2.0, Jetpack Compose, ML Kit Object Detection, ARCore, SceneView (Filament), CameraX, Room v2, and Jetpack Glance — 100% unlocked, offline-first, and ad-free.**

</div>

---

## Table of Contents

1. [Overview & Zero-Tap Point-and-Measure](#1-overview--zero-tap-point-and-measure)
2. [Multi-Measurement 3D AR Studio (15 Tools)](#2-multi-measurement-3d-ar-studio-15-tools)
3. [3D Spatial Math, Extrusion & Calibration Engine](#3-3d-spatial-math-extrusion--calibration-engine)
4. [Room Floor Planner — Hands-Free Wall Scan, 2D CAD & 3D Isometric](#4-room-floor-planner--hands-free-wall-scan-2d-cad--3d-isometric)
5. [Unified 6-Tool Precision Utility Suite (All Devices + Non-AR Fallback)](#5-unified-6-tool-precision-utility-suite-all-devices--non-ar-fallback)
6. [Clean Architecture, State Machine & Database Schema](#6-clean-architecture-state-machine--database-schema)
7. [Pro Units, Projects Workspace & 5-Format CAD Exporters](#7-pro-units-projects-workspace--5-format-cad-exporters)
8. [Home Screen Glance Widget & App Icon Shortcuts](#8-home-screen-glance-widget--app-icon-shortcuts)
9. [Project Structure](#9-project-structure)
10. [Build, Test & ADB Deployment Runbook](#10-build-test--adb-deployment-runbook)

---

## 1. Overview & Zero-Tap Point-and-Measure

![Zero-Tap Automatic Object & Wall Dimensioning](docs/assets/zero-tap-auto-scan.svg)

**Ruler AR v2.1** (`com.ruler.ar`) opens directly into **Zero-Tap `Auto Object 3D` Mode** — simply point your phone camera at any physical object (a shipping box, chair, pedestal, cylindrical vase/planter, framed wall art, window, or door) and its **3D bounding wireframe, edge dimension capsules (`0.80m`), and stacked `P=` (Perimeter), `S=` (Surface Area), `H=` (Height), `V=` (Volume) telemetry pills** appear automatically **without clicking the screen**:

- **3-Tier Hybrid Zero-Tap Vision (`ArObjectAutoScanner` + `AutoDimensionSolver`):**
  1. **ML Kit On-Device Multi-Object Tracker + 16-Ray Radial Sobel Contour Segmenter:** Detects both everyday 3D objects and flat architectural boundaries (paintings, doors, windows, tabletops) in `< 1 ms` frame copies without starving ARCore's 60 FPS camera pipeline, while scoring radial symmetry to distinguish **12-rib 3D Cylinders** from **3D Cuboids** and **2D Wall Frames**.
  2. **ARCore 16-Bit Depth PCA OBB + Ray-Plane Frustum Solver:** Uses covariance Principal Component Analysis (PCA) on elevated 3D depth points when Depth API is available, seamlessly falling back to ray-plane base projection + `extrudeAlongVerticalAxis` height solving on standard ARCore phones, smoothed by an Exponential Moving Average (`AutoDetectionStabilizer`).
  3. **Non-AR CameraX + ML Kit + IMU Auto-Object Scanner (`CameraAutoObjectScreen`):** Even on Android phones **without ARCore**, pointing the camera at an object automatically computes live 3D `W × D × H` and `P / S / H / V` telemetry via `CameraX ImageAnalysis` + `ImuLevelMonitor` tilt geometry.
- **Hands-Free Smooth & Auto-Wall Modes:** Includes continuous **`Polyline Smooth`** and **`Poly Smooth`** freehand contour tracing plus **Hands-Free Auto-Wall Room Scanning** (blue architectural wall grid overlay + live 3D mini room maquette + 1-tap **"Generate Plan"**).
- **Multi-Object 3D Scene & CAD Exports:** Tap `+` (or enable **Auto-Pin on Steady Hold** in Settings) to lock multiple objects simultaneously in one 3D scene, capture **HUD-free AR photos**, and export to **AutoCAD `DXF`**, **`PDF` Blueprints**, **`PNG`**, **`CSV`**, and **`JSON`**.

---

## 2. Multi-Measurement 3D AR Studio (15 Tools)

| Category | Tool | Gesture Workflow | Computed Telemetry |
| :--- | :--- | :--- | :--- |
| **Auto AI (Default)** | **Auto Object 3D** | **Zero clicks:** simply point camera at any box, cylinder, or wall frame (tap `+` to pin) | Live edge capsules + stacked `P=`, `S=`, `H=`, `V=` |
| **Linear & Smooth** | **Line & Height** | Tap `+` at start, aim at end, tap `+` | 3D Euclidean length + physical ruler ticks |
| **Linear & Smooth** | **Polyline** | Tap `+` along multi-segment path, tap `✓` to finish | Per-segment lengths + cumulative path total |
| **Linear & Smooth** | **Polyline Smooth** | Tap `+` once, then glide phone continuously along curved path (`✓` to finish) | Smooth freehand curved length |
| **Linear & Smooth** | **Distance** | Live continuous camera-to-surface range; tap `+` to drop pin | Live distance from phone lens to 3D surface |
| **Linear & Smooth** | **Height** | Tap `+` on floor/base, tilt camera up to top, tap `+` | Gravity-aligned vertical height $\Delta y$ |
| **Linear & Smooth** | **Angle** | Tap `+` on first arm, corner vertex, then second arm | Interior angle ($0^\circ\text{–}180^\circ$) + 3D visual arc |
| **2D Shapes** | **Rectangle** | Tap corner 1, width corner 2, extend orthogonal depth, tap `+` | All 4 edge pills + `P=` Perimeter + `S=` Area |
| **2D Shapes** | **Circle** | Tap `+` at center, aim at outer edge, tap `+` | Radius pill + `P=` Circumference + `S=` Area |
| **2D Shapes** | **Poly** | Tap $3+$ perimeter vertices (`✓` or magnetic loop-close snap) | Edge pills + `P=` Perimeter + `S=` Area |
| **2D Shapes** | **Poly Smooth** | Tap `+` once, glide phone around irregular shape, tap `✓` to close | Smooth irregular planar `P=` & `S=` |
| **3D Volumes** | **Cube / Volume** | Place 3-tap $90^\circ$ base rectangle, tilt camera to extrude, tap `+` | Top & height edge pills + `P=`, `S=`, `H=`, `V=` |
| **3D Volumes** | **Cylinder** | Tap center & radius edge, tilt camera to extrude 12-rib cage, tap `+` | Radius pill + `P=`, `S=`, `H=`, `V=` |
| **3D Volumes** | **Volume Smooth** | Trace irregular base polygon (`✓`), tilt to extrude, tap `+` | `P=`, `S=`, `H=`, `V=` prism metrics |
| **Room Planner** | **Walls & Floor Plan** | **Zero-tap pan** across walls + tap **Generate Plan** (or tap `+` manually at corners) | Blue wall grid, 3D mini maquette, 2D/3D CAD Plan |

---

## 3. 3D Spatial Math, Extrusion & Calibration Engine

![3D Spatial Math & Extrusion Engine](docs/assets/spatial-extrusion-math.svg)

All spatial math lives in pure, framework-free Kotlin inside `com.ruler.ar.domain.math`:

1. **Camera-Ray Vertical Axis Extrusion (`SpatialGeometryEngine.extrudeAlongVerticalAxis`):**
   - Standard plane hit-testing fails when measuring the top of a box or person in the middle of a room because the ray shoots past the top edge and hits the far floor.
   - Once a base anchor $\mathbf{P}_{\text{base}}$ is placed, Ruler AR solves the closest point between the live camera center ray $\mathbf{R}(s) = \mathbf{C} + s\hat{\mathbf{v}}$ and the vertical gravity line $\mathbf{L}(t) = \mathbf{P}_{\text{base}} + t\hat{\mathbf{y}}$:
     $$t = \frac{(\hat{\mathbf{y}}\cdot\hat{\mathbf{v}})\,(\hat{\mathbf{v}}\cdot\mathbf{w}_0) - (\hat{\mathbf{y}}\cdot\mathbf{w}_0)}{1 - (\hat{\mathbf{y}}\cdot\hat{\mathbf{v}})^2}, \quad \mathbf{w}_0 = \mathbf{P}_{\text{base}} - \mathbf{C}$$
   - Rejects behind-camera intersections ($s \le 0.05\text{ m}$) so vertical height and 3D volume extrusions track smoothly in open space.

2. **3-Step Orthogonal $90^\circ$ Plane Projection (`buildOrthogonalRectangle`):**
   - Because ARCore world $X/Z$ axes align with device startup orientation rather than furniture edges, 2-point axis-aligned rectangles skew on rotated tables.
   - Ruler AR defines edge unit vector $\hat{\mathbf{u}} = \text{normalize}(\mathbf{C}_1 - \mathbf{C}_0)$ and projects candidate point $\mathbf{P}_{\text{raw}}$ onto the in-plane perpendicular $\hat{\mathbf{p}} = \text{normalize}(\hat{\mathbf{n}} \times \hat{\mathbf{u}})$, guaranteeing exact $90.0^\circ$ corners at any yaw or wall tilt.

3. **Surface-Normal Quaternion Reticle & Perspective-Stepped Tape Ticks:**
   - Computes unit quaternion $\mathbf{q} = \text{rot}(+\mathbf{Y} \to \hat{\mathbf{n}})$ (including ceiling $\hat{\mathbf{n}} = (0,-1,0)$ handling) so the 3D reticle lies flush against floors, walls, and ramps.
   - Steps tape graduation ticks in **true 3D world meters** ($\mathbf{P}_k = \mathbf{A} + \frac{d_k}{L}(\mathbf{B}-\mathbf{A})$) before projecting through `proj * view`, preserving authentic perspective foreshortening.

4. **Prioritized Magnetic Snap Solver (`solveMagneticSnap`):**
   - Evaluates snaps in strict priority order with tactile haptic confirmation:
     `CLOSE_LOOP` (`6.8 cm`) $\rightarrow$ `VERTEX` (`5.5 cm`) $\rightarrow$ `MIDPOINT` (`3.5 cm`) $\rightarrow$ `RIGHT_ANGLE` ($90^\circ \pm 5^\circ$) $\rightarrow$ `VERTICAL` / `HORIZONTAL` (`3.5 cm`).

5. **PCA Oriented 3D Bounding Box & Unified `P / S / H / V` Telemetry (`AutoDimensionSolver`):**
   - Fits rotated 3D cuboids to elevated depth clusters via 2D `(x, z)` covariance principal orientation $\theta = \frac{1}{2}\operatorname{atan2}(2\Sigma_{xz},\, \Sigma_{xx} - \Sigma_{zz})$ and 92nd-percentile elevation height, switching automatically to a **12-rib 3D Cylinder** when radial symmetry $\ge 0.62$.
   - Computes unified wireframe telemetry matching AR Ruler 3D: for a box $(W, D, H)$, total 12-edge perimeter $P = 4(W + D + H)$, 6-face surface area $S = 2(WD + WH + DH)$, height $H$, and volume $V = WDH$.

---

## 4. Room Floor Planner — Hands-Free Wall Scan, 2D CAD & 3D Isometric

![Room Floor Planner 2D Blueprint & 3D Isometric](docs/assets/room-planner-cad-iso.svg)

Selecting **Walls & Floor Plan** scans vertical wall planes automatically as you pan around a room (displaying a translucent blue architectural grid and live miniature 3D room maquette) and lets you tap **Generate Plan** (or place manual corners) to open the interactive **Room Plan Designer**:
- **2D CAD Blueprint Tab:** Pinch-to-zoom and pan architectural blueprint displaying wall numbers (`W1..Wn`), wall lengths, quarter-circle **Door swing arcs**, double-glazed **Window casing symbols**, and floor area/perimeter stamps.
- **3D Isometric Orbit Tab:** Drag horizontally/vertically to orbit a 3D shaded room model showing translucent walls, ceiling rim, and 3D cyan/amber door and window cutouts.
- **Doors, Windows & Net Paintable Wall Schedule:** Add doors or windows on any wall (`width`, `height`, `offset`, `sillHeight`) and adjust ceiling height in real time to calculate **Gross Wall Area**, **Opening Cutouts**, **Net Paintable Wall Area**, and **Room Volume**.

---

## 5. Unified 6-Tool Precision Utility Suite (All Devices + Non-AR Fallback)

![Unified 5-Tool Precision Utility Suite](docs/assets/utility-toolkit-suite.svg)

Accessible anytime from the AR Studio's **Visual Tool Grid** (and automatically selected on devices without ARCore):

0. **Auto Object Scan (`CameraAutoObjectScreen`):** Zero-tap CameraX + ML Kit + Sobel Contour + IMU Tilt 3D object dimensioner that wraps live 3D cuboids and 12-rib cylinders with yellow edge pills and stacked `P/S/H/V` badges on non-AR phones.
1. **On-Screen 2D Physical Ruler:** Uses hardware `xdpi`/`ydpi` scaled by an interactive **ISO/IEC 7810 ID-1 Credit-Card Calibrator (`85.60 mm`)**, featuring simultaneous `mm`/`cm` and `1/16"` edge graduations, **1D Dual Hairline Calipers**, and **2D XY Object Box** calipers.
2. **Photo Ruler (2D Reference Scale):** Snap a high-res photo via CameraX `ImageCapture` or import from the Android Photo Picker (`ExifInterface` auto-rotation), align the draggable **Amber Reference Bar** (`Credit Card`, `A4`, `US Letter`, `US Bill`, `Standard Door`, `1m Stick`, or `Custom`), and measure multiple Lines, Polylines, Angles, and Polygon Areas with isotropic aspect-ratio scaling.
3. **Spirit & Laser Level:** 2D circular bullseye table level, vertical plumb indicator, live **CameraX Laser Cross-Level** overlay, **Hold** lock, and **`0.0°` Tare** surface zeroing.
4. **Camera Protractor:** Touch-draggable dual-ray $0^\circ\text{–}180^\circ$ goniometer with complementary angle readout and live CameraX background toggle.
5. **IMU Trig Rangefinder:** Estimates floor distance ($d = h / \tan\theta_{\text{dep}}$) and vertical wall/object height ($H = h + d\tan\theta_{\text{elev}}$) using calibrated eye height and rotation-vector pitch/elevation sensors.

---

## 6. Clean Architecture, State Machine & Database Schema

### 6.1 System Architecture & Data Flow

```mermaid
flowchart TD
    Widgets["Glance Home Widget & App Icon Shortcuts"] --> Main["MainActivity (SingleTop Deep-Link Router)"]
    Main --> AR["AR Studio (15 3D Tools + Zero-Tap AI + Clean Snapshots)"]
    Main --> RoomUI["Room Plan Designer (2D CAD Blueprint & 3D Isometric Orbit)"]
    Main --> Tools["Unified 6-Tool Utility Suite (Auto Camera, 2D Ruler, Photo, Level, Protractor, Trig)"]
    Main --> ProjUI["Projects Workspace & Studio Settings"]

    AR --> ArVM["ArStudioViewModel"]
    Tools --> ToolVM["ToolkitHubViewModel"]
    ProjUI --> ProjVM["ProjectsViewModel & SettingsViewModel"]

    ArVM --> Vision["ArObjectAutoScanner (ML Kit + 16-Ray Sobel + Depth/Plane Fusion)"]
    ToolVM --> Vision
    Vision --> AutoMath["AutoDimensionSolver (PCA OBB, Ray-Plane, EMA Stabilizer)"]
    ArVM --> Engine["SpatialGeometryEngine (Ray Extrusion, 90 deg Projection, Snapping)"]
    ToolVM --> Calib["ScreenRulerCalculator, PhotoScaleCalculator & TrigCalculator"]
    ArVM --> UnitFmt["ProUnitFormatter (BigDecimal Units, Fractions, 3D Ticks)"]
    ToolVM --> UnitFmt
    ProjVM --> UnitFmt

    ArVM --> Repos["ProjectRepository & UserPreferencesRepository"]
    ToolVM --> Repos
    ProjVM --> Repos
    ProjVM --> Export["ProExporter & DxfCadGenerator (PDF, PNG, DXF, CSV, JSON)"]

    Repos --> RoomV2["Room DB v2 (projects + saved_scenes + MIGRATION_1_2)"]
    Repos --> DS["Preferences DataStore (Units, Beam Colors, Auto-Pin, DPI)"]
```

### 6.2 Zero-Tap & Two-Phase AR Drafting State Machine

```mermaid
stateDiagram-v2
    [*] --> ZeroTapAutoScan: Launch App (Default AUTO_OBJECT)

    ZeroTapAutoScan --> ZeroTapAutoScan: Point at Object (Live 3D Box / Cylinder + P/S/H/V)
    ZeroTapAutoScan --> ZeroTapAutoScan: Tap + or Steady-Hold Auto-Pin (Commits SceneItem)
    ZeroTapAutoScan --> IdleScene: Select Manual / Smooth / Room Tool

    IdleScene --> PlacingBase: Tap + on 3D Surface
    PlacingBase --> PlacingBase: Tap + (or Glide Phone in Smooth Modes)
    PlacingBase --> IdleScene: Auto-Commit 2D Item (Line / Angle / Rect / Circle / Poly)

    PlacingBase --> ExtrudingHeight: Base Complete (Height / Cube / Cylinder / Poly 3D / Room)
    ExtrudingHeight --> ExtrudingHeight: Live Camera-Ray Vertical Axis Intersection
    ExtrudingHeight --> IdleScene: Tap ✓ to Lock Height & Commit 3D Item

    IdleScene --> PinDragging: Drag Existing Vertex Pin
    PinDragging --> IdleScene: Release Finger (Updates SceneItem in-place)
```

### 6.3 Room v2 Persistence & Seamless v1 Migration (`MIGRATION_1_2`)

```mermaid
erDiagram
    PROJECTS ||--o{ SAVED_SCENES : "CASCADE DELETE"
    PROJECTS {
        string id PK
        string name
        string notes
        long accentColorHex
        long createdAtMillis
        long updatedAtMillis
    }
    SAVED_SCENES {
        string id PK
        string projectId FK
        string title
        string sourceTypeName
        string itemsJson "Polymorphic List<SceneItem>"
        string notes
        string snapshotPath
        string sourcePhotoPath
        float referenceMetersPerNormUnit
        long createdAtMillis
    }
```

> **Automatic v1 Upgrade:** On upgrade from Ruler AR v1 (`version 1` $\rightarrow$ `version 2`), `RulerDatabase.MIGRATION_1_2` automatically seeds `"My Measurements"` and converts any existing `measurement_sessions` rows into a `"Legacy Measurements"` project folder with zero data loss.

---

## 7. Pro Units, Projects Workspace & 5-Format CAD Exporters

- **Granular Units & Precision (`ProUnitFormatter`):**
  - **Linear:** `mm`, `cm`, `m`, `Auto Metric`, `in`, `ft' in"`, `decimal ft`, `yd`
  - **Imperial Precision:** `1/8"`, `1/16"`, `1/32"`, or `Decimal (0.01")`
  - **3D Volumes:** `m³` (with automatic `cm³` for small volumes), `Liters (L)`, `ft³`, `yd³`
  - **Custom 3D Beam Swatches:** Vivid Orange (`#FF6D00`), Tape Yellow (`#FACC15`), Laser Cyan (`#38BDF8`), Precision Green (`#10B981`), Crisp White (`#F8FAFC`).
- **5 Professional Export Formats (`ProExporter` & `DxfCadGenerator`):**
  1. **`DXF` (AutoCAD R12/2000 ASCII):** Exports `LINE`, `CIRCLE`, and `TEXT` entities across `WALLS`, `OPENINGS`, `SHAPES`, `VOLUMES`, `DIMENSIONS`, and `ANNOTATIONS` layers (`$INSUNITS = 6` meters, mapping ARCore $(x, y, z)$ to CAD Z-up $(X = x, Y = -z, Z = y)$ for direct import into AutoCAD, SketchUp, FreeCAD, and Blender).
  2. **`PDF` Blueprint Report:** Vector CAD projection, embedded AR snapshot, project notes, and itemized measurement schedule.
  3. **`PNG` Technical Sheet & Clean AR Photo:** High-resolution `1400×1600` blueprint sheet + HUD-free composited AR camera snapshots.
  4. **`CSV` Bill of Quantities:** Spreadsheet-ready rows with metric lengths, areas, heights, volumes, and formatted strings.
  5. **`JSON` Lossless Archive:** Pretty-printed `kotlinx.serialization` polymorphic `SceneItem` graph.

---

## 8. Home Screen Glance Widget & App Icon Shortcuts

Ruler AR v2.1 ships with both a **Resizable Jetpack Glance Home Screen Widget** (`RulerQuickToolsWidget`) and **Static App Icon Long-Press Shortcuts** (`res/xml/shortcuts.xml`) providing 1-tap deep-link entry into:
- **AR Tape / Auto Object 3D** (`launch_target = ar_tape`)
- **Room Plan 3D** (`launch_target = room_plan`)
- **On-Screen 2D Ruler** (`launch_target = screen_ruler`)
- **Photo Ruler** (`launch_target = photo_ruler`)
- **Spirit & Laser Level** (`launch_target = bubble_level`)

---

## 9. Project Structure

```text
d:\Projects\Ruler
├── .agents/skills/
│   ├── ruler-ar-architecture/SKILL.md       # Clean Architecture, Zero-Tap vision & 15-tool state machines
│   └── ruler-ar-build-and-deploy/SKILL.md   # JDK 17 build, ML Kit/Glance R8 checklist & ADB verification
├── docs/assets/
│   ├── hero-banner.svg                      # v2.1 Studio hero banner illustration
│   ├── zero-tap-auto-scan.svg               # Zero-tap 3D cuboid, 12-rib cylinder & auto-wall schematic
│   ├── spatial-extrusion-math.svg           # Camera-ray extrusion, 90° projection & 3D ticks schematic
│   ├── room-planner-cad-iso.svg             # 2D CAD blueprint & 3D isometric room cutout schematic
│   └── utility-toolkit-suite.svg            # Non-AR precision utility suite overview
└── app/src/
    ├── main/java/com/ruler/ar/
    │   ├── domain/                          # Pure Kotlin (zero Android dependencies)
    │   │   ├── model/SceneModels.kt         # Polymorphic @Serializable SceneItem & Auto-Scan models
    │   │   ├── math/SpatialGeometryEngine.kt# 3D geometry, ray extrusion, quaternions & magnetic snap
    │   │   ├── math/AutoDimensionSolver.kt  # PCA 3D OBB, ray-plane solver, P/S/H/V telemetry & EMA
    │   │   ├── math/UtilityCalculators.kt   # Screen DPI card calibration & isotropic Photo Ruler scale
    │   │   ├── math/TrigCalculator.kt       # Non-AR IMU tilt rangefinder math
    │   │   ├── format/ProUnitFormatter.kt   # BigDecimal unit/fraction formatter & tick spacing engine
    │   │   ├── serialization/SceneJsonCodec.kt
    │   │   ├── export/DxfCadGenerator.kt    # Pure-Kotlin AutoCAD DXF & CSV schedule generator
    │   │   └── repository/ProjectRepository.kt
    │   ├── data/
    │   │   ├── local/                       # Room v2 (ProjectEntity, SavedSceneEntity, MIGRATION_1_2)
    │   │   ├── preferences/                 # Jetpack DataStore (UserPreferencesRepository)
    │   │   ├── repository/ProjectRepositoryImpl.kt
    │   │   ├── vision/ArObjectAutoScanner.kt# ML Kit + 16-ray Sobel + ARCore Depth/Plane auto-scanner
    │   │   ├── sensor/ImuLevelMonitor.kt    # Smoothed rotation-vector IMU stream
    │   │   └── export/ProExporter.kt        # PDF, PNG, DXF, CSV, JSON exporter
    │   ├── di/AppModule.kt                  # Hilt Singleton bindings
    │   ├── ui/
    │   │   ├── ar/                          # ArStudioScreen (3-col grid), ViewModel, 3D & 2D HUD renderers
    │   │   ├── roomplan/                    # RoomPlanDesignerScreen (2D Blueprint + 3D Isometric Orbit)
    │   │   ├── tools/                       # Auto Camera Object, 2D Ruler, Photo Ruler, Level, Protractor, Trig
    │   │   ├── projects/                    # ProjectsWorkspaceScreen & ProjectsViewModel
    │   │   ├── settings/                    # SettingsScreen & SettingsViewModel
    │   │   └── theme/Theme.kt               # Dark Glassmorphic + Tape Yellow (#FFD600) & Violet (#6366F1)
    │   ├── widget/RulerQuickToolsWidget.kt  # Jetpack Glance Home Screen Quick-Tools Widget
    │   └── MainActivity.kt                  # SingleTop NavHost & widget/shortcut deep-link router
    └── test/java/com/ruler/ar/domain/       # JUnit4 unit tests (AutoDimension, Spatial, Units, Codec, DXF, Trig)
```

---

## 10. Build, Test & ADB Deployment Runbook

### Prerequisites
- **JDK 17** (`C:\Program Files\Java\jdk-17`)
- **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`)

### Run JUnit4 Domain Test Suite & Build Signed Release APK
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"

# 1. Execute pure-Kotlin domain unit tests (3D math, extrusion, units, JSON codec, DXF CAD)
.\gradlew.bat testDebugUnitTest --no-daemon

# 2. Build R8-minified, resource-shrunk, signed production APK
.\gradlew.bat assembleRelease --no-daemon
# Output: app\build\outputs\apk\release\app-release.apk
```

### Install & Smoke-Test on Connected Android Device via ADB
```powershell
$env:PATH += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
adb devices -l

# Install over any existing v1/v2 build (verifies Room MIGRATION_1_2) and launch AR Studio
adb -s <SERIAL> install -r "d:\Projects\Ruler\app\build\outputs\apk\release\app-release.apk"
adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity

# Test Quick-Launch Deep Links (Room Plan / 2D Ruler / Photo Ruler / Level)
adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target room_plan
adb -s <SERIAL> shell am start -n com.ruler.ar/.MainActivity --es launch_target screen_ruler
```
