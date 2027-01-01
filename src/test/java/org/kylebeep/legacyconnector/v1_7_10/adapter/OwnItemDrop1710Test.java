package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/**
 * Every drop of a 1.7.10 block, by hand, with Silk Touch and in an explosion, ended in {@code dropBlockAsItem(world, x, y, z, stack)}: a mod's own decides
 * what comes of it. The game asks for a list: what the mod puts into the world itself is in that list once, and not in the world as well.
 */
class OwnItemDrop1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    /** The game's own enchantments: Silk Touch takes the experience by its effect. */
    private static BlocksLevel enchanted(BlocksLevel level) throws Exception {
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(e -> enchantments.register(e.key(), e.value(), RegistrationInfo.BUILT_IN));
        var all = new ArrayList<Registry<?>>();
        level.registryAccess().registries().forEach(r -> all.add(r.value()));
        all.add(enchantments.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        return level;
    }

    private static net.minecraft.world.item.ItemStack silk(BlocksLevel level) {
        var pick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
        pick.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        return pick;
    }

    /** Drops two apples, and a diamond for Silk Touch, unless the subclass has its say. */
    static class Crate extends Block {
        Crate() {
            super(Material.wood);
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            return new ArrayList<>(List.of(new ItemStack(Items.apple, 2)));
        }

        @Override
        public ItemStack createStackedBlock(int meta) {
            return new ItemStack(Items.diamond);
        }
    }

    /** Drops itself, filled, when it is removed: nothing here. */
    static class Barrel extends Crate {
        @Override
        public void dropBlockAsItem(World world, int x, int y, int z, ItemStack stack) {}
    }

    static class Doubled extends Crate {
        @Override
        public void dropBlockAsItem(World world, int x, int y, int z, ItemStack stack) {
            super.dropBlockAsItem(world, x, y, z, stack);
            super.dropBlockAsItem(world, x, y, z, new ItemStack(Items.stick));
        }
    }

    static class Thrown extends Crate {
        @Override
        public void dropBlockAsItem(World world, int x, int y, int z, ItemStack stack) {
            world.spawnEntityInWorld(new EntityItem(world, x + 0.5, y + 0.5, z + 0.5, stack));
        }
    }

    private enum By { HAND, SILK, BLAST }

    /** What the game drops for the break, then "|" and what else came into the world. */
    private static String drops(Block legacy, By by) throws Exception {
        BlockState state = LegacyBlockAdapter.create(legacy).block().defaultBlockState();
        var level = enchanted(BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer());
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, AT.getCenter())
                .withParameter(LootContextParams.TOOL, by == By.SILK ? silk(level) : net.minecraft.world.item.ItemStack.EMPTY);
        if (by == By.BLAST) params.withParameter(LootContextParams.EXPLOSION_RADIUS, 1.0F);
        else params.withParameter(LootContextParams.THIS_ENTITY, AServerPlayer.of(level, GameType.SURVIVAL));
        var out = new ArrayList<String>();
        for (var stack : state.getDrops(params)) out.add(stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
        return String.join(", ", out) + " | " + level.added.size();
    }

    @Test
    void anEmptyOneDropsNothing() throws Exception {
        for (By by : By.values()) assertEquals(" | 0", drops(new Barrel(), by), by.name());
    }

    @Test
    void whatItAddsIsThere() throws Exception {
        assertEquals("2 apple, 1 stick | 0", drops(new Doubled(), By.HAND));
        assertEquals("1 diamond, 1 stick | 0", drops(new Doubled(), By.SILK));
        assertEquals("2 apple, 1 stick | 0", drops(new Doubled(), By.BLAST));
    }

    @Test
    void whatItThrowsItselfIsThereOnce() throws Exception {
        assertEquals("2 apple | 0", drops(new Thrown(), By.HAND));
        assertEquals("1 diamond | 0", drops(new Thrown(), By.SILK));
        assertEquals("2 apple | 0", drops(new Thrown(), By.BLAST));
    }

    @Test
    void aBlockWithoutOneIsAsBefore() throws Exception {
        assertEquals("2 apple | 0", drops(new Crate(), By.HAND));
        assertEquals("1 diamond | 0", drops(new Crate(), By.SILK));
        assertEquals("2 apple | 0", drops(new Crate(), By.BLAST));
    }

    /** A machine that calls the block itself: nobody asks for a list, the item comes into the world. */
    @Test
    void outsideTheGamesQuestionTheItemFalls() throws Exception {
        var thrown = new Thrown();
        var level = BlocksLevel.of(Map.of(AT, LegacyBlockAdapter.create(thrown).block().defaultBlockState())).withWorldData().withServer();
        thrown.dropBlockAsItem(World.mcc$wrap(level), 3, 70, -5, 0, 0);
        assertEquals(1, level.added.size());
    }
}
