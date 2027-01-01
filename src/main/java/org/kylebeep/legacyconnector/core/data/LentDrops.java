package org.kylebeep.legacyconnector.core.data;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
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

    /** How many stacks may lie down for what is more than one stack in a single slot: a barrel's million would be as many entities. */
    static final int MORE = 64;

    private LentDrops() {}

    /** Null when nothing waits. */
    public static ListTag read(CompoundTag tag) {
        return tag.contains(KEY) ? tag.getList(KEY, Tag.TAG_COMPOUND) : null;
    }

    public static ListTag of(LentTile.Back back, CompoundTag away, BlockPos pos) {
        LOG.info("The tile entity {} at {} is its mod's again, with what is left in the game's block{}", away.getString("id"), pos.toShortString(),
                back.left().isEmpty() ? "" : "; " + back.left().size() + " stacks put in meanwhile are dropped there");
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
     * The block goes, and the mod is still away: the stacks that the game's tile entity never showed go the way of the others.
     *
     * @param away the mod's data, or null when none are kept
     */
    public static void broken(Level level, BlockPos pos, ListTag left, CompoundTag away, CompoundTag lent, Function<CompoundTag, ItemStack> reader) {
        List<CompoundTag> stacks = new ArrayList<>();
        if (away != null && lent != null && !lent.isEmpty()) {
            LentTile.Hidden hidden = LentTile.hidden(away, lent);
            stacks.addAll(hidden.stacks());
            if (!stacks.isEmpty()) LOG.info("The mod of the tile entity {} at {} is away and its block was broken: {} stacks the game's tile entity did not show are dropped",
                    away.getString("id"), pos.toShortString(), stacks.size());
            if (!hidden.rest().isEmpty()) LOG.warn("Only its mod could read these data of the tile entity {} at {}, whose block was broken: {}", away.getString("id"),
                    pos.toShortString(), brief(hidden.rest()));
        }
        drop(level, pos, left, reader);
        ListTag more = new ListTag();
        more.addAll(stacks);
        drop(level, pos, more, reader);
    }

    public static void drop(Level level, BlockPos pos, ListTag stacks, Function<CompoundTag, ItemStack> reader) {
        if (stacks == null) return;
        int more = MORE;
        for (Tag tag : stacks) {
            CompoundTag saved = (CompoundTag) tag, one = saved.copy();
            boolean counted = saved.contains("Count", Tag.TAG_ANY_NUMERIC);
            if (counted) one.putByte("Count", (byte) 1); // read as a byte
            ItemStack stack = ItemStack.EMPTY;
            try {
                stack = reader.apply(one);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("A kept stack cannot be read", e);
            }
            if (stack == null || stack.isEmpty()) {
                LOG.warn("Nobody here knows this stack kept at {}, it is lost: {}", pos.toShortString(), brief(saved));
                continue;
            }
            int left = counted ? saved.getInt("Count") : stack.getCount(), most = Math.max(1, stack.getMaxStackSize());
            for (boolean first = true; left > 0 && (first || more-- > 0); first = false) {
                int count = Math.min(left, most);
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack.copyWithCount(count));
                left -= count;
            }
            if (left > 0) LOG.warn("Too many to lie at {}: {} more of this stack are lost: {}", pos.toShortString(), left, brief(saved));
        }
    }

    private static String brief(CompoundTag tag) {
        String all = tag.toString();
        return all.length() > 2000 ? all.substring(0, 2000) + "..." : all;
    }
}
