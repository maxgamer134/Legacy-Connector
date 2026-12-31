package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.IShearable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.kylebeep.legacyconnector.core.WorldLocal;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;

/**
 * Forge 1.7.10's {@code ItemShears.onBlockStartBreak}: a block that is {@link IShearable} gives what it says when shears break it. The block was asked
 * while it still stood (leaves and grass read their kind from the world, which is air once the drops are made), and its ordinary drops came as well.
 */
public final class Shears1710 {
    private record Sheared(Level level, BlockPos pos, BlockState state, List<net.minecraft.world.item.ItemStack> drops) {}

    /** What the block being broken on this thread gives; the game makes its drops within the same break. */
    private static final WorldLocal<Sheared> PENDING = new WorldLocal<>();

    /** The block a player's break is asking the held item about; {@link #beforeBreak} shears that one. */
    private static final ThreadLocal<Broken> BREAKING = new ThreadLocal<>();

    private record Broken(Level level, BlockPos pos) {}

    /** The broken block the game's own {@code ItemShears.onBlockStartBreak} was asked about. */
    private static final WorldLocal<Broken> ASKED = new WorldLocal<>();

    /** Whether a class of shears has its own {@code onBlockStartBreak}: those shear the block only when it calls the game's. */
    private static final ClassValue<Boolean> OWN_START = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "onBlockStartBreak", ItemStack.class, int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class) != legacyconnector.v1_7_10.net.minecraft.item.ItemShears.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /** The held shears hand the block being broken on to the game's: {@link #beforeBreak} shears it. */
    public static void asked() {
        ASKED.set(BREAKING.get());
    }

    /** Whether the held item leaves the shearing to the game's shears. */
    private static boolean leavesIt(net.minecraft.world.item.ItemStack held, Level level, BlockPos pos) {
        Broken asked = ASKED.get();
        ASKED.remove();
        if (!(held.getItem() instanceof LegacyItemHolder h) || !(h.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemShears shears)
                || !OWN_START.get(shears.getClass())) return true;
        return asked != null && asked.level == level && asked.pos.equals(pos);
    }

    private Shears1710() {}

    /** Runs the held item's {@code onBlockStartBreak} for a block a player breaks. */
    static boolean asking(net.minecraft.world.level.LevelAccessor level, BlockPos pos, java.util.function.BooleanSupplier item) {
        ASKED.remove();
        Broken outer = BREAKING.get();
        BREAKING.set(level instanceof Level l ? new Broken(l, pos.immutable()) : null);
        boolean awaitingBreak = false;
        try {
            boolean cancelled = item.getAsBoolean();
            awaitingBreak = !cancelled;
            return cancelled;
        } finally {
            if (!awaitingBreak) ASKED.remove();
            if (outer == null) BREAKING.remove();
            else BREAKING.set(outer);
        }
    }

    /** Whether the block is the one a player is breaking, which the layer shears itself. */
    public static boolean breaking(World world, int x, int y, int z) {
        Broken b = BREAKING.get();
        return b != null && b.level == world.mcc$fullLevel() && b.pos.equals(new BlockPos(x, y, z));
    }

    /** Drops what a block gave to shears where it stands. */
    public static void drop(World world, int x, int y, int z, List<ItemStack> sheared) {
        if (sheared == null || !(world.mcc$fullLevel() instanceof Level level)) return;
        for (ItemStack s : sheared) {
            var modern = s == null ? net.minecraft.world.item.ItemStack.EMPTY : s.mcc$modern();
            if (!modern.isEmpty()) world.mcc$level().addFreshEntity(dropped(level, new BlockPos(x, y, z), modern));
        }
    }

    static void beforeBreak(BlockEvent.BreakEvent e) {
        long started = PENDING.generation();
        // a mod that asks whether a player may break a block (ForgeHooks.onBlockBreakEvent) only had the event posted; the shears were asked by tryHarvestBlock
        if (legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$inLegacyBreak()) return;
        PENDING.remove();
        if (e.isCanceled() || e.getPlayer() == null || !(e.getLevel() instanceof Level level) || level.isClientSide()) return;
        var held = e.getPlayer().getMainHandItem();
        if (!asks(held, e.getState()) || !(BlockBridge.legacyBlock(e.getState()) instanceof IShearable shearable)) return;
        BlockPos p = e.getPos().immutable();
        if (!leavesIt(held, level, p)) return;
        try {
            var world = World.mcc$wrap(level);
            ItemStack tool = ItemStack.mcc$wrap(held);
            if (!shearable.isShearable(tool, world, p.getX(), p.getY(), p.getZ())) return;
            var sheared = shearable.onSheared(tool, world, p.getX(), p.getY(), p.getZ(), EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, tool));
            List<net.minecraft.world.item.ItemStack> drops = new ArrayList<>();
            if (sheared != null) {
                for (ItemStack s : sheared) {
                    var modern = s == null ? net.minecraft.world.item.ItemStack.EMPTY : s.mcc$modern();
                    if (!modern.isEmpty()) drops.add(modern);
                }
            }
            if (!e.getPlayer().isCreative() && e.getState().canHarvestBlock(level, p, e.getPlayer())) {
                PENDING.setIfCurrent(started, new Sheared(level, p, e.getState(), drops));
                return;
            }
            // no drops these could join: Forge 1.7.10 asked neither for the game mode (1.12.2 does) nor whether the shears harvest the block
            for (var stack : drops) level.addFreshEntity(dropped(level, p, stack));
        } catch (RuntimeException | LinkageError ex) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Shears").warn("Shearing {} failed: {}", e.getState(), ex.toString());
        }
    }

    static void addDrops(BlockDropsEvent e) {
        Sheared s = PENDING.get();
        if (s == null || s.level != e.getLevel() || !s.pos.equals(e.getPos()) || s.state.getBlock() != e.getState().getBlock()) return;
        PENDING.remove();
        for (var stack : s.drops) e.getDrops().add(dropped(s.level, s.pos, stack));
    }

    /** Somewhere in the block, and not to be picked up at once. */
    private static ItemEntity dropped(Level level, BlockPos p, net.minecraft.world.item.ItemStack stack) {
        var random = java.util.concurrent.ThreadLocalRandom.current(); // a generator shears too, on a thread the level's own random refuses
        var item = org.kylebeep.legacyconnector.core.worldgen.GenerationSafe.itemEntity(level, p.getX() + random.nextFloat() * 0.7F + 0.15D, p.getY() + random.nextFloat() * 0.7F + 0.15D,
                p.getZ() + random.nextFloat() * 0.7F + 0.15D, stack);
        item.setDefaultPickUpDelay();
        return item;
    }

    /** Whether the tool is shears; a block of the game is left to its loot table when that knows the tool as shears. */
    static boolean asks(net.minecraft.world.item.ItemStack tool, BlockState state) {
        return isShears(tool) && (state.getBlock() instanceof LegacyBlockAdapter || !tool.canPerformAction(ItemAbilities.SHEARS_DIG));
    }

    /** Vanilla shears, or a legacy item that is (extends) the shim's ItemShears or declares the "shears" tool class. */
    private static boolean isShears(net.minecraft.world.item.ItemStack stack) {
        var item = stack.getItem();
        if (item instanceof net.minecraft.world.item.ShearsItem) return true;
        if (!(item instanceof LegacyItemHolder h) || !(h.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item legacy)) return false;
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemShears) return true;
        try {
            var classes = legacy.getToolClasses(ItemStack.mcc$wrap(stack));
            return classes != null && classes.contains("shears");
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
