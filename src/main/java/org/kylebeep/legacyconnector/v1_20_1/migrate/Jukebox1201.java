package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.AbstractList;

/** 1.20.1's {@code JukeboxBlockEntity} for the hooks of legacy mods: its fields, and the instance {@code tick} 1.21.1 made static. */
public final class Jukebox1201 {
    private Jukebox1201() {}

    /** The method the layer's mixin puts back on the jukebox (an {@code E} row). */
    public interface Ticked {
        void lc$tick(Level level, BlockPos pos, BlockState state);
    }

    /** The list {@code items}: one slot, the jukebox's disc. Writing it only changes the disc, as writing the old list did. */
    public static NonNullList<ItemStack> items(JukeboxBlockEntity jukebox) {
        return new Disc(jukebox);
    }

    /** The field {@code isPlaying}. A client's song player is not told that the disc went, the disc is. */
    public static boolean isPlaying(JukeboxBlockEntity jukebox) {
        return !jukebox.item.isEmpty() && jukebox.getSongPlayer().isPlaying();
    }

    /** The field {@code tickCount}, counted from the start of the song: only its distance from {@link #recordStartedTick} said anything. */
    public static long tickCount(JukeboxBlockEntity jukebox) {
        return jukebox.getSongPlayer().getTicksSinceSongStarted();
    }

    /** The field {@code recordStartedTick} on the count of {@link #tickCount}. */
    public static long recordStartedTick(JukeboxBlockEntity jukebox) {
        return 0;
    }

    /** The field {@code ticksSinceLastEvent}: every 20 ticks the jukebox tells the game that it plays. */
    public static int ticksSinceLastEvent(JukeboxBlockEntity jukebox) {
        return (int) (jukebox.getSongPlayer().getTicksSinceSongStarted() % net.minecraft.world.item.JukeboxSongPlayer.PLAY_EVENT_INTERVAL_TICKS);
    }

    private static final class Disc extends NonNullList<ItemStack> {
        Disc(JukeboxBlockEntity jukebox) {
            super(new AbstractList<>() {
                @Override
                public ItemStack get(int slot) {
                    java.util.Objects.checkIndex(slot, 1);
                    return jukebox.item;
                }

                @Override
                public ItemStack set(int slot, ItemStack stack) {
                    ItemStack before = get(slot);
                    jukebox.item = stack;
                    return before;
                }

                @Override
                public int size() {
                    return 1;
                }
            }, ItemStack.EMPTY);
        }
    }
}
