package net.gegy1000.psf.api.module;

import net.minecraft.world.level.material.MapColor;

import java.util.Collection;

/** Read-only terrain survey exposed by an orbital terrain scanner. */
public interface ITerrainScan {
    /** Returns the sampled map colour at world coordinates, or null outside the survey. */
    MapColor getMapColor(int x, int y, int z);

    /** Returns the 25 surveyed chunks, positioned relative to the scan origin. */
    Collection<IScannedChunk> getChunks();

    int getMinHeight();

    int getMaxHeight();
}
