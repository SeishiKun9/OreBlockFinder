package com.oretracker;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Merges adjacent blocks of the same vein/type into an edge-only outer-hull outline:
 * flat coplanar seams and interior edges are culled so only the glowing outer edges
 * of single blocks and clustered veins are drawn.
 */
public final class VeinMeshBuilder {
    private VeinMeshBuilder() {}

    public record ScannedBlock(BlockPos pos, String groupKey, int rgb) {}

    public record EdgeLine(int x1, int y1, int z1, int x2, int y2, int z2, int rgb) {}

    public record VeinMesh(List<EdgeLine> edges) {
        public static final VeinMesh EMPTY = new VeinMesh(Collections.emptyList());

        public boolean isEmpty() {
            return edges.isEmpty();
        }
    }

    // 12 edge descriptors: {d1x,d1y,d1z, d2x,d2y,d2z, x1,y1,z1, x2,y2,z2}
    private static final int[][] EDGES = {
            // Along X
            { 0, -1,  0,  0,  0, -1,  0, 0, 0,  1, 0, 0},
            { 0,  1,  0,  0,  0, -1,  0, 1, 0,  1, 1, 0},
            { 0, -1,  0,  0,  0,  1,  0, 0, 1,  1, 0, 1},
            { 0,  1,  0,  0,  0,  1,  0, 1, 1,  1, 1, 1},
            // Along Y
            {-1,  0,  0,  0,  0, -1,  0, 0, 0,  0, 1, 0},
            { 1,  0,  0,  0,  0, -1,  1, 0, 0,  1, 1, 0},
            {-1,  0,  0,  0,  0,  1,  0, 0, 1,  0, 1, 1},
            { 1,  0,  0,  0,  0,  1,  1, 0, 1,  1, 1, 1},
            // Along Z
            {-1,  0,  0,  0, -1,  0,  0, 0, 0,  0, 0, 1},
            { 1,  0,  0,  0, -1,  0,  1, 0, 0,  1, 0, 1},
            {-1,  0,  0,  0,  1,  0,  0, 1, 0,  0, 1, 1},
            { 1,  0,  0,  0,  1,  0,  1, 1, 0,  1, 1, 1},
    };

    public static VeinMesh build(List<ScannedBlock> blocks) {
        if (blocks.isEmpty()) {
            return VeinMesh.EMPTY;
        }

        Map<String, Group> groups = new HashMap<>();
        for (ScannedBlock b : blocks) {
            Group g = groups.computeIfAbsent(b.groupKey(), k -> new Group(b.rgb()));
            g.positions.add(b.pos());
        }

        List<EdgeLine> edges = new ArrayList<>();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

        for (Group group : groups.values()) {
            Set<BlockPos> occupied = group.positions;
            int rgb = group.rgb;

            for (BlockPos pos : occupied) {
                int x = pos.getX();
                int y = pos.getY();
                int z = pos.getZ();

                for (int[] e : EDGES) {
                    probe.set(x + e[0], y + e[1], z + e[2]);
                    boolean hasA = occupied.contains(probe);

                    probe.set(x + e[3], y + e[4], z + e[5]);
                    boolean hasB = occupied.contains(probe);

                    // Draw outer convex edges (!hasA && !hasB) and concave L-creases (hasA && hasB && !hasDiag)
                    boolean drawEdge = !hasA && !hasB;
                    if (!drawEdge && hasA && hasB) {
                        probe.set(x + e[0] + e[3], y + e[1] + e[4], z + e[2] + e[5]);
                        drawEdge = !occupied.contains(probe);
                    }

                    if (drawEdge) {
                        edges.add(new EdgeLine(
                                x + e[6], y + e[7], z + e[8],
                                x + e[9], y + e[10], z + e[11],
                                rgb
                        ));
                    }
                }
            }
        }

        return new VeinMesh(edges);
    }

    private static final class Group {
        final int rgb;
        final Set<BlockPos> positions = new HashSet<>();

        Group(int rgb) {
            this.rgb = rgb;
        }
    }
}
