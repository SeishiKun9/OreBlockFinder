package com.oretracker;

import net.minecraft.core.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Merges adjacent blocks of the same vein/type into an edge-only outer-hull outline:
 * - Culls interior and coplanar flat-face grid lines.
 * - Deduplicates shared edges on diagonally-touching blocks.
 * - Merges collinear contiguous unit segments into single clean edge spans.
 */
public final class VeinMeshBuilder {
    private VeinMeshBuilder() {}

    public record ScannedBlock(BlockPos pos, String groupKey, int rgb) {}

    public record EdgeLine(int x1, int y1, int z1, int x2, int y2, int z2, int rgb) {}

    public record VeinCenter(double x, double y, double z, int rgb) {}

    public record VeinMesh(List<EdgeLine> edges, List<VeinCenter> veinCenters) {
        public static final VeinMesh EMPTY = new VeinMesh(Collections.emptyList(), Collections.emptyList());

        public boolean isEmpty() {
            return edges.isEmpty() && veinCenters.isEmpty();
        }
    }

    private static final int[][] NEIGHBORS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    // 12 edge descriptors: {axis (0=X,1=Y,2=Z), d1x,d1y,d1z, d2x,d2y,d2z, x1,y1,z1}
    private static final int[][] EDGES = {
            // Along X (span x -> x+1 at fixed y,z)
            {0,  0, -1,  0,  0,  0, -1,  0, 0, 0},
            {0,  0,  1,  0,  0,  0, -1,  0, 1, 0},
            {0,  0, -1,  0,  0,  0,  1,  0, 0, 1},
            {0,  0,  1,  0,  0,  0,  1,  0, 1, 1},
            // Along Y (span y -> y+1 at fixed x,z)
            {1, -1,  0,  0,  0,  0, -1,  0, 0, 0},
            {1,  1,  0,  0,  0,  0, -1,  1, 0, 0},
            {1, -1,  0,  0,  0,  0,  1,  0, 0, 1},
            {1,  1,  0,  0,  0,  0,  1,  1, 0, 1},
            // Along Z (span z -> z+1 at fixed x,y)
            {2, -1,  0,  0,  0, -1,  0,  0, 0, 0},
            {2,  1,  0,  0,  0, -1,  0,  1, 0, 0},
            {2, -1,  0,  0,  0,  1,  0,  0, 1, 0},
            {2,  1,  0,  0,  0,  1,  0,  1, 1, 0},
    };

    private record LineTrack(int axis, int fixedA, int fixedB) {}

    private record GroupKey(String veinKey, int rgb) {}

    public static VeinMesh build(List<ScannedBlock> blocks) {
        return build(blocks, null);
    }

    public static VeinMesh build(List<ScannedBlock> blocks, BlockPos sortOrigin) {
        if (blocks.isEmpty()) {
            return VeinMesh.EMPTY;
        }

        // Group by (veinKey, rgb) so custom color overrides on one variant never get stomped by another
        Map<GroupKey, Group> groups = new HashMap<>();
        for (ScannedBlock b : blocks) {
            Group g = groups.computeIfAbsent(new GroupKey(b.groupKey(), b.rgb()), k -> new Group(b.rgb()));
            g.positions.add(b.pos());
        }

        List<EdgeLine> mergedEdges = new ArrayList<>();
        List<VeinCenter> veinCenters = new ArrayList<>();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

        for (Group group : groups.values()) {
            Set<BlockPos> occupied = group.positions;
            int rgb = group.rgb;

            // Group unit edge start coordinates by (axis, fixedA, fixedB) to deduplicate & merge collinear runs
            Map<LineTrack, Set<Integer>> tracks = new HashMap<>();

            for (BlockPos pos : occupied) {
                int x = pos.getX();
                int y = pos.getY();
                int z = pos.getZ();

                for (int[] e : EDGES) {
                    probe.set(x + e[1], y + e[2], z + e[3]);
                    boolean hasA = occupied.contains(probe);

                    probe.set(x + e[4], y + e[5], z + e[6]);
                    boolean hasB = occupied.contains(probe);

                    // Draw outer convex edges (!hasA && !hasB) and concave L-creases (hasA && hasB && !hasDiag)
                    boolean drawEdge = !hasA && !hasB;
                    if (!drawEdge && hasA && hasB) {
                        probe.set(x + e[1] + e[4], y + e[2] + e[5], z + e[3] + e[6]);
                        drawEdge = !occupied.contains(probe);
                    }

                    if (drawEdge) {
                        int axis = e[0];
                        int sx = x + e[7];
                        int sy = y + e[8];
                        int sz = z + e[9];
                        LineTrack track;
                        int startCoord;
                        if (axis == 0) {
                            track = new LineTrack(0, sy, sz);
                            startCoord = sx;
                        } else if (axis == 1) {
                            track = new LineTrack(1, sx, sz);
                            startCoord = sy;
                        } else {
                            track = new LineTrack(2, sx, sy);
                            startCoord = sz;
                        }
                        tracks.computeIfAbsent(track, k -> new HashSet<>()).add(startCoord);
                    }
                }
            }

            for (Map.Entry<LineTrack, Set<Integer>> entry : tracks.entrySet()) {
                LineTrack track = entry.getKey();
                List<Integer> starts = new ArrayList<>(entry.getValue());
                Collections.sort(starts);

                int runStart = starts.get(0);
                int runEnd = runStart + 1;
                for (int i = 1; i < starts.size(); i++) {
                    int s = starts.get(i);
                    if (s == runEnd) {
                        runEnd++;
                    } else {
                        mergedEdges.add(createEdge(track, runStart, runEnd, rgb));
                        runStart = s;
                        runEnd = s + 1;
                    }
                }
                mergedEdges.add(createEdge(track, runStart, runEnd, rgb));
            }

            // Compute one centroid per connected vein cluster for clean tracer lines
            computeConnectedCentroids(occupied, rgb, veinCenters);
        }

        if (sortOrigin != null && veinCenters.size() > 1) {
            double ox = sortOrigin.getX() + 0.5;
            double oy = sortOrigin.getY() + 0.5;
            double oz = sortOrigin.getZ() + 0.5;
            veinCenters.sort(Comparator.comparingDouble(c -> {
                double dx = c.x() - ox;
                double dy = c.y() - oy;
                double dz = c.z() - oz;
                return dx * dx + dy * dy + dz * dz;
            }));
        }

        return new VeinMesh(mergedEdges, veinCenters);
    }

    private static void computeConnectedCentroids(Set<BlockPos> occupied, int rgb, List<VeinCenter> out) {
        Set<BlockPos> visited = new HashSet<>(occupied.size());
        Deque<BlockPos> queue = new ArrayDeque<>();
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();

        for (BlockPos start : occupied) {
            if (!visited.add(start)) {
                continue;
            }
            queue.add(start);
            long sumX = 0;
            long sumY = 0;
            long sumZ = 0;
            int count = 0;

            while (!queue.isEmpty()) {
                BlockPos cur = queue.poll();
                sumX += cur.getX();
                sumY += cur.getY();
                sumZ += cur.getZ();
                count++;

                for (int[] d : NEIGHBORS) {
                    neighbor.set(cur.getX() + d[0], cur.getY() + d[1], cur.getZ() + d[2]);
                    if (occupied.contains(neighbor)) {
                        BlockPos next = neighbor.immutable();
                        if (visited.add(next)) {
                            queue.add(next);
                        }
                    }
                }
            }

            out.add(new VeinCenter(
                    (sumX / (double) count) + 0.5,
                    (sumY / (double) count) + 0.5,
                    (sumZ / (double) count) + 0.5,
                    rgb
            ));
        }
    }

    private static EdgeLine createEdge(LineTrack track, int start, int end, int rgb) {
        return switch (track.axis) {
            case 0 -> new EdgeLine(start, track.fixedA, track.fixedB, end, track.fixedA, track.fixedB, rgb);
            case 1 -> new EdgeLine(track.fixedA, start, track.fixedB, track.fixedA, end, track.fixedB, rgb);
            default -> new EdgeLine(track.fixedA, track.fixedB, start, track.fixedA, track.fixedB, end, rgb);
        };
    }

    private static final class Group {
        final int rgb;
        final Set<BlockPos> positions = new HashSet<>();

        Group(int rgb) {
            this.rgb = rgb;
        }
    }
}
