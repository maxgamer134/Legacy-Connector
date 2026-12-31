package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockBookshelf;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSnow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** A game block breaks whose number of drops a coremod changed, and one nobody changed: what lies there, by hand and with Fortune. */
class ChangedDrops1122Test {
    /** Bookshelves as a coremod leaves them: another plain number. */
    public static class ManyBooks extends BlockBookshelf {
        @Override
        public int quantityDropped(Random random) {
            return 5;
        }
    }

    /** Another number with Fortune, which without it asks the plain one. */
    public static class LuckyBooks extends ManyBooks {
        @Override
        public int quantityDroppedWithBonus(int fortune, Random random) {
            return quantityDropped(random) + 10 * fortune;
        }
    }

    /** Snow layers with another plain number, which 1.12.2's snow layers never ask when they break. */
    public static class ManySnowballs extends BlockSnow {
        @Override
        public int quantityDropped(Random random) {
            return 9;
        }
    }

    private static final String SILK = "minecraft:silk_touch", FORTUNE = "minecraft:fortune";
    private static BlockState shelf;
    private static EnchantmentWorld enchantments;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        assertTrue(legacyconnector.v1_12_2.net.minecraft.init.Blocks.BOOKSHELF instanceof BlockBookshelf); // the shim's blocks are there
        shelf = Blocks.BOOKSHELF.defaultBlockState();
        enchantments = new EnchantmentWorld(SILK, FORTUNE);
    }

    private static <T extends Block> T of(T block, String name) {
        block.mcc$vanilla(VanillaTable1122.block(name));
        return block;
    }

    private static ItemStack pickaxe(String enchantment, int level) {
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        if (enchantment != null) enchantments.enchant(tool, DataComponents.ENCHANTMENTS, enchantment, level);
        return tool;
    }

    /** What lies there after the game let {@code dropped} fall. */
    private static List<String> broken(BlockState state, ItemStack tool, ItemStack... dropped) throws Exception {
        var level = BlocksLevel.of(Map.of());
        Allocated.set(level, BlocksLevel.class, "registries", enchantments.access());
        List<ItemEntity> drops = new ArrayList<>();
        for (var stack : dropped) drops.add(new ItemEntity(level, 0, 64, 0, stack));
        try (var game = new RunningGame()) { // the event asks the client for its enchantments
            var event = new BlockDropsEvent(level, new BlockPos(0, 64, 0), state, null, drops, null, ItemStack.EMPTY);
            Allocated.set(event, BlockDropsEvent.class, "tool", tool); // the experience of an enchanted one asks a running server
            CoremodGetters1122.onDrops(event);
        }
        return drops.stream().map(d -> d.getItem().toString()).sorted().toList();
    }

    /** {@code body} with this block in the place of the game's bookshelf, its plain number (and with {@code bonus} the one with Fortune) changed by a coremod. */
    @SuppressWarnings("unchecked")
    private static void changed(Block block, boolean bonus, HookedPlace.Body body) throws Exception {
        var field = StatesBridge1122.class.getDeclaredField("TO_LEGACY");
        field.setAccessible(true);
        var states = (Map<BlockState, Object>) field.get(null);
        Set<Class<?>> seen = new java.util.HashSet<>(List.of(block.getClass(), BlockBookshelf.class, Block.class));
        Object before = states.put(shelf, block.getDefaultState());
        try {
            HookedPlace.Body run = () -> ChangedGetter.with(CoremodGetters1122.QUANTITY, ManyBooks.class, seen, body);
            if (bonus) ChangedGetter.with(CoremodGetters1122.QUANTITY_BONUS, LuckyBooks.class, seen, run);
            else run.run();
        } finally {
            if (before == null) states.remove(shelf);
            else states.put(shelf, before);
        }
    }

    private static ItemStack books(int count) {
        return new ItemStack(Items.BOOK, count);
    }

    @Test
    void theChangedNumberFallsByHandAndWithFortune() throws Exception {
        changed(of(new ManyBooks(), "bookshelf"), false, () -> {
            assertEquals(List.of("5 minecraft:book"), broken(shelf, ItemStack.EMPTY, books(3)));
            assertEquals(List.of("5 minecraft:book"), broken(shelf, pickaxe(FORTUNE, 3), books(3)));
            assertEquals(List.of("1 minecraft:stick", "5 minecraft:book"), broken(shelf, ItemStack.EMPTY, books(3), new ItemStack(Items.STICK)), "what others drop stays");
        });
    }

    @Test
    void theNumberWithFortuneIsAskedWithoutItToo() throws Exception {
        changed(of(new LuckyBooks(), "bookshelf"), true, () -> {
            assertEquals(List.of("5 minecraft:book"), broken(shelf, ItemStack.EMPTY, books(3)));
            assertEquals(List.of("25 minecraft:book"), broken(shelf, pickaxe(FORTUNE, 2), books(3)));
        });
    }

    @Test
    void silkTouchTakesTheShelf() throws Exception {
        changed(of(new ManyBooks(), "bookshelf"), false,
                () -> assertEquals(List.of("1 minecraft:bookshelf"), broken(shelf, pickaxe(SILK, 1), new ItemStack(Items.BOOKSHELF))));
    }

    @Test
    void aBlockNobodyChangedDropsWhatTheGameSays() throws Exception {
        changed(of(new BlockBookshelf(), "bookshelf"), false, () -> {
            assertEquals(List.of("7 minecraft:book"), broken(shelf, ItemStack.EMPTY, books(7)));
            assertEquals(List.of("7 minecraft:book"), broken(shelf, pickaxe(FORTUNE, 3), books(7)));
            assertEquals(List.of("2 minecraft:clay_ball"), broken(Blocks.CLAY.defaultBlockState(), ItemStack.EMPTY, new ItemStack(Items.CLAY_BALL, 2)));
        });
    }

    @Test
    void everyGameBlockAnswersAsWithoutTheChange() throws Exception {
        List<String> before = numbers();
        assertTrue(before.size() > 1000, "blocks: " + before.size());
        changed(of(new ManyBooks(), "bookshelf"), false, () -> assertEquals(before, numbers()));
    }

    /** Each of the game's blocks with a number in the table, given one there no block answers: with the class changed that counts its drops, the method is asked. */
    @Test
    void everyBlockWithANumberInTheTableAsksTheChangedMethod() throws Exception {
        Set<String> open = new java.util.TreeSet<>(), wrong = new java.util.TreeSet<>();
        try (var in = new java.io.BufferedReader(new java.io.InputStreamReader(
                VanillaTable1122.class.getResourceAsStream("/legacyconnector/vanilla-1122.tsv"), java.nio.charset.StandardCharsets.UTF_8))) {
            in.lines().filter(l -> l.startsWith("B\t") && l.contains("\tqty=")).forEach(l -> open.add(l.split("\t")[1].replace("minecraft:", "")));
        }
        assertTrue(open.size() > 200, "blocks in the table: " + open.size());
        for (var field : legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getFields()) {
            if (!(field.get(null) instanceof Block block) || block.mcc$vanilla == null || !open.remove(block.mcc$vanilla.name)) continue;
            var states = states(block);
            var row = block.mcc$vanilla;
            var never = new VanillaTable1122.Row(row.name);
            never.all.put("qty", "77");
            never.finish();
            block.mcc$vanilla = never;
            try {
                for (var state : states) if (block.quantityDropped(state, 0, new Random(7)) != 77) wrong.add(row.name + " unchanged");
                Class<?> counts = block.getClass().getMethod("quantityDropped", Random.class).getDeclaringClass();
                ChangedGetter.with(CoremodGetters1122.QUANTITY, counts, Set.of(block.getClass()), () -> {
                    for (var state : states) {
                        // 1.12.2's snow layers count by their height and never come to the plain number
                        int expected = block instanceof BlockSnow ? 77 : block.quantityDroppedWithBonus(0, new Random(7));
                        if (block.quantityDropped(state, 0, new Random(7)) != expected) wrong.add(row.name);
                    }
                });
            } finally {
                block.mcc$vanilla = row;
            }
        }
        assertEquals(Set.of(), open, "blocks nobody asked");
        assertEquals(Set.of(), wrong);
    }

    private static List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> states(Block block) {
        List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> out = new ArrayList<>(List.of(block.getDefaultState()));
        for (int meta = 0; meta < 16; meta++) {
            try {
                out.add(block.getStateFromMeta(meta));
            } catch (RuntimeException e) {
                // no such state
            }
        }
        return out;
    }

    private static List<String> numbers() {
        List<String> out = new ArrayList<>();
        for (var modern : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            Block block = Vanilla1122.legacyBlockOf(modern);
            if (block == null) continue;
            for (int meta = 0; meta < 16; meta++) {
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state;
                try {
                    state = block.getStateFromMeta(meta);
                } catch (RuntimeException e) {
                    continue; // no such state
                }
                for (int fortune = 0; fortune < 2; fortune++) {
                    String answer;
                    try {
                        answer = String.valueOf(block.quantityDropped(state, fortune, new Random(7)));
                    } catch (RuntimeException e) {
                        answer = e.getClass().getSimpleName();
                    }
                    out.add(modern + " " + meta + " " + fortune + " " + answer);
                }
            }
        }
        return out;
    }

    @Test
    void aBlockThatNeverAsksThePlainNumberKeepsItsOwn() throws Exception {
        var changed = of(new ManySnowballs(), "snow_layer");
        var plain = of(new BlockSnow(), "snow_layer");
        ChangedGetter.with(CoremodGetters1122.QUANTITY, ManySnowballs.class, Set.of(ManySnowballs.class, BlockSnow.class, Block.class), () -> {
            assertTrue(CoremodGetters1122.QUANTITY.of(ManySnowballs.class));
            assertFalse(CoremodGetters1122.quantityChanged(ManySnowballs.class));
            assertEquals(plain.quantityDropped(plain.getDefaultState(), 0, new Random(7)), changed.quantityDropped(changed.getDefaultState(), 0, new Random(7)));
        });
        assertSame(false, CoremodGetters1122.QUANTITY.any());
    }
}
