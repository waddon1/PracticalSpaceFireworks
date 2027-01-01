package net.gegy1000.psf.client.render.terrain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;

/** Renders the original-style rotating 3D survey inside a GUI picture. */
public final class TerrainScanPreviewRenderer
        extends PictureInPictureRenderer<TerrainScanPreviewRenderState> {
    private static final float MODEL_SCALE = 0.82F;

    @Override
    public Class<TerrainScanPreviewRenderState> getRenderStateClass() {
        return TerrainScanPreviewRenderState.class;
    }

    @Override
    protected String getTextureLabel() {
        return "practicalspacefireworks:terrain_scan_preview";
    }

    @Override
    protected void renderToTexture(TerrainScanPreviewRenderState state,
                                   PoseStack poseStack,
                                   SubmitNodeCollector collector) {
        TerrainScanMeshBuilder.Mesh mesh = state.mesh();
        if (mesh == null || mesh.vertexCount() == 0) {
            return;
        }

        poseStack.pushPose();
        try {
            poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(-45.0F)));
            poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(state.rotationDegrees())));
            poseStack.scale(-MODEL_SCALE, -MODEL_SCALE, -MODEL_SCALE);
            poseStack.translate(0.0D, -mesh.maxHeight(), 0.0D);

            float[] vertices = mesh.rawPositionsAndNormals();
            int[] colors = mesh.rawColors();
            collector.submitCustomGeometry(poseStack, RenderTypes.lightning(),
                    (pose, buffer) -> emitMesh(vertices, colors, pose, buffer));
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitMesh(float[] vertices, int[] colors,
                                 PoseStack.Pose pose, VertexConsumer buffer) {
        int vertexCount = colors.length;
        for (int i = 0; i < vertexCount; i++) {
            int offset = i * 6;
            int rgb = colors[i] & 0x00FFFFFF;
            buffer.addVertex(pose, vertices[offset], vertices[offset + 1], vertices[offset + 2])
                    .setColor(0xFF000000 | rgb)
                    .setNormal(pose, vertices[offset + 3], vertices[offset + 4], vertices[offset + 5]);
        }
    }
}
