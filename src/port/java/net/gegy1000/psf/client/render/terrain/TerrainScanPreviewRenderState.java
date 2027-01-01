package net.gegy1000.psf.client.render.terrain;

import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Immutable render input for the rotating spacecraft terrain-map preview. */
public record TerrainScanPreviewRenderState(
        int x0, int y0, int x1, int y1, float scale,
        ScreenRectangle scissorArea, ScreenRectangle bounds,
        TerrainScanMeshBuilder.Mesh mesh, float rotationDegrees
) implements PictureInPictureRenderState {
    public static TerrainScanPreviewRenderState create(
            int x, int y, int width, int height,
            TerrainScanMeshBuilder.Mesh mesh, float rotationDegrees,
            ScreenRectangle scissorArea) {
        return new TerrainScanPreviewRenderState(
                x, y, x + width, y + height, 1.0F,
                scissorArea,
                PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissorArea),
                mesh, rotationDegrees
        );
    }
}
