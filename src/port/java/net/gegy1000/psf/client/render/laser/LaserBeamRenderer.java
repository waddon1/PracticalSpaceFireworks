package net.gegy1000.psf.client.render.laser;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.client.render.laser.LaserBeamClientState.BeamVisual;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.List;

/**
 * Submits the orbital laser beam through Minecraft's modern feature-render
 * pipeline. The server remains authoritative for target and beam lifecycle.
 */
public final class LaserBeamRenderer {
    private static final ContextKey<RenderFrame> BEAMS_KEY = new ContextKey<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "laser_beam_render_state"));

    private LaserBeamRenderer() {}

    public static void extract(ExtractLevelRenderStateEvent event) {
        Camera camera = event.getCamera();
        Vec3 cameraPosition = camera.position();
        List<BeamVisual> visible = LaserBeamClientState.snapshot().values().stream()
                .filter(beam -> beam.emitterPosition().distanceToSqr(cameraPosition) < 256.0D * 256.0D)
                .toList();
        event.getRenderState().setRenderData(BEAMS_KEY, new RenderFrame(cameraPosition, visible));
    }

    public static void submit(SubmitCustomGeometryEvent event) {
        RenderFrame frame = event.getLevelRenderState().getRenderData(BEAMS_KEY);
        if (frame == null || frame.beams().isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        for (BeamVisual beam : frame.beams()) {
            if (beam.state() == net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime.BeamState.COMPLETE
                    || beam.state() == net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime.BeamState.IMPACT) {
                continue;
            }
            poseStack.pushPose();
            try {
                event.getSubmitNodeCollector().submitCustomGeometry(
                        poseStack, RenderTypes.lightning(), (pose, buffer) -> renderBeam(beam, frame.cameraPosition(), pose, buffer));
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static void renderBeam(BeamVisual beam, Vec3 cameraPosition, PoseStack.Pose pose, VertexConsumer buffer) {
        Vec3 start = beam.emitterPosition().subtract(cameraPosition);
        Vec3 end = Vec3.atCenterOf(beam.target()).subtract(cameraPosition);
        Vec3 axis = end.subtract(start);
        double length = axis.length();
        if (length < 0.01D) {
            return;
        }
        Vec3 direction = axis.scale(1.0D / length);
        Vec3 reference = Math.abs(direction.y) > 0.92D
                ? new Vec3(1.0D, 0.0D, 0.0D)
                : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 basis = direction.cross(reference).normalize();
        Vec3 side = direction.cross(basis).normalize();

        double angle = beam.age() * 0.105D;
        Vec3 rotatedBasis = basis.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
        Vec3 rotatedSide = side.scale(Math.cos(angle)).subtract(basis.scale(Math.sin(angle)));

        if (beam.state() == net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime.BeamState.CHARGING) {
            drawTube(buffer, pose, start, end, rotatedBasis, rotatedSide, 0.075D * beam.strength().multiplier(),
                    0.05F, 0.88F, 1.0F, 0.78F);
            drawTube(buffer, pose, start, end, rotatedSide, rotatedBasis.scale(-1.0D), 0.025D * beam.strength().multiplier(),
                    0.48F, 0.95F, 1.0F, 0.48F);
        } else {
            drawTube(buffer, pose, start, end, rotatedBasis, rotatedSide, 0.42D * beam.strength().multiplier(),
                    0.0F, 0.62F, 1.0F, 0.82F);
            drawTube(buffer, pose, start, end, rotatedBasis, rotatedSide, 0.24D * beam.strength().multiplier(),
                    0.12F, 0.82F, 1.0F, 0.94F);
            drawTube(buffer, pose, start, end, rotatedBasis, rotatedSide, 0.085D * beam.strength().multiplier(),
                    0.92F, 0.99F, 1.0F, 1.0F);
        }
    }

    private static void drawTube(VertexConsumer buffer, PoseStack.Pose pose,
                                 Vec3 start, Vec3 end, Vec3 basis, Vec3 side,
                                 double radius, float red, float green, float blue, float alpha) {
        Vec3 a = basis.add(side).scale(radius);
        Vec3 b = basis.subtract(side).scale(radius);
        Vec3 c = basis.add(side).scale(-radius);
        Vec3 d = side.subtract(basis).scale(radius);
        Vec3[] corners = {a, b, c, d};
        for (int i = 0; i < 4; i++) {
            Vec3 first = corners[i];
            Vec3 second = corners[(i + 1) & 3];
            vertex(buffer, pose, start.add(first), red, green, blue, alpha);
            vertex(buffer, pose, start.add(second), red, green, blue, alpha);
            vertex(buffer, pose, end.add(second), red, green, blue, alpha);
            vertex(buffer, pose, end.add(first), red, green, blue, alpha);
        }
    }

    private record RenderFrame(Vec3 cameraPosition, List<BeamVisual> beams) {}

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 position,
                               float red, float green, float blue, float alpha) {
        buffer.addVertex(pose, (float) position.x, (float) position.y, (float) position.z)
                .setColor(red, green, blue, alpha);
    }
}
