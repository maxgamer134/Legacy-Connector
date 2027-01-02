package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.DynamicLoot;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * Mods of 1.14 and later learn what a broken block dropped where its loot table is asked. A block of an older mod has no loot table, it answers itself, so
 * they never heard of it. Here its finished drops pass through a loot table of their own: the listeners see the stacks as they are, and the drops stay what the
 * old mod gives, in number and kind. No loot modifier is asked for that table ({@link #TABLE}), and what a listener adds or exchanges is not used; what it
 * took away is gone, or the stack would be there twice.
 */
public final class DropsHeard {
    public static final ResourceLocation TABLE = ResourceLocation.fromNamespaceAndPath("legacyconnector", "blocks/drops_of_an_old_block");
    private static final ResourceLocation STACKS = ResourceLocation.fromNamespaceAndPath("legacyconnector", "drops");

    private static final class Table {
        static final LootTable TABLE = LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK)
                .withPool(LootPool.lootPool().add(DynamicLoot.dynamicEntry(STACKS))).build();

        static {
            TABLE.setLootTableId(DropsHeard.TABLE);
        }
    }

    /** A block a player breaks whose own code drops its items: it is gone from the world by then. */
    private record Breaking(ServerLevel level, BlockPos pos, BlockState state, BlockEntity tile, Entity breaker, ItemStack tool) {}

    /** The question at the table; a test has no loaded loot tables and answers itself. */
    static Function<LootParams, List<ItemStack>> ask = params -> Table.TABLE.getRandomItems(params);

    private static final ThreadLocal<Breaking> BREAKING = new ThreadLocal<>();
    private static final java.util.concurrent.atomic.AtomicBoolean FAILED = new java.util.concurrent.atomic.AtomicBoolean();

    /** The calls of the old games in which a block's own code puts items into the world or says what it drops, by every name they had. */
    private static final Set<String> OWN_WAYS = Set.of("breakBlock", "harvestBlock", "onBlockHarvested", "removedByPlayer", "removeBlockByPlayer", "onBlockRemoval",
            "onBlockDestroyedByPlayer", "onPlayerDestroy", "onBlockPreDestroy", "onBlockExploded", "onBlockDestroyedByExplosion", "onExplosionDestroy",
            "dropBlockAsItem", "dropBlockAsItemWithChance", "getDrops", "getBlockDropped",
            "dropStacks", "afterBreak", "onBreak", "onMetadataChange", "onDestroyedByExplosion"); // the last five are b1.7.3's

    /** Whether a block class has none of those calls, the game's old classes below {@code Block} included: when it answers that it gives nothing, as glass does, nothing fell. */
    private static final ClassValue<Boolean> DROPS_ONLY_WHAT_IT_ANSWERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                if (c.getName().startsWith("legacyconnector.") && c.getSimpleName().equals("Block")) return true;
                if (OwnMethods.declaresAny(c, method -> OWN_WAYS.contains(method.name()))) return false;
            }
            return false;
        }
    };

    private DropsHeard() {}

    /** The drops a block answered the game with, after the listeners heard them. {@code inventory}: the block holds items ({@link #told}). */
    public static List<ItemStack> heard(BlockState state, LootParams.Builder asked, List<ItemStack> drops, Object block, Predicate<BlockEntity> inventory) {
        Vec3 origin = asked.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin == null || drops.isEmpty() && (state.hasBlockEntity() || !DROPS_ONLY_WHAT_IT_ANSWERS.get(block.getClass()))) return drops;
        int[] left = told(asked.getLevel(), state, origin, asked.getOptionalParameter(LootContextParams.BLOCK_ENTITY),
                asked.getOptionalParameter(LootContextParams.THIS_ENTITY), asked.getOptionalParameter(LootContextParams.TOOL),
                asked.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS), drops, inventory);
        if (left == null) return drops;
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < left.length; i++) if (left[i] > 0) out.add(drops.get(i).copyWithCount(left[i]));
        return out;
    }

    /** Runs the code of a block that drops its items itself when a player breaks it. */
    public static void breaking(ServerLevel level, BlockPos pos, BlockState state, BlockEntity tile, Entity breaker, ItemStack tool, Runnable harvest) {
        Breaking outer = BREAKING.get();
        BREAKING.set(new Breaking(level, pos.immutable(), state, tile, breaker, tool));
        try {
            harvest.run();
        } finally {
            if (outer == null) BREAKING.remove();
            else BREAKING.set(outer);
        }
    }

    /**
     * For drops the block's own code is about to put into the world. {@code same}: whether that state is the block whose drops they are. Returns how many of
     * each stack are left, or null when nothing changed.
     */
    public static int[] dropping(ServerLevel level, BlockPos pos, Predicate<BlockState> same, List<ItemStack> drops, Predicate<BlockEntity> inventory) {
        if (!level.getServer().isSameThread() || drops.isEmpty()) return null;
        Breaking now = BREAKING.get();
        if (now != null && now.level == level && now.pos.equals(pos) && same.test(now.state)) {
            return told(level, now.state, Vec3.atCenterOf(pos), now.tile, now.breaker, now.tool, null, drops, inventory);
        }
        BlockState there = level.getBlockState(pos);
        return same.test(there) ? told(level, there, Vec3.atCenterOf(pos), level.getBlockEntity(pos), null, ItemStack.EMPTY, null, drops, inventory) : null;
    }

    /**
     * A block that gives nothing is told of only when its code has no other way to drop items ({@link #heard}): old blocks often put them into the world elsewhere.
     * One that holds items is not told of: a mod that looks for an inventory in the block entity does not find the old one there, and what was inside could be
     * lost or there twice.
     */
    private static int[] told(ServerLevel level, BlockState state, Vec3 origin, BlockEntity tile, Entity breaker, ItemStack tool, Float blast,
            List<ItemStack> drops, Predicate<BlockEntity> inventory) {
        if (!level.getServer().isSameThread() || state.hasBlockEntity() && (tile == null || inventory.test(tile))) return null;
        List<ItemStack> shown = new ArrayList<>(drops.size());
        boolean any = false;
        for (ItemStack drop : drops) {
            boolean show = !drop.isEmpty() && drop.isItemEnabled(level.enabledFeatures()); // the table leaves the others out
            shown.add(show ? drop.copy() : ItemStack.EMPTY);
            any |= show;
        }
        if (!any && !drops.isEmpty()) return null;
        try {
            var params = new LootParams.Builder(level).withParameter(LootContextParams.BLOCK_STATE, state).withParameter(LootContextParams.ORIGIN, origin)
                    .withParameter(LootContextParams.TOOL, tool == null ? ItemStack.EMPTY : tool).withOptionalParameter(LootContextParams.BLOCK_ENTITY, tile)
                    .withOptionalParameter(LootContextParams.THIS_ENTITY, breaker).withOptionalParameter(LootContextParams.EXPLOSION_RADIUS, blast)
                    .withDynamicDrop(STACKS, out -> {
                        for (ItemStack stack : together(shown)) out.accept(stack);
                    }).create(LootContextParamSets.BLOCK);
            return left(shown, drops, ask.apply(params));
        } catch (RuntimeException | LinkageError e) {
            if (!FAILED.getAndSet(true)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("A mod failed on the drops of {}", state, e);
            return null;
        }
    }

    /**
     * Equal items in one stack, as a loot table gives them: an old block answers two gems as two stacks of one. A listener that looks for the dropped items again
     * (to put the block back) finds one stack on the ground, for what fell together is put together by the game.
     */
    static List<ItemStack> together(List<ItemStack> shown) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : shown) {
            int count = stack.getCount();
            for (ItemStack before : out) {
                if (count <= 0) break;
                if (!ItemStack.isSameItemSameComponents(before, stack)) continue;
                int more = Math.min(count, before.getMaxStackSize() - before.getCount());
                if (more <= 0) continue;
                before.grow(more);
                count -= more;
            }
            if (count > 0 && !stack.isEmpty()) out.add(stack.copyWithCount(count));
        }
        return out;
    }

    /** How many of each stack the answer leaves; null when all are there, or when it holds anything that was not shown. */
    static int[] left(List<ItemStack> shown, List<ItemStack> drops, List<ItemStack> answer) {
        int[] taken = new int[shown.size()];
        for (int i = 0; i < taken.length; i++) taken[i] = shown.get(i).getCount();
        if (answer != null) for (ItemStack stack : answer) {
            int count = stack == null ? 0 : stack.getCount();
            for (int i = 0; i < taken.length && count > 0; i++) {
                if (taken[i] == 0 || !ItemStack.isSameItemSameComponents(shown.get(i), stack)) continue;
                int found = Math.min(count, taken[i]);
                taken[i] -= found;
                count -= found;
            }
            if (count > 0) return null;
        }
        boolean changed = false;
        int[] left = new int[taken.length];
        for (int i = 0; i < left.length; i++) {
            left[i] = drops.get(i).getCount() - taken[i];
            changed |= taken[i] > 0;
        }
        return changed ? left : null;
    }
}
