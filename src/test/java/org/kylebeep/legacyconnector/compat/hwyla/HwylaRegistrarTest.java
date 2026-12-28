package org.kylebeep.legacyconnector.compat.hwyla;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What Waila plugins of 1.13.2 to 1.16.5 mods registered answers for the blocks of their classes, in Waila's order. */
class HwylaRegistrarTest {
    private static final IPluginConfig NONE = new IPluginConfig() {
        @Override
        public java.util.Set<Identifier> getKeys(String namespace) {
            return java.util.Set.of();
        }

        @Override
        public java.util.Set<Identifier> getKeys() {
            return java.util.Set.of();
        }

        @Override
        public boolean get(Identifier key, boolean defaultValue) {
            return defaultValue;
        }
    };

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static HwylaAccessor at(Block block) {
        return new HwylaAccessor(null, null, block.defaultBlockState(), null, null, null, null, null, ItemStack.EMPTY, new CompoundTag(), null, 0);
    }

    private static IComponentProvider body(String text) {
        return new IComponentProvider() {
            @Override
            public void appendBody(List<Component> tooltip, IDataAccessor accessor, IPluginConfig config) {
                tooltip.add(Component.literal(text));
            }
        };
    }

    private static List<String> text(List<Component> lines) {
        return lines.stream().map(Component::getString).toList();
    }

    @Test
    void aProviderAnswersForItsClassOnly() {
        var reg = new HwylaRegistrar();
        reg.registerComponentProvider(body("lever"), TooltipPosition.BODY, LeverBlock.class);
        reg.registerComponentProvider(body("any"), TooltipPosition.BODY, Block.class);
        assertEquals(List.of("lever", "any"), text(reg.blockLines(TooltipPosition.BODY, null, at(Blocks.LEVER), NONE)));
        assertEquals(List.of("any"), text(reg.blockLines(TooltipPosition.BODY, null, at(Blocks.STONE), NONE)));
        assertEquals(List.of(), text(reg.blockLines(TooltipPosition.TAIL, null, at(Blocks.LEVER), NONE)));
    }

    @Test
    void theHeadStartsWithTheNameAndAProviderMayReplaceIt() {
        var reg = new HwylaRegistrar();
        reg.registerComponentProvider(new IComponentProvider() {
            @Override
            public void appendHead(List<Component> tooltip, IDataAccessor accessor, IPluginConfig config) {
                assertEquals("Lever", tooltip.get(0).getString());
                tooltip.set(0, Component.literal("Switch"));
            }
        }, TooltipPosition.HEAD, LeverBlock.class);
        assertEquals(List.of("Switch"), text(reg.blockLines(TooltipPosition.HEAD, Component.literal("Lever"), at(Blocks.LEVER), NONE)));
    }

    @Test
    void aFailingProviderLosesItsLinesOnly() {
        var reg = new HwylaRegistrar();
        reg.registerComponentProvider(new IComponentProvider() {
            @Override
            public void appendBody(List<Component> tooltip, IDataAccessor accessor, IPluginConfig config) {
                throw new IllegalStateException("test");
            }
        }, TooltipPosition.BODY, Block.class);
        reg.registerComponentProvider(body("next"), TooltipPosition.BODY, Block.class);
        assertEquals(List.of("next"), text(reg.blockLines(TooltipPosition.BODY, null, at(Blocks.STONE), NONE)));
    }

    @Test
    void theFirstItemNamedIsShown() {
        var reg = new HwylaRegistrar();
        assertFalse(reg.concerns(Blocks.STONE, null));
        reg.registerStackProvider(new IComponentProvider() {}, Block.class);
        reg.registerStackProvider(new IComponentProvider() {
            @Override
            public ItemStack getStack(IDataAccessor accessor, IPluginConfig config) {
                return new ItemStack(Items.DIRT);
            }
        }, Block.class);
        assertTrue(reg.concerns(Blocks.STONE, null));
        assertEquals(Items.DIRT, reg.blockStack(at(Blocks.STONE), NONE).getItem());
    }

    @Test
    void aTagSetAgainKeepsItsPlace() {
        var list = new TaggableList<String, String>();
        list.setTag("name", "a");
        list.add("b");
        list.setTag("name", "c");
        assertEquals(List.of("c", "b"), list);
        assertEquals("c", list.removeTag("name"));
        assertEquals(List.of("b"), list);
    }
}
