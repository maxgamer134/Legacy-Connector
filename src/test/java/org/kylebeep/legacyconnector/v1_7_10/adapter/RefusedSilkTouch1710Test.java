package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.BreakExperience;
import org.kylebeep.legacyconnector.core.SilkExperience;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/** Forge's BreakEvent: no experience with Silk Touch where canSilkHarvest says yes, else getExpDrop. */
class RefusedSilkTouch1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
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

    private static ItemStack silk(BlocksLevel level) {
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        pick.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        return pick;
    }

    static class Crystal extends Block {
        final boolean silk;

        Crystal(boolean silk) {
            super(Material.rock);
            this.silk = silk;
        }

        @Override
        public int getExpDrop(IBlockAccess world, int metadata, int fortune) {
            return 7;
        }

        @Override
        public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int metadata) {
            return silk;
        }
    }

    static class Crystal1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        final boolean silk;

        Crystal1122(boolean silk) {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
            this.silk = silk;
        }

        @Override
        public int getExpDrop(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int fortune) {
            return 7;
        }

        @Override
        public boolean canSilkHarvest(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            return silk;
        }
    }

    /** What the game gives for the break, with the layer's listeners; {@code set}: what a handler of the break event asked for before, if anything. */
    private static int given(BlockState state, Class<? extends SilkExperience> kind, boolean silk, Integer set) throws Exception {
        var level = enchanted(BlocksLevel.of(Map.of(AT, state)).withWorldData().withDrops(net.minecraft.world.level.block.Blocks.STONE, Items.STONE));
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        var bus = BusBuilder.builder().build();
        SilkExperience.register(bus, kind);
        if (set != null) BreakExperience.set(level, AT, set, player);
        // the event asks the running server for the enchantments of the tool
        try (var game = new GameEvents().running(level.getServer())) {
            var event = new BlockDropsEvent(level, AT, state, null, new ArrayList<>(), player, silk ? silk(level) : new ItemStack(Items.DIAMOND_PICKAXE));
            return bus.post(event).getDroppedExperience();
        }
    }

    private static BlockState host(Crystal1122 legacy) {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        var block = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = block;
        return block.defaultBlockState();
    }

    @Test
    void aBlockOf1710ThatRefusesSilkTouchGivesItsExperience() throws Exception {
        var refuses = LegacyBlockAdapter.create(new Crystal(false)).block().defaultBlockState();
        assertEquals(7, given(refuses, LegacyBlockAdapter.class, true, null));
        assertEquals(7, given(refuses, LegacyBlockAdapter.class, false, null));
        assertEquals(3, given(refuses, LegacyBlockAdapter.class, true, 3), "a handler of the break event has the last word");
    }

    @Test
    void oneThatTakesItGivesNone() throws Exception {
        var takes = LegacyBlockAdapter.create(new Crystal(true)).block().defaultBlockState();
        assertEquals(0, given(takes, LegacyBlockAdapter.class, true, null));
        assertEquals(7, given(takes, LegacyBlockAdapter.class, false, null));
    }

    @Test
    void aBlockOf1122DoesTheSame() throws Exception {
        assertEquals(7, given(host(new Crystal1122(false)), Legacy1122Block.class, true, null));
        assertEquals(0, given(host(new Crystal1122(true)), Legacy1122Block.class, true, null));
    }
}
