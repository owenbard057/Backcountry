# Backcountry Architecture

Backcountry starts as a thin Fabric 26.2 skeleton with a layered worldgen architecture. The current code intentionally defines contracts and data shapes before adding invasive terrain hooks.

## Planned Layers

1. Minecraft
2. Fabric API
3. Backcountry Core
4. Province Engine
5. Terrain Engine
6. Climate Engine
7. Hydrology Engine
8. Vegetation Engine
9. Feature Generation
10. Surface Decoration

## Current Skeleton

- `Backcountry` is the main Fabric entrypoint and owns the mod id/logger.
- `BackcountryCore` initializes the first internal systems and exposes the planned layer order.
- `ProvinceRegistry` currently registers one alpha province definition: Granite Highlands.
- Profile records under `terrain`, `climate`, `hydrology`, `vegetation`, `surface`, and `feature` describe future data-driven inputs.
- `data/backcountry/backcountry/provinces/granite_highlands.json` is a placeholder for the eventual province data pipeline.

## Development Principle

Add generation behavior through small systems that can be tested independently. Avoid wiring worldgen directly into random classes just to make a fast screenshot. The long-term win is a framework where new provinces extend data and profile definitions instead of forcing rewrites to the engine.