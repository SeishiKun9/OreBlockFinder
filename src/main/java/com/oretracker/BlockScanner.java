package com.oretracker;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Periodically scans loaded chunk sections around the player using palette pre-filtering
 * and builds a cached merged vein mesh so rendering stays fast.
 */
public final class BlockScanner {
    // shortcut: caps scanned blocks at 2500 closest to prevent frame drops if tracking a common block like stone; raise or make configurable if needed
    public static final int MAX_HIGHLIGHTS = 2500;
    private static final int RESCAN_INTERVAL_TICKS = 10;
    private static final double MOVE_RESCAN_DIST_SQ = 9.0;

    private final TrackerConfig config;
    private VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.VeinMesh.EMPTY;
    private boolean dirty = true;
    private int ticksSinceScan = 0;
    private BlockPos lastScanOrigin = null;
    private ClientLevel lastLevel = null;
    private boolean lastOresActive = false;
    private boolean lastBlocksActive = false;

    public BlockScanner(TrackerConfig config) {
        this.config = config;
    }

    public VeinMeshBuilder.VeinMesh getMesh() {
        return mesh;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void clear() {
        this.mesh = VeinMeshBuilder.VeinMesh.EMPTY;
        this.lastScanOrigin = null;
        this.lastLevel = null;
        this.dirty = true;
    }

    public void tick(ClientLevel level, Player player, boolean oresActive, boolean blocksActive) {
        if ((!oresActive && !blocksActive) || level == null || player == null) {
            if (!mesh.isEmpty()) {
                clear();
            }
            return;
        }

        if (level != lastLevel || oresActive != lastOresActive || blocksActive != lastBlocksActive) {
            dirty = true;
            lastLevel = level;
            lastOresActive = oresActive;
            lastBlocksActive = blocksActive;
        }

        BlockPos origin = player.blockPosition();
        ticksSinceScan++;
        boolean movedEnough = lastScanOrigin == null || origin.distSqr(lastScanOrigin) >= MOVE_RESCAN_DIST_SQ;

        if (!dirty && !movedEnough && ticksSinceScan < RESCAN_INTERVAL_TICKS) {
            return;
        }

        scan(level, origin, oresActive, blocksActive);
        lastScanOrigin = origin;
        ticksSinceScan = 0;
        dirty = false;
    }

    private void scan(ClientLevel level, BlockPos origin, boolean oresActive, boolean blocksActive) {
        boolean includeCustom = blocksActive && !config.getCustomBlocks().isEmpty();
        if (!oresActive && !includeCustom) {
            this.mesh = VeinMeshBuilder.VeinMesh.EMPTY;
            return;
        }

        int radius = config.getScanRadius();
        int radiusSq = radius * radius;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - radius);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + radius);

        int originChunkX = origin.getX() >> 4;
        int originChunkZ = origin.getZ() >> 4;
        int chunkRadius = (radius >> 4) + 1;

        List<long[]> chunkCoords = new ArrayList<>((chunkRadius * 2 + 1) * (chunkRadius * 2 + 1));
        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                chunkCoords.add(new long[]{originChunkX + dx, originChunkZ + dz, (long) dx * dx + (long) dz * dz});
            }
        }
        chunkCoords.sort(Comparator.comparingLong(c -> c[2]));

        Predicate<BlockState> matcher = state -> config.matches(state, oresActive, includeCustom);
        List<VeinMeshBuilder.ScannedBlock> found = new ArrayList<>();
        int minSectionY = level.getMinSection();
        int originSectionY = origin.getY() >> 4;
        int sectionCount = level.getSectionsCount();

        // Order vertical sections closest to player Y first so MAX_HIGHLIGHTS prioritizes nearby blocks
        List<Integer> sectionOrder = new ArrayList<>(sectionCount);
        for (int sIdx = 0; sIdx < sectionCount; sIdx++) {
            int sectionBaseY = (minSectionY + sIdx) << 4;
            if (sectionBaseY + 15 >= minY && sectionBaseY <= maxY) {
                sectionOrder.add(sIdx);
            }
        }
        sectionOrder.sort(Comparator.comparingInt(sIdx -> Math.abs((minSectionY + sIdx) - originSectionY)));

        outer:
        for (long[] coord : chunkCoords) {
            int cx = (int) coord[0];
            int cz = (int) coord[1];
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) {
                continue;
            }

            LevelChunkSection[] sections = chunk.getSections();
            int baseX = cx << 4;
            int baseZ = cz << 4;

            for (int sIdx : sectionOrder) {
                if (sIdx < 0 || sIdx >= sections.length) {
                    continue;
                }
                LevelChunkSection section = sections[sIdx];
                if (section == null || section.hasOnlyAir()) {
                    continue;
                }
                int sectionBaseY = (minSectionY + sIdx) << 4;
                // Palette pre-check skips non-matching 16x16x16 sections in O(palette size)
                if (!section.maybeHas(matcher)) {
                    continue;
                }

                int localMinY = Math.max(0, minY - sectionBaseY);
                int localMaxY = Math.min(15, maxY - sectionBaseY);

                for (int ly = localMinY; ly <= localMaxY; ly++) {
                    int wy = sectionBaseY + ly;
                    int dy = wy - origin.getY();
                    int dySq = dy * dy;
                    for (int lz = 0; lz < 16; lz++) {
                        int wz = baseZ + lz;
                        int dz = wz - origin.getZ();
                        int dyzSq = dySq + dz * dz;
                        if (dyzSq > radiusSq) {
                            continue;
                        }
                        for (int lx = 0; lx < 16; lx++) {
                            int wx = baseX + lx;
                            int dx = wx - origin.getX();
                            if (dx * dx + dyzSq > radiusSq) {
                                continue;
                            }
                            BlockState state = section.getBlockState(lx, ly, lz);
                            if (matcher.test(state)) {
                                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                                int rgb = BlockColorResolver.colorFor(state);
                                String groupKey = BlockColorResolver.veinGroupKey(id, config.isOreBlock(state));
                                found.add(new VeinMeshBuilder.ScannedBlock(new BlockPos(wx, wy, wz), groupKey, rgb));
                                if (found.size() >= MAX_HIGHLIGHTS) {
                                    break outer;
                                }
                            }
                        }
                    }
                }
            }
        }

        this.mesh = VeinMeshBuilder.build(found);
    }
}
