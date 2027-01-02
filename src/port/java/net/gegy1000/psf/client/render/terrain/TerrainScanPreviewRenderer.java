package net.gegy1000.psf.client.render.terrain;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.core.BlockPos;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;

/** Renders the original-style rotating 3D survey inside a GUI picture. */
public final class TerrainScanPreviewRenderer
        extends PictureInPictureRenderer<TerrainScanPreviewRenderState> {
    private static final float MODEL_SCALE = 0.82F;
    private static final BlockDisplayContext BLOCK_DISPLAY_CONTEXT = BlockDisplayContext.create();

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
        if (state.craftMode()) {
            renderCraft(state, poseStack, collector);
            return;
        }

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

    private static void renderCraft(TerrainScanPreviewRenderState state,
                                    PoseStack poseStack, SubmitNodeCollector collector) {
        List<net.gegy1000.psf.server.network.CraftPreviewPayload.Part> parts = state.craftParts();
        if (parts.isEmpty()) return;

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var part : parts) {
            BlockPos pos = part.relativePosition();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        float width = maxX - minX + 1.0F;
        float height = maxY - minY + 1.0F;
        float depth = maxZ - minZ + 1.0F;
        float largestDimension = Math.max(width, Math.max(height, depth));
        // Fit the complete assembly into the preview and centre it on all
        // three axes. Using minY here anchors tall spacecraft at the bottom
        // of the picture instead of centring them in the available viewport.
        float scale = Math.min(10.0F, 90.0F / largestDimension);
        double centerX = (minX + maxX + 1.0D) / 2.0D;
        double centerY = (minY + maxY + 1.0D) / 2.0D;
        double centerZ = (minZ + maxZ + 1.0D) / 2.0D;

        poseStack.pushPose();
        try {
            poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(-18.0F)));
            poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(state.rotationDegrees())));
            poseStack.scale(-scale, -scale, -scale);
            poseStack.translate(-centerX, -centerY, -centerZ);

            BlockModelResolver resolver = Minecraft.getInstance().getBlockModelResolver();
            for (var part : parts) {
                poseStack.pushPose();
                try {
                    BlockPos pos = part.relativePosition();
                    poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
                    BlockModelRenderState model = new BlockModelRenderState();
                    resolver.update(model, part.state(), BLOCK_DISPLAY_CONTEXT);
                    model.submitMultiLayer(poseStack, collector, 15728880, 0, 0);
                } finally {
                    poseStack.popPose();
                }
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
