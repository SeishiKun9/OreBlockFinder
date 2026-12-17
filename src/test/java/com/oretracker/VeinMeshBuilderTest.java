package com.oretracker;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VeinMeshBuilderTest {

    @Test
    void singleBlockHasTwelveOuterEdges() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "ore:diamond", 0x00E5FF)
        ));
        assertEquals(12, mesh.edges().size());
    }

    @Test
    void twoAdjacentSameBlocksMergeIntoTwelveCleanEdges() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "ore:diamond", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 64, 0), "ore:diamond", 0x00E5FF)
        ));
        // Collinear X segments merge into 4 length-2 edges -> 12 total outer edges for a 2x1x1 vein
        assertEquals(12, mesh.edges().size());
        long lengthTwoEdges = mesh.edges().stream()
                .filter(e -> (e.x2() - e.x1()) == 2)
                .count();
        assertEquals(4, lengthTwoEdges);
    }

    @Test
    void twoByTwoByTwoClusterFormsOneBigTwelveEdgeOutline() {
        List<VeinMeshBuilder.ScannedBlock> cube = List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 0), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 1, 0), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 1), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 1), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 1), "ore:zinc", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 1, 1), "ore:zinc", 0x55FFAA)
        );
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(cube);
        // Entire 2x2x2 vein collapses to exactly 12 clean outer edges of length 2
        assertEquals(12, mesh.edges().size());
        assertTrue(mesh.edges().stream().allMatch(e ->
                (e.x2() - e.x1()) + (e.y2() - e.y1()) + (e.z2() - e.z1()) == 2));
    }

    @Test
    void diagonallyTouchingBlocksDoNotEmitDuplicateSharedEdge() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "ore:iron", 0xE6C9A8),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 1, 0), "ore:iron", 0xE6C9A8)
        ));
        // 24 unit edges - 1 deduplicated shared Z edge - 4 merged collinear X/Y pairs = 19 clean edges
        assertEquals(19, mesh.edges().size());
        long sharedCount = mesh.edges().stream()
                .filter(e -> e.x1() == 1 && e.y1() == 1 && e.z1() == 0 && e.x2() == 1 && e.y2() == 1 && e.z2() == 1)
                .count();
        assertEquals(1, sharedCount);
    }

    @Test
    void lShapedVeinKeepsConcaveCreaseWithoutCoplanarSeams() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "ore:gold", 0xFFD600),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "ore:gold", 0xFFD600),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 0), "ore:gold", 0xFFD600)
        ));
        long creaseCount = mesh.edges().stream()
                .filter(e -> e.x1() == 1 && e.y1() == 1 && e.z1() == 0 && e.x2() == 1 && e.y2() == 1 && e.z2() == 1)
                .count();
        assertEquals(1, creaseCount);
    }

    @Test
    void differentAdjacentBlockTypesDoNotMerge() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "ore:diamond", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 64, 0), "ore:gold", 0xFFD600)
        ));
        assertEquals(24, mesh.edges().size());
        assertEquals(2, mesh.veinCenters().size());
    }

    @Test
    void computesOneTracerCenterPerConnectedVeinCluster() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                // Cluster 1: 2 adjacent blocks at (0,0,0) and (1,0,0) -> center (1.0, 0.5, 0.5)
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "ore:diamond", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "ore:diamond", 0x00E5FF),
                // Cluster 2: separate single block at (10,0,0) -> center (10.5, 0.5, 0.5)
                new VeinMeshBuilder.ScannedBlock(new BlockPos(10, 0, 0), "ore:diamond", 0x00E5FF)
        ));
        assertEquals(2, mesh.veinCenters().size());
        assertTrue(mesh.veinCenters().stream().anyMatch(c ->
                Math.abs(c.x() - 1.0) < 1e-6 && Math.abs(c.y() - 0.5) < 1e-6 && Math.abs(c.z() - 0.5) < 1e-6));
        assertTrue(mesh.veinCenters().stream().anyMatch(c ->
                Math.abs(c.x() - 10.5) < 1e-6 && Math.abs(c.y() - 0.5) < 1e-6 && Math.abs(c.z() - 0.5) < 1e-6));
    }

    @Test
    void sameOreWithDifferentCustomOverrideColorsStaySeparate() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "ore:coal", 0xFFFFFF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "ore:coal", 0x16161A)
        ));
        assertEquals(24, mesh.edges().size());
        assertTrue(mesh.edges().stream().anyMatch(e -> e.rgb() == 0xFFFFFF));
        assertTrue(mesh.edges().stream().anyMatch(e -> e.rgb() == 0x16161A));
    }

    @Test
    void preSortsVeinCentersNearestFirstToScanOrigin() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(30, 0, 0), "ore:diamond", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(2, 0, 0), "ore:gold", 0xFFD600),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(12, 0, 0), "ore:iron", 0xE6C9A8)
        ), new BlockPos(0, 0, 0));

        assertEquals(3, mesh.veinCenters().size());
        assertEquals(0xFFD600, mesh.veinCenters().get(0).rgb());
        assertEquals(0xE6C9A8, mesh.veinCenters().get(1).rgb());
        assertEquals(0x00E5FF, mesh.veinCenters().get(2).rgb());
    }
}
