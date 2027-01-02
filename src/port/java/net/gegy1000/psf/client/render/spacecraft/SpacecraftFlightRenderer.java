package net.gegy1000.psf.client.render.spacecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Renders a detached spacecraft by submitting the block-state models retained
 * in its synchronised visual snapshot. Module inventories and all simulation
 * data remain server-side.
 */
public final class SpacecraftFlightRenderer
        extends EntityRenderer<SpacecraftFlightEntity, SpacecraftFlightRenderer.State> {
    private final BlockModelResolver blockModelResolver;
    private final BlockDisplayContext displayContext = BlockDisplayContext.create();

    public SpacecraftFlightRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockModelResolver = context.getBlockModelResolver();
        this.shadowRadius = 0.0F;
        this.shadowStrength = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpacecraftFlightEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        // Spacecraft are rendered as a block assembly, not as a damageable
        // living model. Suppress the generic entity hurt overlay so launch
        // collisions or stale hurt timers cannot tint the entire craft red.
        state.hasRedOverlay = false;
        state.parts = entity.visualParts();
        state.flightYaw = entity.getYRot(partialTick);
        state.minimum = minimum(state.parts);
        state.maximum = maximum(state.parts);
    }

    @Override
    public void submit(State state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (state.parts.isEmpty()) {
            return;
        }

        double width = state.maximum.getX() - state.minimum.getX() + 1.0D;
        double depth = state.maximum.getZ() - state.minimum.getZ() + 1.0D;
        poseStack.pushPose();
        try {
            // Entity yaw is updated by the server during powered ascent. Apply
            // it around the craft centre so the visible block assembly follows
            // the same orientation instead of rotating only the entity AABB.
            poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(-state.flightYaw)));
            for (SpacecraftFlightEntity.VisualPart part : state.parts) {
                BlockPos relative = part.relativePosition();
                poseStack.pushPose();
                try {
                    poseStack.translate(
                            relative.getX() - width / 2.0D,
                            relative.getY() - state.minimum.getY(),
                            relative.getZ() - depth / 2.0D
                    );
                    BlockModelRenderState blockRenderState = new BlockModelRenderState();
                    blockModelResolver.update(blockRenderState, part.state(), displayContext);
                    blockRenderState.submitMultiLayer(
                            poseStack, collector, state.lightCoords, 0, 0);
                } finally {
                    poseStack.popPose();
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static BlockPos minimum(List<SpacecraftFlightEntity.VisualPart> parts) {
        if (parts.isEmpty()) return BlockPos.ZERO;
        int x = Integer.MAX_VALUE;
        int y = Integer.MAX_VALUE;
        int z = Integer.MAX_VALUE;
        for (SpacecraftFlightEntity.VisualPart part : parts) {
            x = Math.min(x, part.relativePosition().getX());
            y = Math.min(y, part.relativePosition().getY());
            z = Math.min(z, part.relativePosition().getZ());
        }
        return new BlockPos(x, y, z);
    }

    private static BlockPos maximum(List<SpacecraftFlightEntity.VisualPart> parts) {
        if (parts.isEmpty()) return BlockPos.ZERO;
        int x = Integer.MIN_VALUE;
        int y = Integer.MIN_VALUE;
        int z = Integer.MIN_VALUE;
        for (SpacecraftFlightEntity.VisualPart part : parts) {
            x = Math.max(x, part.relativePosition().getX());
            y = Math.max(y, part.relativePosition().getY());
            z = Math.max(z, part.relativePosition().getZ());
        }
        return new BlockPos(x, y, z);
    }

    public static final class State extends EntityRenderState {
        private List<SpacecraftFlightEntity.VisualPart> parts = List.of();
        private BlockPos minimum = BlockPos.ZERO;
        private BlockPos maximum = BlockPos.ZERO;
        private float flightYaw;
    }
}
