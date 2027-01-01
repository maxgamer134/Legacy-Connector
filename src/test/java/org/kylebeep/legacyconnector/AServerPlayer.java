package org.kylebeep.legacyconnector;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Modifier;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/** A server player without a server: made without its constructor, with what the constructor of every player gives. */
public final class AServerPlayer extends ServerPlayer implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
    private Object view;
    /** How often the game mode was set. */
    public int modeSet;

    private AServerPlayer() {
        super(null, null, null, null);
    }

    public static AServerPlayer of(Level level, GameType mode) throws ReflectiveOperationException {
        var player = Allocated.of(AServerPlayer.class);
        var from = new Source(level);
        for (Class<?> c = Player.class; c != null && c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) Allocated.copy(from, player, f);
        }
        var game = Allocated.of(ServerPlayerGameMode.class);
        Allocated.set(game, ServerPlayerGameMode.class, "gameModeForPlayer", mode);
        Allocated.set(player, ServerPlayer.class, "gameMode", game);
        return player;
    }

    /** A player of the level who is no server player: nothing is sent to him. */
    public static Player source(Level level) {
        return new Source(level);
    }

    /** How often a player made by {@link #source} was given the statistic. */
    public static int counted(Player source, net.minecraft.resources.ResourceLocation statistic) {
        return ((Source) source).statistics.getOrDefault(net.minecraft.stats.Stats.CUSTOM.get(statistic), 0);
    }

    /** The lines the player was told, null when none. */
    public java.util.List<net.minecraft.network.chat.Component> told;

    @Override
    public void sendSystemMessage(net.minecraft.network.chat.Component line) {
        if (told == null) told = new java.util.ArrayList<>(); // no constructor ran
        told.add(line);
    }

    /** How often the whole tick ran, which its connection asks for in a game. */
    public int ticked;

    @Override
    public void doTick() {
        ticked++;
    }

    /** The mode alone: the game also tells every client. */
    @Override
    public boolean setGameMode(GameType mode) {
        modeSet++;
        try {
            Allocated.set(gameMode, ServerPlayerGameMode.class, "gameModeForPlayer", mode);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return true;
    }

    @Override
    public Object legacyconnector$slot1710() {
        return view;
    }

    @Override
    public void legacyconnector$setSlot1710(Object value) {
        view = value;
    }

    private static final class Source extends Player implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;
        private final java.util.Map<net.minecraft.stats.Stat<?>, Integer> statistics = new java.util.HashMap<>();

        Source(Level level) {
            super(level, BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 4), "Somebody"));
        }

        @Override
        public void awardStat(net.minecraft.stats.Stat<?> statistic, int amount) {
            statistics.merge(statistic, amount, Integer::sum);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }
}
