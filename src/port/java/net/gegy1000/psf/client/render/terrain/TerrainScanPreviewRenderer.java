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
        poseStack.pushPose();
        try {
            poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(-45.0F)));
            poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(state.rotationDegrees())));
            poseStack.scale(-MODEL_SCALE, -MODEL_SCALE, -MODEL_SCALE);
            poseStack.translate(0.0D, mesh == null ? 0.0D : -mesh.maxHeight(), 0.0D);

            if (mesh == null || mesh.vertexCount() == 0) {
                collector.submitCustomGeometry(poseStack, RenderTypes.lightning(),
                        (pose, buffer) -> emitGrid(pose, buffer));
            } else {
                float[] vertices = mesh.rawPositionsAndNormals();
                int[] colors = mesh.rawColors();
                collector.submitCustomGeometry(poseStack, RenderTypes.lightning(),
                        (pose, buffer) -> emitMesh(vertices, colors, pose, buffer));
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitGrid(PoseStack.Pose pose, VertexConsumer buffer) {
        for (int i = -2; i <= 2; i++) {
            float coordinate = i * 16.0F;
            gridLine(pose, buffer, -40.0F, coordinate, 40.0F, coordinate);
            gridLine(pose, buffer, coordinate, -40.0F, coordinate, 40.0F);
        }
    }

    private static void gridLine(PoseStack.Pose pose, VertexConsumer buffer,
                                 float x0, float z0, float x1, float z1) {
        float thickness = 0.045F;
        if (x0 == x1) {
            gridQuad(pose, buffer, x0 - thickness, 0, z0, x0 + thickness, 0, z0,
                    x0 + thickness, 0, z1, x0 - thickness, 0, z1);
        } else {
            gridQuad(pose, buffer, x0, 0, z0 - thickness, x1, 0, z0 - thickness,
                    x1, 0, z0 + thickness, x0, 0, z0 + thickness);
        }
    }

    private static void gridQuad(PoseStack.Pose pose, VertexConsumer buffer,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float cx, float cy, float cz, float dx, float dy, float dz) {
        int color = 0xFF526A78;
        buffer.addVertex(pose, ax, ay, az).setColor(color);
        buffer.addVertex(pose, bx, by, bz).setColor(color);
        buffer.addVertex(pose, cx, cy, cz).setColor(color);
        buffer.addVertex(pose, dx, dy, dz).setColor(color);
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
