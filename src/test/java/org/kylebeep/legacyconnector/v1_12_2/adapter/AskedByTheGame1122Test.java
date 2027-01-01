package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.MinedOnClient;
import org.kylebeep.legacyconnector.core.RayPassed;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SneakBypass1122;
import testmod1122.Asked1122;
import testmod1122.OwnRegistry1122.Spell;

/** What the mixins ask for the game's code: rays, faces, clicks, broken blocks and shields of 1.12.2 mods. */
class AskedByTheGame1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static RegistryAsItWas items;
    private static RegistryAsItWas blocks;
    private static Asked1122.Breaker breaker;
    private static Legacy1122Item breakerItem;

    @BeforeAll
    static void open() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
        breaker = new Asked1122.Breaker();
        breakerItem = new Legacy1122Item(breaker, 0, new net.minecraft.world.item.Item.Properties());
        variants().put(breaker, Map.of(0, breakerItem));
    }

    @SuppressWarnings("unchecked")
    private static Map<Item, Map<Integer, net.minecraft.world.item.Item>> variants() throws Exception {
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        return (Map<Item, Map<Integer, net.minecraft.world.item.Item>>) field.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
        if (blocks != null) blocks.restore();
        if (breaker != null) variants().remove(breaker);
    }

    @BeforeEach
    void nothingAsked() {
        breaker.asked.clear();
        breaker.bypass = false;
    }

    private static BlockState host(Block legacy) {
        var block = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = block;
        return block.defaultBlockState();
    }

    @Test
    void aRayAsksTheBlock() {
        var ghost = host(new Asked1122.Ghost());
        assertTrue(RayPassed.passed(ghost, false));
        assertFalse(RayPassed.passed(ghost, true));
        assertFalse(RayPassed.passed(host(new Asked1122.Plain()), false));
        assertFalse(RayPassed.passed(Blocks.STONE.defaultBlockState(), false));
    }

    private record Region(Map<BlockPos, BlockState> blocks) implements net.minecraft.world.level.BlockGetter {
        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    /** BlockLiquid.shouldSideBeRendered: a fluid's sides and bottom ask the neighbour, its top does not. */
    @Test
    void theNeighbourSaysWhichFacesOfAFluidItHides() throws Exception {
        var hider = new Asked1122.Hider();
        var hiding = host(hider);
        var plain = host(new Asked1122.Plain());
        var level = BlocksLevel.of(Map.of(AT, Blocks.WATER.defaultBlockState(), AT.east(), hiding, AT.above(), hiding, AT.below(), hiding, AT.west(), plain));
        assertEquals(false, SidesAsked1122.hidesFluid(level, AT, Direction.EAST, hiding));
        assertEquals(List.of("4 70 -5 WEST"), hider.asked, "at its own place, for the side that touches");
        hider.hides = true;
        assertEquals(true, SidesAsked1122.hidesFluid(level, AT, Direction.EAST, hiding));
        assertEquals(true, SidesAsked1122.hidesFluid(level, AT, Direction.DOWN, hiding));
        assertNull(SidesAsked1122.hidesFluid(level, AT, Direction.UP, hiding));
        assertNull(SidesAsked1122.hidesFluid(level, AT, Direction.WEST, plain), "a neighbour without a rule of its own");
        assertNull(SidesAsked1122.hidesFluid(level, AT, Direction.WEST, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void theNeighbourSaysWhichFacesItHides() throws Exception {
        var hider = new Asked1122.Hider();
        var hiding = host(hider);
        var plain = host(new Asked1122.Plain());
        BlockPos east = AT.east(), above = AT.above();
        var level = BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState(), east, hiding, above, hiding, AT.west(), plain));
        var stone = Blocks.STONE.defaultBlockState();
        assertEquals(true, SidesAsked1122.drawn(stone, level, AT, Direction.EAST, east));
        assertEquals(List.of("4 70 -5 WEST"), hider.asked, "at its own place, for the side that touches");
        hider.hides = true;
        assertEquals(false, SidesAsked1122.drawn(stone, level, AT, Direction.EAST, east));
        assertNull(SidesAsked1122.drawn(stone, level, AT, Direction.WEST, AT.west()), "a neighbour without a rule of its own");
        var slab = Blocks.STONE_SLAB.defaultBlockState();
        assertEquals(true, SidesAsked1122.drawn(slab, level, AT, Direction.UP, above), "the top of a lower slab");
        assertEquals(false, SidesAsked1122.drawn(slab, level, AT, Direction.EAST, east));
        // a hosted block's own shouldSideBeRendered asks the neighbour itself; chunks are drawn from a region, not from the level
        var region = new Region(Map.of(AT, plain, east, hiding));
        assertEquals(false, SidesAsked1122.drawn(plain, region, AT, Direction.EAST, east));
        hider.hides = false;
        assertEquals(true, SidesAsked1122.drawn(plain, region, AT, Direction.EAST, east));
    }

    @Test
    void theClientTellsTheItemBeforeTheBlockGoes() throws Exception {
        var level = BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(breakerItem));
        var stone = Blocks.STONE.defaultBlockState();
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, player, true, level, AT, stone);
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, player, false, level, AT, stone);
        assertEquals(List.of(), breaker.asked, "not in creative mode, and not after the removal");
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, player, false, level, AT, stone);
        assertEquals(List.of("destroyed"), breaker.asked);
        assertTrue(player.getMainHandItem().isEmpty(), "used up");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.STICK));
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, player, false, level, AT, stone);
        assertEquals(1, player.getMainHandItem().getCount());
    }

    @Test
    void aClickWithoutSneakingAsksTheHeldItems() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(breakerItem));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(breakerItem));
        SneakBypass1122.ask(player, level, AT);
        assertEquals(List.of("sneak"), breaker.asked, "the other hand only when the first says yes");
        breaker.bypass = true;
        SneakBypass1122.ask(player, level, AT);
        assertEquals(List.of("sneak", "sneak", "sneak"), breaker.asked);
        player.setShiftKeyDown(true);
        SneakBypass1122.ask(player, level, AT);
        assertEquals(3, breaker.asked.size(), "the game asks a sneaking player's items itself");
    }

    @Test
    void aShieldLooksAtTheDamagesOwnPlace() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withDamage();
        var elsewhere = new Vec3(9, 9, 9);
        assertEquals(new Vec3(1, 2, 3), DamageSource.mcc$shieldLocation(new Asked1122.Beam(new Vec3d(1, 2, 3)).mcc$modern(level), elsewhere));
        assertNull(DamageSource.mcc$shieldLocation(new Asked1122.Beam(null).mcc$modern(level), elsewhere));
        assertSame(elsewhere, DamageSource.mcc$shieldLocation(new DamageSource("beam").mcc$modern(level), elsewhere));
        assertSame(elsewhere, DamageSource.mcc$shieldLocation(level.damageSources().cactus(), elsewhere));
    }

    /** ForgeRegistry.validateContent: every entry goes to the validate callbacks once the mods have loaded. */
    @Test
    void aRegistrysChecksSeeEveryEntry() {
        List<String> seen = new ArrayList<>();
        IForgeRegistry.ValidateCallback<Spell> check = (owner, stage, id, key, obj) -> {
            seen.add(key + " " + (owner.getValue(key) == obj));
            if (key.getPath().equals("checked_b")) throw new IllegalStateException("on purpose");
        };
        var reg = new RegistryBuilder<Spell>().setName(new ResourceLocation("testmod:checked")).setType(Spell.class).addCallback((Object) check).create();
        reg.register(new Spell().setRegistryName(new ResourceLocation("testmod:checked_a")));
        assertEquals(List.of(), seen);
        Registries1122.validateCustom();
        assertEquals(List.of("testmod:checked_a true"), seen);
        reg.register(new Spell().setRegistryName(new ResourceLocation("testmod:checked_b")));
        Registries1122.validateCustom(); // the error is told, the game goes on
        assertEquals(3, seen.size());
    }
}
