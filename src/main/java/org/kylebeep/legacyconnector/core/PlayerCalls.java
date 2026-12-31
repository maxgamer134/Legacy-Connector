package org.kylebeep.legacyconnector.core;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/**
 * What the game asks of a player whose object a mod made from a class of its own (a machine's fake player). The old game called these methods on that
 * object, so an override decided what a click opened; the game's code calls the modern player behind it, which hands the question over here. Each answers
 * null or false when the mod's class leaves the method alone, and then the modern player goes on by itself.
 */
public interface PlayerCalls {
    /** The game opens a window; {@code clicked} is the block position or the entity a mod's click is on, or null. */
    boolean menu(MenuProvider window, Object clicked);

    boolean horse(AbstractHorse horse);

    boolean sign(BlockPos pos, SignBlockEntity sign);

    boolean commandBlock(CommandBlockEntity block);

    Boolean spectator();

    /** Whether it may edit command blocks. */
    Boolean commandBlocks();

    /** The place of these calls in the modern player. */
    final class Asked {
        private record Question(Object player, String what) {}

        /** Being asked on this thread: an override that calls its super comes back to the modern player, which then answers itself. */
        private static final ThreadLocal<Set<Question>> ASKING = ThreadLocal.withInitial(HashSet::new);
        /** The questions whose old methods open something. */
        public static final String WINDOW = "window", HORSE = "horse", SIGN = "sign", COMMAND_BLOCK = "command block";
        private static final ThreadLocal<Object> CLICKED = new ThreadLocal<>();

        private Asked() {}

        /** Runs a mod's click on a block (its position) or an entity. */
        public static <T> T clicking(Object what, Supplier<T> click) {
            Object before = CLICKED.get();
            CLICKED.set(what);
            try {
                return click.get();
            } finally {
                if (before == null) CLICKED.remove();
                else CLICKED.set(before);
            }
        }

        /** The old player's own method opens a window: the mod's override has been called already, and called this as its super. */
        public static java.util.OptionalInt open(net.minecraft.world.entity.player.Player player, MenuProvider window) {
            return own(player, WINDOW, () -> player.openMenu(window));
        }

        /** Runs the body of the old player's own method for one of the questions here. */
        public static <T> T own(Object player, String what, Supplier<T> body) {
            Set<Question> asking = ASKING.get();
            Question q = new Question(player, what);
            boolean outer = asking.add(q);
            try {
                return body.get();
            } finally {
                if (outer) asking.remove(q);
            }
        }

        /** A crafting table or an anvil of an old class opens its window itself, also for a mod's block that extends it. */
        public record Table(BlockPos pos) {}

        /** What the click is on. A mod's block opens what it likes and calls the old player for it: its window is no question of the game's. */
        static Object clicked(net.minecraft.world.level.Level level) {
            Object on = CLICKED.get();
            if (on instanceof Table table) return table.pos();
            if (!(on instanceof BlockPos pos)) return on;
            return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getNamespace().equals("minecraft") ? pos : null;
        }

        static <T> T ask(PlayerCalls mods, Object player, String what, Function<PlayerCalls, T> question) {
            if (mods == null) return null;
            Set<Question> asking = ASKING.get();
            Question q = new Question(player, what);
            if (!asking.add(q)) return null;
            try {
                return question.apply(mods);
            } finally {
                asking.remove(q);
            }
        }
    }
}
