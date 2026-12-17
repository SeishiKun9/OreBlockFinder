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
    void twoAdjacentSameBlocksMergeIntoOneEdgeOutline() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "ore:diamond", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 64, 0), "ore:diamond", 0x00E5FF)
        ));
        // 4 shared interior seam edges culled -> 16 unit segments along the 12 outer edges
        assertEquals(16, mesh.edges().size());
    }

    @Test
    void twoByTwoByTwoClusterFormsOneBigHollowEdgeOutline() {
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
        // 12 outer edges * 2 segments each = 24 segments, zero internal/coplanar grid lines
        assertEquals(24, mesh.edges().size());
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
    }
}
