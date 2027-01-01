package org.kylebeep.legacyconnector.core;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The fake players legacy mods ask for: one per level and profile from {@code FakePlayerFactory.get}, one of its own for each
 * {@code new FakePlayer(world, profile)}, as in Forge (two machines of one profile have their own hands, places and windows).
 *
 * <p>Vanilla's {@code ServerPlayer} constructor places a new player near the world spawn and, in a world with a sky, searches that area for
 * a free spot, loading the chunks there and waiting for them. Legacy mods make fake players during world generation (an NPC whose farming
 * AI keeps one, spawned by a structure): there the wait blocks a generation worker on chunks that need the other workers, which may be
 * waiting for a lock the first one holds, and the server stops for good. A fake player is never seen and needs no spot, so this one stays
 * at the spawn position as given and touches no chunk.</p>
 */
public final class LegacyFakePlayers {
    private LegacyFakePlayers() {}

    /** Per level; a level's entry goes when it unloads (its fake players hold it). */
    private static final Map<ServerLevel, Map<GameProfile, FakePlayer>> PLAYERS = new HashMap<>();

    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) unload(level);
        });
    }

    /** Forgets the fake players of a level. */
    public static void unload(ServerLevel level) {
        synchronized (PLAYERS) {
            PLAYERS.remove(level);
        }
    }

    /** The fake player of {@code profile} in {@code level}, made on first use without loading a chunk. */
    public static FakePlayer get(ServerLevel level, GameProfile profile) {
        synchronized (PLAYERS) {
            // one a mod has ended (setDead) is over: whoever asks for the profile next gets another
            return PLAYERS.computeIfAbsent(level, l -> new HashMap<>()).compute(profile, (p, now) -> {
                if (now != null && !now.isRemoved()) return now;
                FakePlayer made = placing.apply(level, p);
                if (made instanceof Made ours) ours.kept = true;
                return made;
            });
        }
    }

    /** The player behind a {@code new FakePlayer(world, profile)}: another one each time, made without loading a chunk. */
    public static FakePlayer made(ServerLevel level, GameProfile profile) {
        return placing.apply(level, profile);
    }

    /** How {@link #own} makes one; a test has no server to make it in. */
    static java.util.function.BiFunction<ServerLevel, GameProfile, FakePlayer> making = Own::new;
    /** The same for {@link #get}. */
    static java.util.function.BiFunction<ServerLevel, GameProfile, FakePlayer> placing = Placed::new;

    /**
     * The player behind a server player a mod constructs itself ({@code new EntityPlayerMP(...)}), another one each time: no client belongs to it, but
     * only Forge's fake player was safe from harm, this one is hurt, dies and ticks as any.
     */
    public static FakePlayer own(ServerLevel level, GameProfile profile) {
        return making.apply(level, profile);
    }

    /** How a fake player of a mod's was made, so that the object the mod keeps can go on in another world after its own was left. */
    public record Again(GameProfile profile, boolean own, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        /** Another one like it, for the same object. */
        public FakePlayer in(ServerLevel level) {
            return own ? LegacyFakePlayers.own(level, profile) : LegacyFakePlayers.made(level, profile);
        }

        /** The level like the one that was left, on the thread of a running server; else null. */
        public ServerLevel level() {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null || !server.isRunning() || !server.isSameThread()) return null;
            var level = server.getLevel(dimension);
            return level != null ? level : server.overworld();
        }
    }

    /** What {@code modern} was made as, or null when it is no fake player of a mod's. */
    public static Again again(net.minecraft.world.entity.Entity modern) {
        return modern instanceof Made made && made == null ? new Again(made.getGameProfile(), modern instanceof Own, made.level().dimension()) : null;
    }

    /** A fake player behind the object a mod holds: what a class of the mod's own overrides is asked of that object ({@link PlayerCalls}). */
    public abstract static class Made extends FakePlayer {
        private volatile PlayerCalls calls;
        /** Whether {@link #get} keeps it for whoever asks for the profile next. */
        private volatile boolean kept;
        /**
         * The mod's object. Nothing removes such a player from the game, so a table of views would keep it and its view for ever; here both go when the
         * mod lets go of them.
         */
        public volatile Object view;

        Made(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        /** Whether the player belongs to the one object a mod made and knows it by {@link #view}; a kept one is in the table of views. */
        public final boolean single() {
            return !kept;
        }

        /** The mod's object behind this player, or null for one of no class of its own. */
        public final void calls(PlayerCalls mods) {
            calls = mods;
        }

        private <T> T ask(String what, java.util.function.Function<PlayerCalls, T> question) {
            return PlayerCalls.Asked.ask(calls, this, what, question);
        }

        private boolean told(String what, java.util.function.Function<PlayerCalls, Boolean> question) {
            return Boolean.TRUE.equals(ask(what, question));
        }

        @Override
        public java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider window,
                java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> data) {
            if (window != null && told(PlayerCalls.Asked.WINDOW, c -> c.menu(window, PlayerCalls.Asked.clicked(level())))) return java.util.OptionalInt.empty();
            return window(window, data);
        }

        /** The window, when the mod's object has not opened one itself. */
        java.util.OptionalInt window(net.minecraft.world.MenuProvider window, java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> data) {
            return super.openMenu(window, data);
        }

        @Override
        public void openHorseInventory(net.minecraft.world.entity.animal.horse.AbstractHorse horse, net.minecraft.world.Container inventory) {
            if (!told(PlayerCalls.Asked.HORSE, c -> c.horse(horse))) super.openHorseInventory(horse, inventory);
        }

        @Override
        public void openTextEdit(net.minecraft.world.level.block.entity.SignBlockEntity sign, boolean front) {
            if (!told(PlayerCalls.Asked.SIGN, c -> c.sign(sign.getBlockPos(), sign))) super.openTextEdit(sign, front);
        }

        @Override
        public void openCommandBlock(net.minecraft.world.level.block.entity.CommandBlockEntity block) {
            if (!told(PlayerCalls.Asked.COMMAND_BLOCK, c -> c.commandBlock(block))) super.openCommandBlock(block);
        }

        @Override
        public boolean isSpectator() {
            Boolean mods = ask("spectator", PlayerCalls::spectator);
            return mods != null ? mods : super.isSpectator();
        }

        @Override
        public boolean canUseGameMasterBlocks() {
            Boolean mods = ask("command blocks", PlayerCalls::commandBlocks);
            return mods != null ? mods : super.canUseGameMasterBlocks();
        }
    }

    /** A {@link FakePlayer} for what it sends and stores, a plain server player for what happens to it. */
    public static final class Own extends Made {
        private static final java.lang.invoke.MethodHandle INVULNERABLE = plain("isInvulnerableTo", boolean.class, net.minecraft.world.damagesource.DamageSource.class),
                HARM = plain("canHarmPlayer", boolean.class, net.minecraft.world.entity.player.Player.class),
                DIE = plain("die", void.class, net.minecraft.world.damagesource.DamageSource.class), TICK = plain("tick", void.class),
                OPEN = plain("openMenu", java.util.OptionalInt.class, net.minecraft.world.MenuProvider.class, java.util.function.Consumer.class);

        Own(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        /** The method of the game's class, past {@link FakePlayer}'s. */
        private static java.lang.invoke.MethodHandle plain(String name, Class<?> answer, Class<?>... asked) {
            try {
                var type = net.minecraft.server.level.ServerPlayer.class;
                return java.lang.invoke.MethodHandles.privateLookupIn(type, java.lang.invoke.MethodHandles.lookup())
                        .findSpecial(type, name, java.lang.invoke.MethodType.methodType(answer, asked), type);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        private static RuntimeException thrown(Throwable t) {
            if (t instanceof Error e) throw e;
            return t instanceof RuntimeException r ? r : new IllegalStateException(t);
        }

        @Override
        public BlockPos adjustSpawnLocation(ServerLevel level, BlockPos pos) {
            return pos;
        }

        /** Any player opened windows, whoever made it; only Forge's fake player did not. */
        @Override
        java.util.OptionalInt window(net.minecraft.world.MenuProvider window, java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> data) {
            try {
                return (java.util.OptionalInt) OPEN.invokeExact((net.minecraft.server.level.ServerPlayer) this, window, (java.util.function.Consumer) data);
            } catch (Throwable t) {
                throw thrown(t);
            }
        }

        @Override
        public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
            try {
                return (boolean) INVULNERABLE.invokeExact((net.minecraft.server.level.ServerPlayer) this, source);
            } catch (Throwable t) {
                throw thrown(t);
            }
        }

        @Override
        public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
            try {
                return (boolean) HARM.invokeExact((net.minecraft.server.level.ServerPlayer) this, other);
            } catch (Throwable t) {
                throw thrown(t);
            }
        }

        @Override
        public void die(net.minecraft.world.damagesource.DamageSource source) {
            try {
                DIE.invokeExact((net.minecraft.server.level.ServerPlayer) this, source);
            } catch (Throwable t) {
                throw thrown(t);
            }
        }

        @Override
        public void tick() {
            try {
                TICK.invokeExact((net.minecraft.server.level.ServerPlayer) this);
            } catch (Throwable t) {
                throw thrown(t);
            }
        }
    }

    /** A fake player that keeps the spawn position as given (no spot search, so no chunk loads). */
    static final class Placed extends Made {
        Placed(ServerLevel level, GameProfile profile) {
            super(level, profile);
            org.kylebeep.legacyconnector.v1_20_1.migrate.FakePlayers1201.seated(this);
        }

        @Override
        public BlockPos adjustSpawnLocation(ServerLevel level, BlockPos pos) {
            return pos;
        }
    }
}
