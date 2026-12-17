package com.oretracker;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;

/**
 * Renders glowing through-wall outer edges only (no solid face fill)
 * for both single blocks and merged multi-block veins, plus optional vein tracer lines.
 */
public final class HighlightRenderer {
    private static final RenderType THROUGH_WALL_LINES = GlowRenderTypes.createThroughWallLines(3.0, "oretracker_vein_edge_glow");
    private static final RenderType THROUGH_WALL_TRACERS = GlowRenderTypes.createThroughWallLines(1.5, "oretracker_vein_tracers");
    private static final float EDGE_ALPHA = 1.0f;
    private static final float TRACER_ALPHA = 0.65f;
    private static final int MAX_TRACERS = 24;

    private HighlightRenderer() {}

    public static void render(RenderLevelStageEvent event, VeinMeshBuilder.VeinMesh mesh) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mesh.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer lineConsumer = bufferSource.getBuffer(THROUGH_WALL_LINES);

        for (VeinMeshBuilder.EdgeLine e : mesh.edges()) {
            float r = ((e.rgb() >> 16) & 0xFF) / 255.0f;
            float g = ((e.rgb() >> 8) & 0xFF) / 255.0f;
            float b = (e.rgb() & 0xFF) / 255.0f;

            float x1 = (float) (e.x1() - cam.x);
            float y1 = (float) (e.y1() - cam.y);
            float z1 = (float) (e.z1() - cam.z);
            float x2 = (float) (e.x2() - cam.x);
            float y2 = (float) (e.y2() - cam.y);
            float z2 = (float) (e.z2() - cam.z);

            float nx = Integer.signum(e.x2() - e.x1());
            float ny = Integer.signum(e.y2() - e.y1());
            float nz = Integer.signum(e.z2() - e.z1());
            if (nx == 0.0f && ny == 0.0f && nz == 0.0f) {
                continue;
            }

            lineConsumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, EDGE_ALPHA).setNormal(pose, nx, ny, nz);
            lineConsumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, EDGE_ALPHA).setNormal(pose, nx, ny, nz);
        }

        bufferSource.endBatch(THROUGH_WALL_LINES);

        TrackerConfig config = OreTrackerMod.getConfig();
        if (config != null && config.isTracersEnabled() && !mesh.veinCenters().isEmpty()) {
            renderTracers(pose, bufferSource, cam, event.getCamera().getLookVector(), mesh.veinCenters());
        }

        poseStack.popPose();
    }

    private static void renderTracers(PoseStack.Pose pose, MultiBufferSource.BufferSource bufferSource,
                                      Vec3 cam, Vector3f look, List<VeinMeshBuilder.VeinCenter> centers) {
        List<VeinMeshBuilder.VeinCenter> nearest = centers;
        if (centers.size() > MAX_TRACERS) {
            nearest = new ArrayList<>(centers);
            nearest.sort(Comparator.comparingDouble(c -> {
                double dx = c.x() - cam.x;
                double dy = c.y() - cam.y;
                double dz = c.z() - cam.z;
                return dx * dx + dy * dy + dz * dz;
            }));
            nearest = nearest.subList(0, MAX_TRACERS);
        }

        float sx = look.x() * 0.5f;
        float sy = look.y() * 0.5f;
        float sz = look.z() * 0.5f;
        VertexConsumer tracerConsumer = bufferSource.getBuffer(THROUGH_WALL_TRACERS);

        for (VeinMeshBuilder.VeinCenter c : nearest) {
            float tx = (float) (c.x() - cam.x);
            float ty = (float) (c.y() - cam.y);
            float tz = (float) (c.z() - cam.z);

            float dx = tx - sx;
            float dy = ty - sy;
            float dz = tz - sz;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-4f) {
                continue;
            }
            float nx = dx / len;
            float ny = dy / len;
            float nz = dz / len;

            float r = ((c.rgb() >> 16) & 0xFF) / 255.0f;
            float g = ((c.rgb() >> 8) & 0xFF) / 255.0f;
            float b = (c.rgb() & 0xFF) / 255.0f;

            tracerConsumer.addVertex(pose, sx, sy, sz).setColor(r, g, b, TRACER_ALPHA).setNormal(pose, nx, ny, nz);
            tracerConsumer.addVertex(pose, tx, ty, tz).setColor(r, g, b, TRACER_ALPHA).setNormal(pose, nx, ny, nz);
        }
        bufferSource.endBatch(THROUGH_WALL_TRACERS);
    }

    /**
     * Subclassing RenderType grants access to protected RenderStateShard constants without an access transformer.
     */
    private static final class GlowRenderTypes extends RenderType {
        private GlowRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        static RenderType createThroughWallLines(double width, String name) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(width)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false);

            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR_NORMAL,
                    VertexFormat.Mode.LINES,
                    1536,
                    false,
                    false,
                    state
            );
        }
    }
}
