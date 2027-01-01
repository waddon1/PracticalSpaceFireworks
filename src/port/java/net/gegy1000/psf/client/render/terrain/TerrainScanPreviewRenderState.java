package net.gegy1000.psf.client.render.terrain;

import net.gegy1000.psf.server.network.CraftPreviewPayload;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import java.util.List;

/** Immutable render input for the rotating spacecraft and terrain previews. */
public record TerrainScanPreviewRenderState(
        int x0, int y0, int x1, int y1, float scale,
        ScreenRectangle scissorArea, ScreenRectangle bounds,
        TerrainScanMeshBuilder.Mesh mesh, List<CraftPreviewPayload.Part> craftParts,
        boolean craftMode, float rotationDegrees
) implements PictureInPictureRenderState {
    public TerrainScanPreviewRenderState {
        craftParts = craftParts == null ? List.of() : List.copyOf(craftParts);
    }

    public static TerrainScanPreviewRenderState create(
            int x, int y, int width, int height,
            TerrainScanMeshBuilder.Mesh mesh, float rotationDegrees,
            ScreenRectangle scissorArea) {
        return new TerrainScanPreviewRenderState(
                x, y, x + width, y + height, 1.0F,
                scissorArea,
                PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissorArea),
                mesh, List.of(), false, rotationDegrees
        );
    }

    public static TerrainScanPreviewRenderState createCraft(
            int x, int y, int width, int height,
            List<CraftPreviewPayload.Part> parts, float rotationDegrees,
            ScreenRectangle scissorArea) {
        return new TerrainScanPreviewRenderState(
                x, y, x + width, y + height, 1.0F,
                scissorArea,
                PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissorArea),
                null, parts, true, rotationDegrees
        );
    }
}
