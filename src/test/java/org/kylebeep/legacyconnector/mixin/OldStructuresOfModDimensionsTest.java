package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.LegacyStructureDataHandler;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The old structure lists the game's upgrade asks for, in a mod's dimension: the game throws, so the mixin has to answer in every world. */
class OldStructuresOfModDimensionsTest {
    @TempDir
    Path world;

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private Object answer(ResourceKey<Level> dimension) throws Exception {
        var handler = LegacyStructuresOriginalWorldMixin.class.getDeclaredMethod("legacyconnector$modDimension", ResourceKey.class,
                DimensionDataStorage.class, CallbackInfoReturnable.class);
        handler.setAccessible(true);
        var result = new CallbackInfoReturnable<LegacyStructureDataHandler>("getLegacyStructureHandler", true);
        handler.invoke(null, dimension, new DimensionDataStorage(world.toFile(), DataFixers.getDataFixer(), null), result);
        return result.getReturnValue();
    }

    private void check() throws Exception {
        ResourceKey<Level> dungeon = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("mod", "dungeon"));
        assertNotNull(answer(dungeon));
        for (ResourceKey<Level> vanilla : List.of(Level.OVERWORLD, Level.NETHER, Level.END)) assertNull(answer(vanilla));
    }

    @Test
    void forASavedWorldAModBroughtAlongAndForAWorldOfTheOriginalGame() throws Exception {
        OriginalIds.forget();
        check();
        CompoundTag block = new CompoundTag();
        block.putString("K", "\u0001mod:block");
        block.putInt("V", 500);
        ListTag names = new ListTag();
        names.add(block);
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", names);
        CompoundTag root = new CompoundTag();
        root.put("FML", fml);
        root.put("Data", new CompoundTag());
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));
        try {
            assertNotNull(OriginalIds.current());
            check();
        } finally {
            OriginalIds.forget();
        }
    }
}
