package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's {@code forge:chorus_additionally_grows_on}: its blocks pass where the chorus plant asks for end stone, and nowhere else. */
class ChorusGround1201Test {
    @BeforeAll
    static void game() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theTagsBlocksPassForEndStone() {
        assertEquals("c:chorus_additionally_grows_on", ChorusGround1201.tag().location().toString());
        assertFalse(ChorusGround1201.passes(Blocks.OBSIDIAN.defaultBlockState(), Blocks.END_STONE), "no mod named it");
        var before = BuiltInRegistries.BLOCK.getTags().collect(Collectors.toMap(p -> p.getFirst(), p -> p.getSecond().stream().toList()));
        try {
            BuiltInRegistries.BLOCK.bindTags(Map.of(ChorusGround1201.tag(), List.of(BuiltInRegistries.BLOCK.wrapAsHolder(Blocks.OBSIDIAN))));
            assertTrue(ChorusGround1201.passes(Blocks.OBSIDIAN.defaultBlockState(), Blocks.END_STONE));
            assertFalse(ChorusGround1201.passes(Blocks.STONE.defaultBlockState(), Blocks.END_STONE));
            assertFalse(ChorusGround1201.passes(Blocks.OBSIDIAN.defaultBlockState(), Blocks.CHORUS_PLANT), "the questions for the plant itself stay as they are");
        } finally {
            BuiltInRegistries.BLOCK.bindTags(before);
        }
    }
}
