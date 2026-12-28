package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveFields1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round7Compat;

/**
 * A 1.16 mod that widens the game's cave carver by reflection ({@code ObfuscationReflectionHelper.getPrivateValue(WorldCarver.class, WorldCarver.CAVE,
 * "field_222718_j")}, the SRG name the loader turns into {@code replaceableBlocks}; or {@code findField} then {@code get}/{@code set}): the read sees
 * 1.16's own replaceable blocks, never an empty set, and a write adds its blocks to the overworld carver replaceables, so the game's caves still carve
 * stone (a set written back with only the mod's stone must not narrow them).
 */
class CarverReplaceablesReflection1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static Set<Block> added() throws Exception {
        var f = Carvers1165.class.getDeclaredField("ADDED");
        f.setAccessible(true);
        Set<Block> s = ((Map<Identifier, Set<Block>>) f.get(null)).get(BlockTags.OVERWORLD_CARVER_REPLACEABLES.location());
        return s == null ? new HashSet<>() : s;
    }

    @Test
    @SuppressWarnings("unchecked")
    void readSeesDefaultsAndWriteAddsToTheTag() throws Exception {
        // a read by name, both ways a 1.16 mod reads a field
        Set<Block> read = (Set<Block>) ReflectiveFields1201.getPrivateValue(WorldCarver.class, WorldCarver.CAVE, "replaceableBlocks");
        assertNotNull(read);
        assertTrue(read.contains(Blocks.STONE) && read.contains(Blocks.DIRT) && read.contains(Blocks.ANDESITE), "1.16's defaults: " + read);
        java.lang.reflect.Field field = Round7Compat.findField(WorldCarver.class, "replaceableBlocks");
        Set<Block> viaField = (Set<Block>) legacyconnector.v1_20_1.Early1201.fieldGet(field, WorldCarver.CAVE);
        assertTrue(viaField.contains(Blocks.STONE), "findField + get: " + viaField);
        Set<Block> original = new HashSet<>(read);
        try {
            writes(read, field);
        } finally {
            // the game carver's set and the tag additions are shared state: other tests read them as 1.16's
            Carvers1165.setReplaceableBlocks(WorldCarver.CAVE, original);
            added().removeAll(Set.of(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN));
        }
    }

    private static void writes(Set<Block> read, java.lang.reflect.Field field) throws Exception {

        // the usual widening: the set read, plus the mod's stone, written back
        Set<Block> widened = new HashSet<>(read);
        widened.add(Blocks.OBSIDIAN);
        Round7Compat.setPrivateValue(WorldCarver.class, WorldCarver.CAVE, widened, "replaceableBlocks");
        assertTrue(added().contains(Blocks.OBSIDIAN), "the mod's block goes into the carver replaceables tag");
        assertFalse(added().contains(Blocks.STONE), "1.16's own blocks are already carvable and are not added again");

        // a set with the mod's stone only, written by findField + set: it adds, it does not narrow the game's caves
        legacyconnector.v1_20_1.Early1201.fieldSet(field, WorldCarver.CAVE, Set.of(Blocks.CRYING_OBSIDIAN));
        assertTrue(added().contains(Blocks.CRYING_OBSIDIAN));
        assertTrue(added().contains(Blocks.OBSIDIAN), "an earlier addition stays");
        assertEquals(Set.of(Blocks.CRYING_OBSIDIAN), ReflectiveFields1201.getPrivateValue(WorldCarver.class, WorldCarver.CAVE, "replaceableBlocks"),
                "the mod reads back what it wrote, as 1.16's field did");
    }
}
