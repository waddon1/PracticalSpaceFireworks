# Practical Space Fireworks — 26.4.1 port status

The 26.4.1 port is an incremental reimplementation. The development build now targets NeoForge 26.4.1.7-beta, and the mod metadata declares 26.4.1.7-beta as its minimum NeoForge version. The original 1.12-era sources remain in `src/main/java` as migration reference material and are not compiled. Migrated 26.4.1 code is compiled from `src/port/java`.

## Migrated so far

- NeoForge mod entry point using the current `IEventBus` / `ModContainer` constructor.
- Deferred block and item registries.
- Initial `strut_cube` block and its placeable block item.
- `controller_simple` block and placeable item.
- A bounded, server-only connected-component scanner for spacecraft structures (32-block traversal range, 4,096-block cap, PSF-owned blocks only, deterministic position ordering, and incomplete results when adjacent chunks are unloaded or the structure exceeds either limit).
- Initial assembly validation requiring the selected controller to be in the scan, exactly one controller in the structure, and all scanned chunks to remain loaded.
- Controller-aware snapshot capture that refuses to proceed unless the assembly validator passes.
- An immutable in-memory spacecraft snapshot that captures relative block positions, block states, and full block-entity NBT using the world's registry access. Snapshot capture refuses client-side, empty, truncated, unloaded, or changed structures. Snapshots can also be checked against live block states and block-entity data before a future launch transaction.

## Not yet ported

This is not a playable or feature-complete release. Structure scanning, basic controller validation and snapshot capture are foundations only; they do not yet validate directional module connectivity, perform a transactional block removal, spawn a spacecraft entity or launch a craft. Spacecraft assembly, launch control, fuel systems, propulsion, satellites/orbits, module networks, scanners, remote control, payload separation, and the orbital laser still require migration and in-game validation. Legacy classes are not being represented as working 26.4.1 code.

The initial build failure exposed the old 1.12 API surface and the incomplete earlier 1.21.1 attempt. Migration is proceeding subsystem by subsystem rather than retaining incompatible classes in the active compilation set or replacing gameplay with empty stubs.

Original project authorship and Apache-2.0 licensing are retained; see [LICENSE](LICENSE).