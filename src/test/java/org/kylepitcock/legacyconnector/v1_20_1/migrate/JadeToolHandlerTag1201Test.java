package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Jade 11's {@code SimpleToolHandler(name, tag, tools)} answers only for blocks in its tag (or the handler's extra blocks), as Jade 11's did; Jade 15's
 * own handler had no tag and answered for any block a tool is correct for.
 */
class JadeToolHandlerTag1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aBlockOutsideTheTagGetsNoTool() {
        var handler = new JadeCompat.TagGated(ResourceLocation.fromNamespaceAndPath("test", "pickaxe"), BlockTags.MINEABLE_WITH_PICKAXE,
                List.of(new ItemStack(Items.IRON_PICKAXE)));
        // tags are not bound here: stone is in no tag, so the handler does not apply to it
        assertFalse(handler.matchesBlock(Blocks.STONE.defaultBlockState()));
        assertSame(ItemStack.EMPTY, handler.test(Blocks.STONE.defaultBlockState(), null, null));
    }

    @Test
    void theHandlerKeepsItsTools() {
        var handler = new JadeCompat.TagGated(ResourceLocation.fromNamespaceAndPath("test", "axe"), null, List.of(new ItemStack(Items.IRON_AXE)));
        assertTrue(handler.getTools().size() == 1 && handler.getTools().get(0).is(Items.IRON_AXE));
    }
}
