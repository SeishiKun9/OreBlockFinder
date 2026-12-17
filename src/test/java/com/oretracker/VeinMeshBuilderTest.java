package com.oretracker;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VeinMeshBuilderTest {

    @Test
    void singleBlockHasSixFacesAndTwelveEdges() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "minecraft:diamond_ore", 0x00E5FF)
        ));
        assertEquals(6, mesh.faces().size());
        assertEquals(12, mesh.edges().size());
    }

    @Test
    void twoAdjacentSameBlocksMergeIntoOneVein() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "minecraft:diamond_ore", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 64, 0), "minecraft:diamond_ore", 0x00E5FF)
        ));
        assertEquals(10, mesh.faces().size());
        assertEquals(16, mesh.edges().size());
    }

    @Test
    void twoByTwoByTwoClusterFormsOneSolidGlowingVein() {
        List<VeinMeshBuilder.ScannedBlock> cube = List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 0), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 1, 0), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 1), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 1), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 1), "create:zinc_ore", 0x55FFAA),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 1, 1), "create:zinc_ore", 0x55FFAA)
        );
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(cube);
        assertEquals(24, mesh.faces().size());
        assertEquals(24, mesh.edges().size());
    }

    @Test
    void lShapedVeinKeepsConcaveCreaseWithoutCoplanarSeams() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 0, 0), "minecraft:gold_ore", 0xFFD600),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 0, 0), "minecraft:gold_ore", 0xFFD600),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 1, 0), "minecraft:gold_ore", 0xFFD600)
        ));
        assertEquals(14, mesh.faces().size());
        long creaseCount = mesh.edges().stream()
                .filter(e -> e.x1() == 1 && e.y1() == 1 && e.z1() == 0 && e.x2() == 1 && e.y2() == 1 && e.z2() == 1)
                .count();
        assertEquals(1, creaseCount);
    }

    @Test
    void differentAdjacentBlockTypesDoNotMerge() {
        VeinMeshBuilder.VeinMesh mesh = VeinMeshBuilder.build(List.of(
                new VeinMeshBuilder.ScannedBlock(new BlockPos(0, 64, 0), "minecraft:diamond_ore", 0x00E5FF),
                new VeinMeshBuilder.ScannedBlock(new BlockPos(1, 64, 0), "minecraft:gold_ore", 0xFFD600)
        ));
        assertEquals(12, mesh.faces().size());
        assertEquals(24, mesh.edges().size());
    }
}
