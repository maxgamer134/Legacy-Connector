package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import testmod1122.LostDefaults1122;

/** A 1.12.2 mod's own answers about its stacks, its blown-up and placed blocks and its screen's tooltips count. */
class LostDefaults1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static Legacy1122Item host(Item item, net.minecraft.world.item.Item.Properties properties) throws ReflectiveOperationException {
        var registry = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        try {
            return new Legacy1122Item(item, 0, properties);
        } finally {
            registry.restore();
        }
    }

    private static ItemStack stack(net.minecraft.world.item.Item item) {
        return new ItemStack(Holder.direct(item));
    }

    private static ItemStack worn(Item item) throws ReflectiveOperationException {
        return stack(host(item, new net.minecraft.world.item.Item.Properties().durability(100)));
    }

    private static int lifespan(ItemStack stack) throws ReflectiveOperationException {
        return stack.getItem().getEntityLifespan(stack, BlocksLevel.of(Map.of()).withWorldData());
    }

    @Test
    void theStackIsAskedForItsLimit() throws ReflectiveOperationException {
        var cell = new LostDefaults1122.Cell();
        assertTrue(new ItemCallbacks1122(cell).stackLimit);
        assertFalse(new ItemCallbacks1122(new Item()).stackLimit);
        var empty = stack(host(cell, new net.minecraft.world.item.Item.Properties()));
        assertEquals(60, empty.getMaxStackSize(), "the mod's answer, through its call of super");
        var filled = empty.copy();
        filled.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag()));
        assertEquals(1, filled.getMaxStackSize());
        assertEquals(64, stack(host(new Item(), new net.minecraft.world.item.Item.Properties())).getMaxStackSize());
    }

    private static net.minecraft.nbt.CompoundTag tag() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("fill", 1);
        return tag;
    }

    @Test
    void theStackIsAskedHowLongItLies() throws ReflectiveOperationException {
        var lasting = new LostDefaults1122.Lasting();
        assertTrue(new ItemCallbacks1122(lasting).lifespan);
        assertFalse(new ItemCallbacks1122(new Item()).lifespan);
        assertEquals(6200, lifespan(stack(host(lasting, new net.minecraft.world.item.Item.Properties()))));
        assertEquals(6000, lifespan(stack(host(new Item(), new net.minecraft.world.item.Item.Properties()))));
    }

    @Test
    void aWearKeptInATagIsTheDamage() throws ReflectiveOperationException {
        var flags = new ItemCallbacks1122(new LostDefaults1122.TagWear());
        assertTrue(flags.readDamage);
        assertTrue(flags.writeDamage);
        var none = new ItemCallbacks1122(new Item());
        assertFalse(none.readDamage);
        assertFalse(none.writeDamage);
        var stack = worn(new LostDefaults1122.TagWear());
        stack.setDamageValue(30);
        assertEquals(30, stack.getDamageValue());
        assertEquals(30, stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("wear"), "the mod wrote it into its tag");
        assertEquals(0, stack.getOrDefault(DataComponents.DAMAGE, 0));
    }

    @Test
    void theItemsReadingIsTheStacksDamageAndSuperDoesNotGoRound() throws ReflectiveOperationException {
        var stack = worn(new LostDefaults1122.PlusOne());
        stack.set(DataComponents.DAMAGE, 7);
        assertEquals(8, stack.getDamageValue());
        // the legacy view reads the stored 7 and adds its one once, not once for each side of the bridge
        assertEquals(8, Stacks1122.view(stack).getItemDamage());
        assertEquals(7, Stacks1122.storedDamage(stack));
    }

    @Test
    void theItemsOwnSettingIsAskedAndSuperStoresIt() throws ReflectiveOperationException {
        var capped = new LostDefaults1122.Capped();
        var stack = worn(capped);
        stack.setDamageValue(50);
        assertEquals(1, capped.calls);
        assertEquals(5, stack.getDamageValue());
        Stacks1122.view(stack).setItemDamage(2);
        assertEquals(2, stack.getDamageValue());

        var unwearing = worn(new LostDefaults1122.Unwearing());
        unwearing.setDamageValue(50);
        assertEquals(0, unwearing.getDamageValue());
    }

    @Test
    void aBlocksItemIsAskedAsWell() throws ReflectiveOperationException {
        var registry = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        Legacy1122BlockItem item;
        try {
            item = new Legacy1122BlockItem(new LostDefaults1122.Crate(new Block(Material.ROCK)), Blocks.STONE, new net.minecraft.world.item.Item.Properties());
        } finally {
            registry.restore();
        }
        var stack = stack(item);
        assertEquals(3, stack.getMaxStackSize());
        assertEquals(40, lifespan(stack));
    }

    private static <B extends Block> B hosted(B legacy, String name) {
        legacy.setRegistryName(new ResourceLocation("lostdefaults", name));
        legacy.mcc$modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        return legacy;
    }

    private static void blow(Block legacy) throws ReflectiveOperationException {
        var state = ((net.minecraft.world.level.block.Block) legacy.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().writable().withServer();
        var explosion = Allocated.of(net.minecraft.world.level.Explosion.class);
        Allocated.set(explosion, net.minecraft.world.level.Explosion.class, "toBlow", new it.unimi.dsi.fastutil.objects.ObjectArrayList<BlockPos>());
        ((net.minecraft.world.level.block.Block) legacy.mcc$modern).onBlockExploded(state, level, AT, explosion);
        assertTrue(level.getBlockState(AT).isAir(), "the block is gone");
    }

    @Test
    void anExplosionTellsABlockThatOnlyListensForTheDestroying() throws ReflectiveOperationException {
        var lit = hosted(new LostDefaults1122.Lit(), "lit");
        blow(lit);
        assertEquals(List.of("destroyed"), lit.told);
        var fused = hosted(new LostDefaults1122.Fused(), "fused");
        blow(fused);
        assertEquals(List.of("blown"), fused.told);
    }

    @Test
    void aBlockThatAsksNothingKeepsTheGamesOwnExplosion() throws ReflectiveOperationException {
        var plain = hosted(new Block(Material.ROCK), "plain");
        var core = Legacy1122PlainBlock.class.getDeclaredField("core");
        core.setAccessible(true);
        var custom = Legacy1122BlockCore.class.getDeclaredField("customExplosion");
        custom.setAccessible(true);
        assertFalse(custom.getBoolean(core.get(plain.mcc$modern)));
    }

    /** What the item of {@code placer} puts down when used on the top of the block under {@link #AT}. */
    private static BlockState placed(LostDefaults1122.Placer placer) throws ReflectiveOperationException {
        var registry = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        Legacy1122BlockItem item;
        try {
            item = new Legacy1122BlockItem(new ItemBlock(placer), (net.minecraft.world.level.block.Block) placer.mcc$modern, new net.minecraft.world.item.Item.Properties());
        } finally {
            registry.restore();
        }
        var level = BlocksLevel.of(Map.of(AT.below(), Blocks.STONE.defaultBlockState())).withWorldData().withServer();
        var context = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, stack(item),
                new BlockHitResult(Vec3.atBottomCenterOf(AT), Direction.UP, AT.below(), false));
        var method = Legacy1122BlockItem.class.getDeclaredMethod("getPlacementState", BlockPlaceContext.class);
        method.setAccessible(true);
        return (BlockState) method.invoke(item, context);
    }

    @Test
    void anItemMayPlaceAnotherBlocksState() throws ReflectiveOperationException {
        var other = hosted(new Block(Material.ROCK), "other");
        var placer = hosted(new LostDefaults1122.Placer(), "placer");
        placer.other = other.getDefaultState();
        var out = placed(placer);
        assertTrue(out != null && out.getBlock() == other.mcc$modern, String.valueOf(out));
    }

    @Test
    void aScreenWithItsOwnTooltipIsKnown() throws ReflectiveOperationException {
        assertTrue(Allocated.of(LostDefaults1122.LinesScreen.class).mcc$ownTooltip());
        assertTrue(Allocated.of(LostDefaults1122.DrawingScreen.class).mcc$ownTooltip());
        assertTrue(Allocated.of(LostDefaults1122.ChildScreen.class).mcc$ownTooltip());
        assertFalse(Allocated.of(LostDefaults1122.PlainScreen.class).mcc$ownTooltip());
    }
}
