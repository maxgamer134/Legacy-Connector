package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** Mods that listen at the loot tables hear of an old block's drops, and the drops stay the old mod's. */
class DropsHeardTest {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static final Function<LootParams, List<ItemStack>> ASK = DropsHeard.ask;
    private static final Object PLAIN = new Object(); // no old block: never told of when it gives nothing
    private static RegistryAsItWas blocks;
    private final List<String> told = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @AfterAll
    static void putBack() throws Exception {
        blocks.restore();
    }

    @AfterEach
    void askAsBefore() {
        DropsHeard.ask = ASK;
    }

    private void listener(Function<List<ItemStack>, List<ItemStack>> answers) {
        DropsHeard.ask = params -> {
            List<ItemStack> shown = new ArrayList<>();
            params.addDynamicDrops(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "drops"), shown::add);
            told.add(BlockPos.containing(params.getParameter(LootContextParams.ORIGIN)).toShortString() + " " + shown);
            return answers.apply(shown);
        };
    }

    private static LootParams.Builder broken(BlocksLevel level) {
        return new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, AT.getCenter()).withParameter(LootContextParams.TOOL, ItemStack.EMPTY);
    }

    private static BlocksLevel level(BlockState state) throws Exception {
        return BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
    }

    private static final legacyconnector.v1_7_10.net.minecraft.block.material.Material IRON = legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron;

    public static class Gives1710 extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        Gives1710() {
            super(IRON);
        }

        @Override
        public ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> getDrops(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
                int meta, int fortune) {
            return new ArrayList<>(List.of(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new ItemStack(Items.DIAMOND, 3))));
        }
    }

    /** As glass answers. */
    public static class Glass1710 extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        Glass1710() {
            super(IRON);
        }

        @Override
        public int quantityDropped(java.util.Random random) {
            return 0;
        }
    }

    /** One that puts its items into the world itself. */
    public static class Scatters1710 extends Glass1710 {
        @Override
        public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block,
                int meta) {}
    }

    public static class Gives1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        Gives1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.IRON);
        }

        @Override
        public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getDrops(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, int fortune) {
            return List.of(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new ItemStack(Items.DIAMOND, 3)));
        }
    }

    public static class Glass1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        Glass1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.IRON);
        }

        @Override
        public int quantityDropped(java.util.Random random) {
            return 0;
        }
    }

    public static class Scatters1122 extends Glass1122 {
        @Override
        public void breakBlock(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {}
    }

    private static BlockState of1710(String name, legacyconnector.v1_7_10.net.minecraft.block.Block legacy) {
        legacy.setBlockName(name);
        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.register(legacy, null, name, "testdrops", new Object[0]);
        return ((Block) legacy.mcc$modern).defaultBlockState();
    }

    private static BlockState of1122(String name, legacyconnector.v1_12_2.net.minecraft.block.Block legacy) throws Exception {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("testdrops", name));
        var register = org.kylebeep.legacyconnector.v1_12_2.bridge.BlockBridge1122.class.getDeclaredMethod("register", legacyconnector.v1_12_2.net.minecraft.block.Block.class);
        register.setAccessible(true);
        register.invoke(null, legacy);
        return ((Block) legacy.mcc$modern).defaultBlockState();
    }

    @Test
    void whatItGivesIsHeardOnceAndStays() throws Exception {
        for (BlockState state : List.of(of1710("gives", new Gives1710()), of1122("gives12", new Gives1122()))) {
            told.clear();
            listener(shown -> {
                shown.add(new ItemStack(Items.DIRT)); // an addition is not used
                return shown;
            });
            assertEquals("[3 minecraft:diamond]", state.getDrops(broken(level(state))).toString());
            assertEquals(List.of(AT.toShortString() + " [3 minecraft:diamond]"), told);
        }
    }

    @Test
    void oneThatGivesNothingIsHeardOnlyWhenItHasNoOtherWay() throws Exception {
        listener(shown -> shown);
        for (BlockState state : List.of(of1710("glass", new Glass1710()), of1122("glass12", new Glass1122()))) {
            told.clear();
            assertEquals(List.of(), state.getDrops(broken(level(state))));
            assertEquals(List.of(AT.toShortString() + " []"), told);
        }
        told.clear();
        for (BlockState state : List.of(of1710("scatters", new Scatters1710()), of1122("scatters12", new Scatters1122()))) {
            assertEquals(List.of(), state.getDrops(broken(level(state))));
        }
        assertEquals(List.of(), told);
    }

    @Test
    void onlyWhatAListenerTookIsGone() {
        List<ItemStack> drops = List.of(new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.DIRT, 64));
        assertNull(DropsHeard.left(drops, drops, List.of(new ItemStack(Items.DIRT, 64), new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.DIAMOND, 2))));
        assertArrayEquals(new int[] {1, 64}, DropsHeard.left(drops, drops, List.of(new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.DIRT, 64))));
        assertArrayEquals(new int[] {0, 0}, DropsHeard.left(drops, drops, List.of()));
        assertNull(DropsHeard.left(drops, drops, List.of(new ItemStack(Items.GLASS, 3)))); // exchanged
    }

    @Test
    void equalItemsAreToldAsOneStackAndStaySingleOnes() {
        var gem = new ItemStack(Items.DIAMOND);
        var drops = List.of(gem, new ItemStack(Items.STICK), gem.copy(), ItemStack.EMPTY, new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_SWORD));
        assertEquals("[2 minecraft:diamond, 1 minecraft:stick, 1 minecraft:iron_sword, 1 minecraft:iron_sword]", DropsHeard.together(drops).toString());
        assertEquals(1, gem.getCount(), "the old block's own stacks are not touched");
        assertNull(DropsHeard.left(drops, drops, DropsHeard.together(drops)), "nothing was taken: the drops stay as they are");
        assertArrayEquals(new int[] {1, 1, 0, 0, 1, 1}, DropsHeard.left(drops, drops, List.of(new ItemStack(Items.DIAMOND), new ItemStack(Items.STICK),
                new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_SWORD))), "a listener took one of the two gems");
    }

    @Test
    void aListenerThatFailsCostsNothing() throws Exception {
        var state = Blocks.IRON_BLOCK.defaultBlockState();
        listener(shown -> {
            shown.forEach(s -> s.setCount(0));
            throw new IllegalStateException("test");
        });
        List<ItemStack> drops = List.of(new ItemStack(Items.DIAMOND, 3));
        assertSame(drops, DropsHeard.heard(state, broken(level(state)), drops, PLAIN, tile -> false));
        assertEquals("[3 minecraft:diamond]", drops.toString());
    }

    @Test
    void oneThatMayHoldItemsIsNotToldOf() throws Exception {
        listener(shown -> shown);
        var chest = Blocks.CHEST.defaultBlockState();
        DropsHeard.heard(chest, broken(level(chest)), List.of(new ItemStack(Items.CHEST)), PLAIN, tile -> false); // its tile entity is not known
        var tile = new net.minecraft.world.level.block.entity.ChestBlockEntity(AT, chest);
        DropsHeard.heard(chest, broken(level(chest)).withParameter(LootContextParams.BLOCK_ENTITY, tile), List.of(new ItemStack(Items.CHEST)), PLAIN, t -> true);
        assertEquals(List.of(), told);
    }

    /** A block whose own code drops its items is gone by then: the one being broken is meant, and no other. */
    @Test
    void theBlockBeingBrokenIsMeant() throws Exception {
        listener(shown -> List.of());
        var level = level(Blocks.AIR.defaultBlockState());
        var iron = Blocks.IRON_BLOCK.defaultBlockState();
        List<ItemStack> drops = List.of(new ItemStack(Items.IRON_BLOCK));
        assertNull(DropsHeard.dropping(level, AT, s -> s == iron, drops, tile -> false));
        DropsHeard.breaking(level, AT, iron, null, null, ItemStack.EMPTY, () -> {
            assertArrayEquals(new int[] {0}, DropsHeard.dropping(level, AT, s -> s == iron, drops, tile -> false));
            assertNull(DropsHeard.dropping(level, AT, s -> s == Blocks.GOLD_BLOCK.defaultBlockState(), drops, tile -> false));
        });
        assertNull(DropsHeard.dropping(level, AT, s -> s == iron, drops, tile -> false));
        assertEquals(1, told.size());
    }
}
