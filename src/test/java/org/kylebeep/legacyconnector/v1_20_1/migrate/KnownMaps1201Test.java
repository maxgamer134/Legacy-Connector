package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.common.collect.BiMap;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;

/** Mods rebuild the game's immutable maps with entries of their own, some of which 1.21.1 has itself (Platform's copper doors ended every world). */
class KnownMaps1201Test {
    private static final String GUAVA = "com/google/common/collect/";

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static <T> T built(String type, String method, Object builder) {
        return (T) OneCall1201.forge("1.20.1", GUAVA + type + "$Builder", method, "()L" + GUAVA + type + ";", builder);
    }

    @Test
    void theGamesOwnCopperDoorsMayBeAddedAgain() {
        BiMap<Block, Block> game = WeatheringCopper.NEXT_BY_BLOCK.get();
        ImmutableBiMap.Builder<Block, Block> same = ImmutableBiMap.<Block, Block>builder().putAll(game)
                .put(Blocks.WEATHERED_COPPER_DOOR, Blocks.OXIDIZED_COPPER_DOOR).put(Blocks.STONE, Blocks.COBBLESTONE);
        ImmutableBiMap<Block, Block> all = built("ImmutableBiMap", "build", same);
        assertEquals(game.size() + 1, all.size());
        assertEquals(Blocks.OXIDIZED_COPPER_DOOR, all.get(Blocks.WEATHERED_COPPER_DOOR));
        assertEquals(Blocks.COBBLESTONE, all.get(Blocks.STONE));
        assertEquals(Blocks.WEATHERED_COPPER_DOOR, all.inverse().get(Blocks.OXIDIZED_COPPER_DOOR));
    }

    @Test
    void theModsEntryCountsWhereItDiffers() {
        ImmutableBiMap<Block, Block> pairs = built("ImmutableBiMap", "buildOrThrow", ImmutableBiMap.<Block, Block>builder()
                .put(Blocks.STONE, Blocks.DIRT).put(Blocks.SAND, Blocks.GRAVEL).put(Blocks.STONE, Blocks.GRAVEL));
        assertEquals(Map.of(Blocks.STONE, Blocks.GRAVEL), pairs);
        for (String method : List.of("build", "buildOrThrow")) {
            ImmutableMap<Block, String> map = built("ImmutableMap", method, ImmutableMap.<Block, String>builder().put(Blocks.STONE, "game").put(Blocks.STONE, "mod"));
            assertEquals(Map.of(Blocks.STONE, "mod"), map);
        }
        // the builder of a two-way map, held as a plain one
        ImmutableMap<Block, Block> held = built("ImmutableMap", "build", ImmutableBiMap.<Block, Block>builder().put(Blocks.STONE, Blocks.DIRT).put(Blocks.STONE, Blocks.DIRT));
        assertEquals(Map.of(Blocks.STONE, Blocks.DIRT), held);
    }

    @Test
    void anyOtherRepetitionIsRefusedAsItWas() {
        assertThrows(IllegalArgumentException.class, () -> built("ImmutableMap", "build", ImmutableMap.builder().put("a", 1).put("a", 2)));
        assertThrows(IllegalArgumentException.class, () -> built("ImmutableBiMap", "build", ImmutableBiMap.builder().put("a", 1).put("b", 1)));
        assertEquals(Map.of("a", 1, "b", 2), built("ImmutableMap", "build", ImmutableMap.builder().put("a", 1).put("b", 2)));
    }
}
