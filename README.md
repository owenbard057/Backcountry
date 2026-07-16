# Backcountry

Backcountry is a Fabric world generation mod for Minecraft 26.2. Its goal is believable, large-scale wilderness: provinces with identity, gradual transitions, prominent terrain, survival-friendly exploration, and landscapes that feel worth crossing on foot.

## Current State

This is the initial mod skeleton. It sets up:

- Fabric Loom project structure for Minecraft 26.2
- Fabric Loader 0.19.3 and Fabric API 0.154.0+26.2
- Java 25 source/target compatibility
- Main and client Fabric entrypoints
- A Backcountry package layout for core, province, terrain, climate, hydrology, vegetation, features, and surface palettes
- One alpha province definition scaffold: Granite Highlands
- A first Province Engine: deterministic province placement and smooth multi-neighbor blending across a configurable grid (see `docs/ARCHITECTURE.md`).
- A first Terrain Engine: elevation, mountain ranges, valley/basic-river corridors, and fine roughness, composed from independent noise layers per province and blended smoothly across province boundaries (see `docs/ARCHITECTURE.md`).
- A first Climate Engine: per-position temperature and moisture derived from each province's baseline climate plus the actual generated terrain (elevation, mountain exposure, valley shelter), with an elevation-driven foothill-to-alpine zonation (see `docs/ARCHITECTURE.md`). None of these three engines are wired into real world generation yet.
- Vision and architecture notes in `docs/`

## Requirements

Install a Java 25 JDK before building or running the mod locally. Git is useful but not required for the skeleton itself.

## Build

From this folder:

```powershell
.\gradlew.bat build
```

The playable mod jar will be in `build/libs/`. Use the shorter jar name, not the `-sources` jar.

## Notes

Fabric recommends keeping active Gradle projects outside cloud-sync folders and paths with spaces. This skeleton lives in your Backcountry folder because that is where the mod files are organized, but moving it later to something like `C:\Projects\backcountry` may prevent OneDrive or path issues during heavier development.