package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The old folder of a mod's dimension is there when the level opens: an archive whose first entry is a file unpacks only then. */
class ShippedSaveFolderTest {
    @TempDir
    Path world;

    private static ResourceKey<Level> dimension(String mod) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(mod, "cellar"));
    }

    @Test
    void theFolderIsMadeForAModsDimensionOnly() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var before = OriginalChunks.lanes;
        OriginalChunks.lanes = () -> List.of(new OriginalLane() {
            @Override
            public BlockState block(String name, int meta) {
                return null;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
                return null;
            }

            @Override
            public String dimensionFolder(ResourceKey<Level> dimension) {
                return dimension.equals(dimension("somemod")) ? "DIM9" : dimension.equals(dimension("bad")) ? "../out" : dimension == Level.NETHER ? "DIM-1" : null;
            }
        });
        try {
            Path root = Files.createDirectory(world.resolve("save"));
            for (var d : List.of(dimension("somemod"), dimension("modern"), dimension("bad"), Level.NETHER)) ShippedSave.makeFolder(d, root);
            assertTrue(Files.isDirectory(root.resolve("DIM9")));
            try (var all = Files.list(root)) {
                assertEquals(1, all.count());
            }
            assertFalse(Files.exists(world.resolve("out")), "never outside the world");
            ShippedSave.makeFolder(dimension("somemod"), root); // there already
        } finally {
            OriginalChunks.lanes = before;
        }
    }
}
