<div align="center">

![Ruler AR v2.0 Hero Banner](docs/assets/hero-banner.svg)

# Ruler AR v2.0 — 3D Spatial Tape Measure, Volume Extruder & CAD Room Planner

**A native Android 3D Augmented Reality & precision utility measurement studio built from the ground up in Kotlin 2.0, Jetpack Compose, ARCore, SceneView (Filament), CameraX, Room v2, and Jetpack Glance — 100% unlocked, offline-first, and ad-free.**

</div>

---

## Table of Contents

1. [Overview & Core Highlights](#1-overview--core-highlights)
2. [Multi-Measurement 3D AR Studio (12 Tools)](#2-multi-measurement-3d-ar-studio-12-tools)
3. [3D Spatial Math, Extrusion & Calibration Engine](#3-3d-spatial-math-extrusion--calibration-engine)
4. [Room Floor Planner — 2D CAD Blueprint & 3D Isometric Orbit](#4-room-floor-planner--2d-cad-blueprint--3d-isometric-orbit)
5. [Unified 5-Tool Precision Utility Suite (All Devices + Non-AR Fallback)](#5-unified-5-tool-precision-utility-suite-all-devices--non-ar-fallback)
6. [Clean Architecture, State Machine & Database Schema](#6-clean-architecture-state-machine--database-schema)
7. [Pro Units, Projects Workspace & 5-Format CAD Exporters](#7-pro-units-projects-workspace--5-format-cad-exporters)
8. [Home Screen Glance Widget & App Icon Shortcuts](#8-home-screen-glance-widget--app-icon-shortcuts)
9. [Project Structure](#9-project-structure)
10. [Build, Test & ADB Deployment Runbook](#10-build-test--adb-deployment-runbook)

---

## 1. Overview & Core Highlights

**Ruler AR v2.0** (`com.ruler.ar`) turns any Android phone (`minSdk 26` / Android 8.0+) into a contractor-grade virtual tape measure, 3D volume scanner, architectural floor-plan designer, and physical 2D caliper toolkit:

- **Multi-Object 3D AR Canvas:** Unlike single-line AR rulers that erase your previous measurement when you switch modes, Ruler AR v2.0 anchors **heterogeneous 3D items** (lines, polylines, angles, circles, rectangles, 3D boxes, cylinders, extruded polygons, and full room plans) simultaneously in one live AR scene. Tap any badge or chip to inspect, rename (e.g., `"Kitchen Island"`), drag vertices, or delete individual items, backed by full **Undo / Redo** stacks.
- **Open-Air 3D Height & Volume Extrusion:** Extrudes vertical heights, 3D boxes, cylinders, polygons, and room ceilings using **Camera-Ray Vertical Axis Intersection** — no rear wall plane is required behind freestanding furniture or boxes.
- **Zero Dead-Ends on Non-AR Phones:** `com.google.ar.core` is configured as `optional`. Phones with ARCore launch into the 3D AR Studio with instant drawer access to the 5-tool Utility Suite; phones without ARCore automatically launch directly into the Unified Utility & IMU-Trig Toolkit.
- **CAD-Ready Deliverables:** Captures clean **HUD-free AR measurement photos** (`PixelCopy` + vector badge compositing) and exports scenes to **AutoCAD `DXF`**, **Technical `PDF` Blueprints**, **Annotated `PNG`**, **`CSV` Schedules**, and **`JSON` Archives**.

---

## 2. Multi-Measurement 3D AR Studio (12 Tools)

| Category | Tool | Gesture Workflow (`+` Shutter & `✓` Finish) | Computed Telemetry |
| :--- | :--- | :--- | :--- |
| **Linear & Point** | **Line** | Tap `+` at start, aim at end, tap `+` | 3D Euclidean length + physical ruler ticks |
| **Linear & Point** | **Polyline** | Tap `+` along multi-segment path, tap `✓` to finish | Per-segment lengths + cumulative path total |
| **Linear & Point** | **Distance Meter** | Live continuous camera-to-surface range; tap `+` to drop pin | Live distance from phone lens to 3D surface |
| **Linear & Point** | **Height** | Tap `+` on floor/base, tilt camera up to top, tap `+` | Gravity-aligned vertical height $\Delta y$ |
| **Linear & Point** | **Angle** | Tap `+` on first arm, corner vertex, then second arm | Interior angle ($0^\circ\text{–}180^\circ$) + 3D visual arc |
| **2D Shapes** | **Rectangle** | Tap corner 1, width corner 2, extend orthogonal depth, tap `+` | True $90^\circ$ Width $\times$ Depth, Perimeter, Area |
| **2D Shapes** | **Circle** | Tap `+` at center, aim at outer edge, tap `+` | Radius, Diameter ($\varnothing$), Circumference, Area |
| **2D Shapes** | **Polygon Area** | Tap $3+$ perimeter vertices (`✓` or magnetic loop-close snap) | Newell's 3D planar Area + closed Perimeter |
| **3D Volumes** | **Box / Cube** | Place 3-tap $90^\circ$ base rectangle, tilt camera to extrude, tap `+` | $L \times W \times H$, Surface Area, Volume |
| **3D Volumes** | **Cylinder** | Tap center & radius edge, tilt camera to extrude height, tap `+` | $\varnothing \times H$, Surface Area, Volume |
| **3D Volumes** | **3D Poly Volume** | Trace irregular base polygon (`✓`), tilt to extrude, tap `+` | Base Area, Extruded Height, Prism Volume |
| **Room Planner** | **Room Floor Plan** | Trace floor-to-wall corners (`✓`), tilt to ceiling, tap `+` | Floor Area, Perimeter, Gross/Net Wall Area, Doors/Windows, Volume |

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

---

## 4. Room Floor Planner — 2D CAD Blueprint & 3D Isometric Orbit

![Room Floor Planner 2D Blueprint & 3D Isometric](docs/assets/room-planner-cad-iso.svg)

Completing a **Room Floor Plan** in AR opens the interactive **Room Plan Designer**:
- **2D CAD Blueprint Tab:** Pinch-to-zoom and pan architectural blueprint displaying wall numbers (`W1..Wn`), wall lengths, quarter-circle **Door swing arcs**, double-glazed **Window casing symbols**, and floor area/perimeter stamps.
- **3D Isometric Orbit Tab:** Drag horizontally/vertically to orbit a 3D shaded room model showing translucent walls, ceiling rim, and 3D cyan/amber door and window cutouts.
- **Doors, Windows & Net Paintable Wall Schedule:** Add doors or windows on any wall (`width`, `height`, `offset`, `sillHeight`) and adjust ceiling height in real time to calculate **Gross Wall Area**, **Opening Cutouts**, **Net Paintable Wall Area**, and **Room Volume**.

---

## 5. Unified 5-Tool Precision Utility Suite (All Devices + Non-AR Fallback)

![Unified 5-Tool Precision Utility Suite](docs/assets/utility-toolkit-suite.svg)

Accessible anytime from the AR Studio's **All-Tools Drawer** (and automatically selected on devices without ARCore):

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
    Main --> AR["AR Studio (12 3D Tools + Corner Loupe + Clean Snapshots)"]
    Main --> RoomUI["Room Plan Designer (2D CAD Blueprint & 3D Isometric Orbit)"]
    Main --> Tools["Unified Utility Suite (2D Ruler, Photo, Level, Protractor, Trig)"]
    Main --> ProjUI["Projects Workspace & Studio Settings"]

    AR --> ArVM["ArStudioViewModel"]
    Tools --> ToolVM["ToolkitHubViewModel"]
    ProjUI --> ProjVM["ProjectsViewModel & SettingsViewModel"]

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
    Repos --> DS["Preferences DataStore (Units, Beam Colors, DPI Calibration)"]
```

### 6.2 Two-Phase AR Drafting State Machine

```mermaid
stateDiagram-v2
    [*] --> IdleScene: Select ArTool

    IdleScene --> PlacingBase: Tap + on 3D Surface
    PlacingBase --> PlacingBase: Additional Base Vertices (+)
    PlacingBase --> IdleScene: Auto-Commit 2D Item (Line / Angle / Rect / Circle / Polygon)

    PlacingBase --> ExtrudingHeight: Base Complete (Height / Box / Cylinder / 3D Poly / Room Plan)
    ExtrudingHeight --> ExtrudingHeight: Live Camera-Ray Vertical Axis Intersection
    ExtrudingHeight --> IdleScene: Tap + to Lock Height & Commit 3D Item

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

Ruler AR v2.0 ships with both a **Resizable Jetpack Glance Home Screen Widget** (`RulerQuickToolsWidget`) and **Static App Icon Long-Press Shortcuts** (`res/xml/shortcuts.xml`) providing 1-tap deep-link entry into:
- **AR Tape** (`launch_target = ar_tape`)
- **Room Plan 3D** (`launch_target = room_plan`)
- **On-Screen 2D Ruler** (`launch_target = screen_ruler`)
- **Photo Ruler** (`launch_target = photo_ruler`)
- **Spirit & Laser Level** (`launch_target = bubble_level`)

---

## 9. Project Structure

```text
d:\Projects\Ruler
├── .agents/skills/
│   ├── ruler-ar-architecture/SKILL.md       # Clean Architecture, 12-tool state machines & math contracts
│   └── ruler-ar-build-and-deploy/SKILL.md   # JDK 17 build, R8 checklist & ADB deep-link verification
├── docs/assets/
│   ├── hero-banner.svg                      # v2.0 Studio hero banner illustration
│   ├── spatial-extrusion-math.svg           # Camera-ray extrusion, 90° projection & 3D ticks schematic
│   ├── room-planner-cad-iso.svg             # 2D CAD blueprint & 3D isometric room cutout schematic
│   └── utility-toolkit-suite.svg            # 5-tool non-AR precision utility overview
└── app/src/
    ├── main/java/com/ruler/ar/
    │   ├── domain/                          # Pure Kotlin (zero Android dependencies)
    │   │   ├── model/SceneModels.kt         # Polymorphic @Serializable SceneItem & tool/unit models
    │   │   ├── math/SpatialGeometryEngine.kt# 3D geometry, ray extrusion, quaternions & magnetic snap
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
    │   │   ├── sensor/ImuLevelMonitor.kt    # Smoothed rotation-vector IMU stream
    │   │   └── export/ProExporter.kt        # PDF, PNG, DXF, CSV, JSON exporter
    │   ├── di/AppModule.kt                  # Hilt Singleton bindings
    │   ├── ui/
    │   │   ├── ar/                          # ArStudioScreen, ViewModel, 3D Filament & 2D Canvas renderers
    │   │   ├── roomplan/                    # RoomPlanDesignerScreen (2D Blueprint + 3D Isometric Orbit)
    │   │   ├── tools/                       # On-Screen Ruler, Photo Ruler, Level, Protractor, IMU Trig
    │   │   ├── projects/                    # ProjectsWorkspaceScreen & ProjectsViewModel
    │   │   ├── settings/                    # SettingsScreen & SettingsViewModel
    │   │   └── theme/Theme.kt               # Dark Glassmorphic + Vivid Orange (#FF6D00) palette
    │   ├── widget/RulerQuickToolsWidget.kt  # Jetpack Glance Home Screen Quick-Tools Widget
    │   └── MainActivity.kt                  # SingleTop NavHost & widget/shortcut deep-link router
    └── test/java/com/ruler/ar/domain/       # JUnit4 unit test suite (math, units, codec, DXF, trig)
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
