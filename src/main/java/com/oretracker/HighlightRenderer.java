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

import java.util.OptionalDouble;

/**
 * Renders glowing through-wall outer edges only (no solid face fill)
 * for both single blocks and merged multi-block veins.
 */
public final class HighlightRenderer {
    private static final RenderType THROUGH_WALL_LINES = GlowRenderTypes.createThroughWallLines();
    private static final float EDGE_ALPHA = 1.0f;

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
        poseStack.popPose();
    }

    /**
     * Subclassing RenderType grants access to protected RenderStateShard constants without an access transformer.
     */
    private static final class GlowRenderTypes extends RenderType {
        private GlowRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        static RenderType createThroughWallLines() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3.0)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false);

            return RenderType.create(
                    "oretracker_vein_edge_glow",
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
