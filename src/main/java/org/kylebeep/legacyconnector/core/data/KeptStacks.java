package org.kylebeep.legacyconnector.core.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.kylebeep.legacyconnector.core.SavedDataFiles;

/**
 * Stacks that should lie at a place and cannot yet, saved with their level: more than {@link LentDrops#MORE} stacks of one slot (a barrel's million would be
 * as many entities), which follow as the others are picked up, and items of a mod that is not here, which wait for it.
 */
public final class KeptStacks extends SavedData {
    private static final String NAME = "legacyconnector_kept_stacks";
    private static final int AROUND = 16;
    private static final Map<ServerLevel, KeptStacks> OPEN = new WeakHashMap<>();
    private static boolean registered;
    /** Whether somebody is there to take them, and what lies there already is loaded (replaced by tests). */
    static BiPredicate<ServerLevel, BlockPos> somebody = (level, pos) -> level.isPositionEntityTicking(pos)
            && level.players().stream().anyMatch(p -> !p.isSpectator() && p.blockPosition().closerThan(pos, AROUND));

    private static final class Kept {
        final BlockPos pos;
        final String game;
        CompoundTag stack;
        /** No mod of this start knows it. */
        boolean unknown;

        Kept(BlockPos pos, String game, CompoundTag stack) {
            this.pos = pos;
            this.game = game;
            this.stack = stack;
        }
    }

    private final List<Kept> kept = new ArrayList<>();

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) OPEN.put(level, SavedDataFiles.open(level.getDataStorage(), new SavedData.Factory<>(KeptStacks::new, KeptStacks::load, null), NAME));
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) OPEN.remove(level);
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.getServer().getTickCount() % 20 == 0) follow(level);
        });
    }

    /** For tests: what is kept in a level. */
    static void open(ServerLevel level, KeptStacks stacks) {
        OPEN.put(level, stacks);
    }

    static KeptStacks of(ServerLevel level) {
        return OPEN.get(level);
    }

    /** False when this level keeps nothing. */
    static boolean add(Level level, BlockPos pos, String game, CompoundTag stack, boolean unknown) {
        KeptStacks here = level instanceof ServerLevel server ? OPEN.get(server) : null;
        if (here == null || true) return false;
        Kept one = new Kept(pos.immutable(), game, stack.copy());
        one.unknown = unknown;
        here.kept.add(one);
        here.setDirty();
        return true;
    }

    /** Lays down what has room now. */
    static void follow(ServerLevel level) {
        KeptStacks here = OPEN.get(level);
        if (here == null || here.kept.isEmpty()) return;
        for (Kept one : List.copyOf(here.kept)) {
            if (one.unknown || !somebody.test(level, one.pos)) continue;
            // they fall: all the way down counts
            AABB around = new AABB(one.pos).inflate(AROUND).setMinY(level.getMinBuildHeight());
            int room = LentDrops.MORE - level.getEntitiesOfClass(ItemEntity.class, around).size();
            if (room < LentDrops.MORE / 2) continue;
            ItemStack stack = LentDrops.one(one.stack, one.game);
            if (stack.isEmpty()) {
                one.unknown = true;
                continue;
            }
            int left = LentDrops.lie(level, one.pos, stack, LentDrops.count(one.stack, stack), room, true);
            if (left > 0) one.stack = LentTile.part(one.stack, left);
            else here.kept.remove(one);
            here.setDirty();
        }
    }

    static KeptStacks load(CompoundTag tag, HolderLookup.Provider registries) {
        KeptStacks out = new KeptStacks();
        for (Tag t : tag.getList("kept", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            out.kept.add(new Kept(BlockPos.of(one.getLong("pos")), one.getString("game"), one.getCompound("stack")));
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag all = new ListTag();
        for (Kept one : kept) {
            CompoundTag written = new CompoundTag();
            written.putLong("pos", one.pos.asLong());
            written.putString("game", one.game);
            written.put("stack", one.stack.copy());
            all.add(written);
        }
        tag.put("kept", all);
        return tag;
    }
}
