package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParseException;
import com.mojang.brigadier.StringReader;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ClientMisc1192;

class GameMembers1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void statTypesHaveTheirKey() {
        assertEquals("stat_type.minecraft.mined", GameMembers1201.statTypeKey(Stats.BLOCK_MINED));
    }

    @Test
    void aComponentIsReadFromTheRestOfACommand() {
        StringReader in = new StringReader("say {\"text\":\"hi\"} more");
        in.setCursor(4);
        assertEquals("hi", GameMembers1201.componentFromJson(in).getString());
        assertEquals("say {\"text\":\"hi\"} ".length(), in.getCursor());   // one past the value, as 1.17.1 to 1.20.1 left it
        StringReader bad = new StringReader("{text:1}");   // strict: a name needs its quotes
        assertThrows(JsonParseException.class, () -> GameMembers1201.componentFromJson(bad));
        assertEquals(0, bad.getCursor());
    }

    @Test
    void diggersNameTheTagTheyMine() {
        assertSame(BlockTags.MINEABLE_WITH_PICKAXE, GameMembers1201.diggerBlocks((DiggerItem) Items.IRON_PICKAXE));
        assertSame(NamedTag1171.<Block>of(BlockTags.MINEABLE_WITH_SHOVEL), Tags1171.diggerBlocks((DiggerItem) Items.WOODEN_SHOVEL));
    }

    @Test
    void onlyTheBodySlotAsksTheHorse() {
        LegacyHorseArmor1201 bare = () -> false;
        assertFalse(GameMembers1201.canUseSlot(bare, EquipmentSlot.BODY));
        assertTrue(GameMembers1201.canUseSlot(bare, EquipmentSlot.HEAD));
        assertTrue(GameMembers1201.canUseSlot((LegacyHorseArmor1201) () -> true, EquipmentSlot.BODY));
    }

    @Test
    void aLanguageAModMadeKeepsItsCode() {
        LanguageInfo one = ClientMisc1192.newLanguage("zh_tw", "", "", false), other = ClientMisc1192.newLanguage("ja_jp", "", "", false);
        assertEquals(one, other);
        assertEquals("zh_tw", ClientMisc1192.getCode(one));
        assertEquals("ja_jp", ClientMisc1192.getCode(other));
        assertEquals(java.util.Locale.of("zh", "tw"), ClientMisc1192.javaLocale(one));
    }

    /** A mod's horse whose columns are a plain number: the old screens asked for the chest first. */
    private static final class PlainNumber extends net.minecraft.world.entity.animal.equine.Donkey {
        boolean chest;

        private PlainNumber() {
            super(null, null);
        }

        @Override
        public boolean hasChest() {
            return chest;
        }

        @Override
        public int getInventoryColumns() {
            return 5;
        }
    }

    @Test
    void aHorseWithoutAChestHasNoColumns() throws ReflectiveOperationException {
        PlainNumber horse = org.kylebeep.legacyconnector.Allocated.of(PlainNumber.class);
        assertEquals(0, GameMembers1201.horseColumns(horse));
        horse.chest = true;
        assertEquals(5, GameMembers1201.horseColumns(horse));
        assertEquals(0, GameMembers1201.horseColumns(org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.animal.equine.Horse.class)));
    }

    /** RenderType's static initialiser of 1.17.1 to 1.20.1: BLOCK quads, 262144, sorted, no crumbling, no chunk layer. */
    @Test
    void translucentWithoutCrumblingIsItsOwnType() {
        for (var type : new net.minecraft.client.renderer.rendertype.RenderType[] {RemovedCoreShadersClient1201.translucentNoCrumbling(), RemovedCoreShadersClient1201.translucentNoCrumbling1165()}) {
            assertEquals(262144, type.bufferSize());
            assertEquals(com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK, type.format());
            assertFalse(type.affectsCrumbling());
            assertTrue(type.sortOnUpload());
            assertEquals(-1, type.getChunkLayerId());
        }
    }

    /** Forge 36 to 40 took any type for a fluid and a block; a block without a chunk layer was still drawn by itself. */
    @Test
    void aFluidOrBlockWithoutAChunkLayer() {
        var type = RemovedCoreShadersClient1201.translucentNoCrumbling1165();
        var fluid = net.minecraft.world.level.material.Fluids.EMPTY;
        var before = legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.TYPE_BY_FLUID.get(fluid);
        try {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.setFluidRenderLayer(fluid, type);
            org.junit.jupiter.api.Assertions.assertSame(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent(), legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.TYPE_BY_FLUID.get(fluid));
        } finally {
            if (before == null) legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.TYPE_BY_FLUID.remove(fluid);
            else legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.TYPE_BY_FLUID.put(fluid, before);
        }
        var block = net.minecraft.world.level.block.Blocks.STRUCTURE_VOID;
        var set = legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.BLOCK_RENDER_TYPES.get(block);
        try {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.setBlockRenderLayer(block, type);
            assertTrue(org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.drawnAlone(block.defaultBlockState()));
            org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.setBlockRenderLayer(block, legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout());
            assertFalse(org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.drawnAlone(block.defaultBlockState()));
        } finally {
            if (set == null) legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.BLOCK_RENDER_TYPES.remove(block);
            else legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.BLOCK_RENDER_TYPES.put(block, set);
        }
    }
}
