package net.gegy1000.psf.api.module;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.MapColor;

/** Read-only colour samples for one chunk in a terrain survey. */
public interface IScannedChunk {
    /** Chunk coordinates relative to the survey origin. */
    ChunkPos getChunkPos();

    /** Returns the sampled map colour at local chunk coordinates, or null if empty/out of range. */
    MapColor getMapColor(int x, int y, int z);
}
