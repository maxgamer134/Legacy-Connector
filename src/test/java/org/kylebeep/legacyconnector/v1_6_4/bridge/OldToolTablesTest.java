package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Map;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** Forge's tool tables up to 1.6.4 as mods read them by name, with the game's own tools and blocks (levels from Forge's {@code initTools}). */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OldToolTablesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    static class Own extends Block {
        Own() {
            super(Material.rock);
        }
    }

    private static Map<?, ?> table(Class<?> hooks, String name) throws Exception {
        return (Map<?, ?>) ReflectionCompat.get(ReflectionCompat.getDeclaredField(hooks, name), null);
    }

    @Test
    void upTo125TheKeysAreNumbers() throws Exception {
        String before = Ids.enter("1.4.7", null);
        try {
            Class<?> hooks = legacyconnector.v1_6_4.net.minecraft.src.forge.ForgeHooks.class;
            assertEquals(Arrays.asList("pickaxe", 2), table(hooks, "toolClasses").get(Ids.itemId(Items.iron_pickaxe)));
            assertEquals(Arrays.asList("shovel", 0), table(hooks, "toolClasses").get(Ids.itemId(Items.golden_shovel)));
            Map<?, ?> levels = table(hooks, "toolHarvestLevels");
            assertEquals(0, levels.get(Arrays.asList(Ids.blockId(Blocks.stone), 0, "pickaxe")));
            assertEquals(3, levels.get(Arrays.asList(Ids.blockId(Blocks.obsidian), 5, "pickaxe")));
            assertEquals(0, levels.get(Arrays.asList(Ids.blockId(Blocks.lapis_ore), 0, "pickaxe")), "the block list came after the ores");
            assertNull(levels.get(Arrays.asList(Ids.blockId(Blocks.emerald_ore), 0, "pickaxe")), "no emerald ore then");
            assertNull(levels.get(Arrays.asList(Ids.blockId(Blocks.dirt), 0, "pickaxe")));
        } finally {
            Ids.leave(before);
        }
    }

    @Test
    void from132TheKeysAreTheObjects() throws Exception {
        Class<?> hooks = legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.class;
        assertEquals(Arrays.asList("axe", 3), table(hooks, "toolClasses").get(Items.diamond_axe));
        Map<?, ?> levels = table(hooks, "toolHarvestLevels");
        assertEquals(1, levels.get(Arrays.asList(Blocks.lapis_ore, 0, "pickaxe")));
        assertEquals(2, levels.get(Arrays.asList(Blocks.emerald_ore, 0, "pickaxe")));
        assertEquals(0, levels.get(Arrays.asList(Blocks.rail, 0, "pickaxe")));
        assertTrue(OldToolTables.PACKAGED.effective(Blocks.stone, 0, "pickaxe"));
        assertFalse(OldToolTables.PACKAGED.effective(Blocks.obsidian, 0, "pickaxe"), "Forge takes the three out again");
        assertEquals(-1, legacyconnector.v1_6_4.forward.Forward164.getBlockHarvestLevel(Blocks.stone, 0, "axe"));
        assertEquals(3, legacyconnector.v1_6_4.forward.Forward164.getBlockHarvestLevel(Blocks.obsidian, 0, "pickaxe"));
    }

    @Test
    void withoutEffectivenessTheLevelStays() {
        Own block = new Own();
        block.setHarvestLevel("pickaxe", 2);
        MinecraftForge.removeBlockEffectiveness(block, 3, "pickaxe");
        assertFalse(block.isToolEffective("pickaxe", 3));
        assertTrue(block.isToolEffective("pickaxe", 4));
        assertEquals(2, block.getHarvestLevel(3));
        assertEquals("pickaxe", block.getHarvestTool(3));
        MinecraftForge.removeBlockEffectiveness(block, "pickaxe");
        assertFalse(block.isToolEffective("pickaxe", 4));
        block.setHarvestLevel("pickaxe", 1);
        assertTrue(block.isToolEffective("pickaxe", 3), "setting a level makes the tool effective again");
    }
}
