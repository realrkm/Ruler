# Ruler — AR Level & Tape Measure

Native Android application for measuring room dimensions, objects, and surface tilt in real time using **ARCore**, **Depth API**, **SceneView**, and **Jetpack Compose**.

## Planned Features
- **Tape Measure:** Multi-segment point-to-point distance
- **Area & Room Perimeter:** Closed polygon floor/wall area calculation
- **Height & Vertical:** Floor-to-ceiling and object height measurement
- **Rectangle / Object Auto-Snap:** Picture frames and furniture bounding boxes
- **Dual AR Level:** IMU horizon/picture-frame alignment + AR plane slope/plumb checker
- **Units:** Live-switchable Metric (`mm`/`cm`/`m`/`m²`) and Imperial (`ft` + fractional `in`/`ft²`)
- **History & Export:** Room DB persistence, annotated photo snapshots, and 2D floorplan/summary export (`PNG`/`PDF`/`JSON`)
