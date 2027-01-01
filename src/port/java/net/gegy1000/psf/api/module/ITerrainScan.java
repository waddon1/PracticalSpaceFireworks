package net.gegy1000.psf.api.module;

import net.minecraft.world.level.material.MapColor;

import java.util.Collection;

/**
 * Read-only terrain survey exposed by an orbital terrain scanner.
 *
 * <p>Map lookups use coordinates relative to the survey origin. Convert
 * world block coordinates by subtracting the origin chunk coordinates
 * multiplied by 16.</p>
 */
public interface ITerrainScan {
    /** Returns the sampled map colour at scan-relative block coordinates, or null outside the survey. */
    MapColor getMapColor(int x, int y, int z);

    /** Returns the surveyed chunks positioned relative to the scan origin. */
    Collection<IScannedChunk> getChunks();

    /** Absolute world chunk X coordinate at the survey origin. */
    int getOriginChunkX();

    /** Absolute world chunk Z coordinate at the survey origin. */
    int getOriginChunkZ();

    int getMinHeight();

    int getMaxHeight();
}
