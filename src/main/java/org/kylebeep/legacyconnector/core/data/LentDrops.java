package org.kylebeep.legacyconnector.core.data;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What of a {@link LentTile} finds no place, neither in the mod's tile entity nor in the game's, lies down at the block, once. */
public final class LentDrops {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntities");
    /** Saved with the block entity until they lie there. */
    public static final String KEY = "mcc$left";

    /** How many stacks lie down at once for what is more than one stack in a single slot; {@link KeptStacks} has the others until there is room. */
    static final int MORE = 64;

    private static final Map<String, Function<CompoundTag, ItemStack>> READERS = new ConcurrentHashMap<>();

    private LentDrops() {}

    /** How the stacks that tile entities of this Minecraft version save are read. */
    public static void reader(String game, Function<CompoundTag, ItemStack> reader) {
        READERS.put(game, reader);
    }

    /** Null when nothing waits. */
    public static ListTag read(CompoundTag tag) {
        return tag.contains(KEY) ? tag.getList(KEY, Tag.TAG_COMPOUND) : null;
    }

    public static ListTag of(LentTile.Back back, CompoundTag away, BlockPos pos) {
        LOG.info("The tile entity {} at {} is its mod's again, with what is left in the game's block{}", away.getString("id"), pos.toShortString(),
                back.left().isEmpty() ? "" : "; " + back.left().size() + " stacks that have no place in it are dropped there");
        for (CompoundTag entry : back.unread()) LOG.warn("A slot of the tile entity {} at {} was used while its mod was away, and the mod had saved more with the stack in it than its item and count. Only the mod could read that: the slot is empty now, and what the game's block still had of it lies there. The mod's entry was: {}",
                away.getString("id"), pos.toShortString(), entry);
        if (back.left().isEmpty()) return null;
        ListTag out = new ListTag();
        out.addAll(back.left());
        return out;
    }

    public static void staysAway(CompoundTag away, BlockPos pos) {
        LOG.warn("The block at {} was used while the mod of its tile entity {} was away, and the two cannot be put together: it keeps the game's tile entity, and the mod's data are saved beside it",
                pos.toShortString(), away.getString("id"));
    }

    /** The chunk of {@code host} is being read: in the next tick, when it still stands there. */
    public static void soon(BlockEntity host, Runnable drop) {
        if (!(host.getLevel() instanceof ServerLevel level) || level.getServer() == null) return;
        level.getServer().tell(new TickTask(level.getServer().getTickCount(), () -> {
            if (!host.isRemoved()) drop.run();
        }));
    }

    /**
     * The block goes, and the mod's data are still beside the game's tile entity: the stacks that this one never showed go the way of the others.
     *
     * @param away the mod's data, or null when none are kept
     * @param gone whether their mod is not here
     */
    public static void broken(Level level, BlockPos pos, ListTag left, CompoundTag away, CompoundTag lent, String game, boolean gone) {
        ListTag stacks = new ListTag();
        if (away != null && lent != null && !lent.isEmpty()) {
            LentTile.Hidden hidden = LentTile.hidden(away, lent);
            stacks.addAll(hidden.stacks());
            String why = gone ? "its mod is not here" : "it was used while its mod was away";
            if (!stacks.isEmpty()) LOG.info("The block at {} was broken with the data of the tile entity {} beside it ({}): {} stacks that the game's tile entity did not show are dropped",
                    pos.toShortString(), away.getString("id"), why, stacks.size());
            if (!hidden.rest().isEmpty()) LOG.warn("The block at {} was broken with the data of the tile entity {} beside it ({}). Only the mod could read these: {}",
                    pos.toShortString(), away.getString("id"), why, hidden.rest());
        }
        drop(level, pos, left, game, false);
        drop(level, pos, stacks, game, false);
    }

    /** {@code stays}: they lie there until somebody takes them, for a place where nobody may be. */
    public static void drop(Level level, BlockPos pos, ListTag stacks, String game, boolean stays) {
        if (stacks == null) return;
        int more = MORE;
        for (Tag tag : stacks) {
            CompoundTag saved = (CompoundTag) tag;
            ItemStack one = one(saved, game);
            if (one.isEmpty()) {
                if (KeptStacks.add(level, pos, game, saved, true)) LOG.warn("Nobody here knows this stack at {}. It is saved with the world and lies down there once its mod is back: {}", pos.toShortString(), saved);
                else LOG.warn("Nobody here knows this stack at {}, it is lost: {}", pos.toShortString(), saved);
                continue;
            }
            int count = count(saved, one), left = lie(level, pos, one, count, 1 + more, stays);
            more -= Math.max(0, (count - left - 1) / Math.max(1, one.getMaxStackSize()));
            if (left <= 0) continue;
            CompoundTag rest = LentTile.part(saved, left);
            if (KeptStacks.add(level, pos, game, rest, false)) LOG.info("Too many to lie at {} at once: {} more are saved with the world and follow when these are picked up: {}", pos.toShortString(), left, saved);
            else LOG.warn("Too many to lie at {}: {} more are lost: {}", pos.toShortString(), left, saved);
        }
    }

    /** One of a saved stack; empty when nobody here knows it. */
    static ItemStack one(CompoundTag saved, String game) {
        CompoundTag one = saved.copy();
        if (saved.contains("Count", Tag.TAG_ANY_NUMERIC)) one.putByte("Count", (byte) 1); // read as a byte
        try {
            var reader = READERS.get(game);
            ItemStack stack = reader == null ? null : reader.apply(one);
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("A kept stack cannot be read", e);
            return ItemStack.EMPTY;
        }
    }

    static int count(CompoundTag saved, ItemStack one) {
        return saved.contains("Count", Tag.TAG_ANY_NUMERIC) ? saved.getInt("Count") : one.getCount();
    }

    /** Lays down {@code count} of it, in at most {@code most} stacks; how many are left over. */
    static int lie(Level level, BlockPos pos, ItemStack one, int count, int most, boolean stays) {
        for (int size = Math.max(1, one.getMaxStackSize()); count > 0 && most > 0; most--) {
            ItemStack stack = one.copyWithCount(Math.min(count, size));
            count -= stack.getCount();
            if (stays) {
                ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                item.setUnlimitedLifetime();
                level.addFreshEntity(item);
            } else {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        return count;
    }
}
