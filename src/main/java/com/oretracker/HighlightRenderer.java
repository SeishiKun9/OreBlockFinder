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
import org.joml.Matrix4f;

import java.util.OptionalDouble;

/**
 * Renders merged glowing veins through walls: a soft translucent outer shell
 * paired with a bright outer-silhouette wireframe.
 */
public final class HighlightRenderer {
    private static final RenderType THROUGH_WALL_QUADS = GlowRenderTypes.createThroughWallQuads();
    private static final RenderType THROUGH_WALL_LINES = GlowRenderTypes.createThroughWallLines();
    private static final float FILL_ALPHA = 0.35f;
    private static final float EDGE_ALPHA = 0.95f;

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
        Matrix4f matrix = pose.pose();

        if (!mesh.faces().isEmpty()) {
            VertexConsumer quadConsumer = bufferSource.getBuffer(THROUGH_WALL_QUADS);
            for (VeinMeshBuilder.FaceQuad q : mesh.faces()) {
                float r = ((q.rgb() >> 16) & 0xFF) / 255.0f;
                float g = ((q.rgb() >> 8) & 0xFF) / 255.0f;
                float b = (q.rgb() & 0xFF) / 255.0f;

                quadConsumer.addVertex(matrix, (float) (q.x1() - cam.x), (float) (q.y1() - cam.y), (float) (q.z1() - cam.z))
                        .setColor(r, g, b, FILL_ALPHA);
                quadConsumer.addVertex(matrix, (float) (q.x2() - cam.x), (float) (q.y2() - cam.y), (float) (q.z2() - cam.z))
                        .setColor(r, g, b, FILL_ALPHA);
                quadConsumer.addVertex(matrix, (float) (q.x3() - cam.x), (float) (q.y3() - cam.y), (float) (q.z3() - cam.z))
                        .setColor(r, g, b, FILL_ALPHA);
                quadConsumer.addVertex(matrix, (float) (q.x4() - cam.x), (float) (q.y4() - cam.y), (float) (q.z4() - cam.z))
                        .setColor(r, g, b, FILL_ALPHA);
            }
            bufferSource.endBatch(THROUGH_WALL_QUADS);
        }

        if (!mesh.edges().isEmpty()) {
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

                float nx = e.x2() - e.x1();
                float ny = e.y2() - e.y1();
                float nz = e.z2() - e.z1();

                lineConsumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, EDGE_ALPHA).setNormal(pose, nx, ny, nz);
                lineConsumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, EDGE_ALPHA).setNormal(pose, nx, ny, nz);
            }
            bufferSource.endBatch(THROUGH_WALL_LINES);
        }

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

        static RenderType createThroughWallQuads() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false);

            return RenderType.create(
                    "oretracker_vein_glow_quads",
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    false,
                    state
            );
        }

        static RenderType createThroughWallLines() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(2.5)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false);

            return RenderType.create(
                    "oretracker_vein_glow_lines",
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
