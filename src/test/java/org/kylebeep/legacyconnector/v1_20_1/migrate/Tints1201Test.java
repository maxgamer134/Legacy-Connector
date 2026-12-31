package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StemBlock;
import net.neoforged.fml.ModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;

/** The colours a mod up to 1.20.1 gets when it asks the game for a tint: the ones 1.20.1 answered, not 1.21.1's with an alpha. */
class Tints1201Test {
    private static final String ITEMS = "net/minecraft/client/color/item/ItemColors", BLOCKS = "net/minecraft/client/color/block/BlockColors";
    private static BlockColors blocks;
    private static ItemColors items;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        // the game asks the mods for more colours at the end: there are none, and later tests find the list as it was
        var instance = ModList.class.getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        Object before = instance.get(null);
        try {
            ModList none = ModList.of(List.of(), List.of());
            var loaded = ModList.class.getDeclaredMethod("setLoadedMods", List.class);
            loaded.setAccessible(true);
            loaded.invoke(none, List.of());
            blocks = BlockColors.createDefault();
            items = ItemColors.createDefault(blocks);
        } finally {
            instance.set(null, before);
        }
    }

    private static int item(String version, ItemColors colors, net.minecraft.world.item.Item item, int tint) {
        return (int) OneCall1201.virtual(version, ITEMS, "getColor", "(Lnet/minecraft/world/item/ItemStack;I)I", colors, new ItemStack(item), tint);
    }

    private static int block(String version, net.minecraft.world.level.block.state.BlockState state, int tint) {
        return (int) OneCall1201.virtual(version, BLOCKS, "getColor", "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockAndTintGetter;"
                + "Lnet/minecraft/core/BlockPos;I)I", blocks, state, null, null, tint);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.18.2", "1.20.1"})
    void aModsOwnHandlerAnswersWhatItSaid(String version) {
        ItemColors colors = new ItemColors();
        ItemColor handler = (stack, tint) -> tint == 0 ? 0x123456 : tint == 1 ? 0x80ABCDEF : -1;
        OneCall1201.virtual(version, ITEMS, "register", "(Lnet/minecraft/client/color/item/ItemColor;[Lnet/minecraft/world/level/ItemLike;)V", colors, handler,
                new net.minecraft.world.level.ItemLike[] {Items.STICK});
        colors.register((stack, tint) -> 0xFF654321, Items.DIRT);
        assertEquals(0x123456, item(version, colors, Items.STICK, 0));
        assertEquals(0x80ABCDEF, item(version, colors, Items.STICK, 1));
        assertEquals(-1, item(version, colors, Items.STICK, 2));
        assertEquals(0xFF654321, item(version, colors, Items.DIRT, 0), "a new mod's handler said the alpha itself");
        assertEquals(-1, item(version, colors, Items.STONE, 0));
        assertEquals(0xFF123456, colors.getColor(new ItemStack(Items.STICK), 0), "the game still draws it opaque");
        assertSame(handler, ClientCompat.itemColorsByHolder(colors).get(Items.STICK.builtInRegistryHolder()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.20.1"})
    void theGamesItemTintsHaveNoAlpha(String version) {
        assertEquals(0xA06540, item(version, items, Items.LEATHER_HELMET, 0));
        assertEquals(-1, item(version, items, Items.LEATHER_HELMET, 1));
        assertEquals(0x8A8A8A, item(version, items, Items.FIREWORK_STAR, 1));
        assertEquals(items.getColor(new ItemStack(Items.CREEPER_SPAWN_EGG), 0) & 0xFFFFFF, item(version, items, Items.CREEPER_SPAWN_EGG, 0));
        assertEquals(0x48B518, item(version, items, Items.OAK_LEAVES, 0));
        assertEquals(0x71C35C, item(version, items, Items.LILY_PAD, 0));
        assertEquals(0xFF46402E, item(version, items, Items.FILLED_MAP, 1), "a map's marks had the alpha before");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.20.1"})
    void theGamesBlockTintsHaveNoAlpha(String version) {
        assertEquals(0x619961, block(version, Blocks.SPRUCE_LEAVES.defaultBlockState(), 0));
        assertEquals(0x80A755, block(version, Blocks.BIRCH_LEAVES.defaultBlockState(), 0));
        assertEquals(0x48B518, block(version, Blocks.OAK_LEAVES.defaultBlockState(), 0));
        assertEquals(0xE0C71C, block(version, Blocks.ATTACHED_MELON_STEM.defaultBlockState(), 0));
        var stem = Blocks.MELON_STEM.defaultBlockState().setValue(StemBlock.AGE, 3);
        assertEquals(3 * 32 << 16 | 255 - 3 * 8 << 8 | 3 * 4, block(version, stem, 0));
        assertEquals(-1, block(version, Blocks.STONE.defaultBlockState(), 0));
        Block grass = Blocks.SHORT_GRASS;
        assertEquals(blocks.getColor(grass.defaultBlockState(), null, null, 0), block(version, grass.defaultBlockState(), 0), "grass comes from the colour map as before");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.20.1"})
    void theLeafConstantsHaveNoAlpha(String version) {
        String owner = "net/minecraft/world/level/FoliageColor";
        assertEquals(0x619961, OneCall1201.ofStatic(version, owner, "getEvergreenColor", "()I"));
        assertEquals(0x80A755, OneCall1201.ofStatic(version, owner, "getBirchColor", "()I"));
        assertEquals(0x48B518, OneCall1201.ofStatic(version, owner, "getDefaultColor", "()I"));
        assertEquals(0x92C648, OneCall1201.ofStatic("1.20.1", owner, "getMangroveColor", "()I"));
    }
}
