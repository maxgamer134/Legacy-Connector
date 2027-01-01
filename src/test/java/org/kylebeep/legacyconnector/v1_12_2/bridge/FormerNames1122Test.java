package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.SwappedNames;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** Names that earlier builds saved for 1.12.2 mods and that nothing is registered under now: deepslate forms, and blocks the game's own run today. */
class FormerNames1122Test {
    static {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private RegistryAsItWas blocks, items;

    @BeforeEach
    void open() throws Exception {
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        items.restore();
        blocks.restore();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("formernames1122", path);
    }

    private static Block block(String path) {
        return Registry.register(BuiltInRegistries.BLOCK, id(path), new Block(BlockBehaviour.Properties.of()));
    }

    private static Item item(String path) {
        return Registry.register(BuiltInRegistries.ITEM, id(path), new Item(new Item.Properties()));
    }

    private static CompoundTag saved(ResourceLocation name, int meta) {
        CompoundTag tag = new CompoundTag(), properties = new CompoundTag();
        tag.putString("Name", name.toString());
        properties.putString("meta", Integer.toString(meta));
        tag.put("Properties", properties);
        return tag;
    }

    @Test
    void theFormsOfABlockThatHasNoneNowAreTheBlock() {
        Block ore = block("ore"), second = block("ore_2");
        Item first = item("ore"), other = item("ore_2");
        var parts = List.of(new SubtypeBlocks1122.Part(ore, Set.of(0), Set.of(0)), new SubtypeBlocks1122.Part(second, Set.of(2), Set.of(2)));

        assertEquals(4, TwinOres1122.formerTwins(ore, parts, List.of(first, other)));

        assertSame(ore, BuiltInRegistries.BLOCK.get(id("ore_deepslate")));
        assertSame(second, BuiltInRegistries.BLOCK.get(id("ore_2_deepslate")));
        assertSame(first, BuiltInRegistries.ITEM.get(id("ore_deepslate")));
        assertSame(other, BuiltInRegistries.ITEM.get(id("ore_2_deepslate")));
    }

    @Test
    void aBlockTheGamesOwnRunsNowWasABlockOfTheMod() {
        VanillaSwap1122.formerly("formernames1122", "portal", Blocks.NETHER_PORTAL);
        VanillaSwap1122.formerly("formernames1122", "slime", Blocks.SLIME_BLOCK);
        VanillaSwap1122.formerNames();

        assertSame(Blocks.NETHER_PORTAL, BuiltInRegistries.BLOCK.get(id("portal")), "the world is not told that it is gone");
        assertEquals(Direction.Axis.X, SwappedNames.now(saved(id("portal"), 1)).getValue(NetherPortalBlock.AXIS));
        assertEquals(Direction.Axis.Z, SwappedNames.now(saved(id("portal"), 2)).getValue(NetherPortalBlock.AXIS));
        assertSame(Blocks.SLIME_BLOCK, SwappedNames.now(saved(id("slime"), 0)).getBlock());
        assertSame(Items.SLIME_BLOCK, BuiltInRegistries.ITEM.get(id("slime")));
    }

    @Test
    void anotherBlockOfThatNameKeepsIt() {
        VanillaSwap1122.formerly("formernames1122", "furnace", Blocks.FURNACE);
        Block own = block("furnace"); // registered after the one that took the game's name
        Item ownItem = item("furnace");
        VanillaSwap1122.formerNames();

        assertSame(own, BuiltInRegistries.BLOCK.get(id("furnace")));
        assertSame(ownItem, BuiltInRegistries.ITEM.get(id("furnace")));
        assertNull(SwappedNames.now(saved(id("furnace"), 3)));
    }
}
