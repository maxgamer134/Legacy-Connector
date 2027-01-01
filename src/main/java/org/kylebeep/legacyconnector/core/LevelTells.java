package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

/**
 * Tells old mods of what a level lets be heard and seen: sounds, effects, the cracks of a block. 1.7.10 and 1.12.2 told their world listeners of all of it,
 * whoever caused it, and asked {@code PlaySoundAtEntityEvent} first ({@link EntitySounds}); a sound that was refused reached no listener. Blocks:
 * {@link BlockChangeTells}.
 */
public final class LevelTells {
    private LevelTells() {}

    /** One version's way to its listeners. */
    public interface Teller {
        /** {@code name}: what the old mod that plays it calls the sound, or null. */
        void sound(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent sound, String name);

        void effect(Level level, Player except, int type, BlockPos pos, int data);

        /** An effect every player hears. */
        void broadcast(Level level, int type, BlockPos pos, int data);

        void cracks(Level level, int breaker, BlockPos pos, int progress);

        /** Whether the listeners of a client's level are told of a sound the server sent; 1.7.10 played it past them. */
        default boolean hearsServersSounds() {
            return true;
        }
    }

    /** Empty until a mod adds its first listener. */
    private static volatile Teller[] tellers = {};

    /** The versions whose listeners were told already of what this thread does. */
    private static final ThreadLocal<ArrayList<Teller>> TOLD = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<Call> CALL = new ThreadLocal<>();
    /** Set while the client plays a sound the server sent, until its level begins with it. */
    private static final ThreadLocal<Boolean> SENT = new ThreadLocal<>();

    /** Somebody plays one sound: what the level is not told about it. */
    private static final class Call {
        final String name;
        boolean reached;

        Call(String name) {
            this.name = name;
        }
    }

    /** A version has a listener from now on; {@code teller} is the same object each time. */
    public static synchronized void listen(Teller teller) {
        if (Arrays.asList(tellers).contains(teller)) return;
        Teller[] more = Arrays.copyOf(tellers, tellers.length + 1);
        more[tellers.length] = teller;
        tellers = more;
    }

    /** Whether anybody would hear of a sound: asked for every one, so it only looks. */
    public static boolean heard() {
        return tellers.length > 0;
    }

    /** Plays a sound with what is known of it. False when it did not come through a level's {@code playSeededSound}: the caller tells its listeners itself. */
    public static boolean playing(String name, Runnable play) {
        if (!heard()) {
            play.run();
            return true;
        }
        Call before = CALL.get(), call = new Call(name);
        CALL.set(call);
        try {
            play.run();
        } finally {
            if (before == null) CALL.remove();
            else CALL.set(before);
        }
        return call.reached;
    }

    /** The client plays a sound because the server sent it. */
    public static void sent(Runnable play) {
        if (!heard()) {
            play.run();
            return;
        }
        SENT.set(Boolean.TRUE);
        try {
            play.run();
        } finally {
            SENT.remove();
        }
    }

    /** Whether the sound a client's level begins with is the one the server sent. Asked once, before any mod is: what a mod plays meanwhile is its own. */
    public static boolean takeSent() {
        if (!heard() || SENT.get() == null) return false;
        SENT.remove();
        return true;
    }

    /** A level is about to play a sound at a place and has asked today's event: the old mods are asked and then told. */
    public static PlayLevelSoundEvent.AtPosition place(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent.AtPosition sound) {
        return place(level, except, x, y, z, sound, false);
    }

    /** {@code sent}: what {@link #takeSent} said of it. */
    public static PlayLevelSoundEvent.AtPosition place(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent.AtPosition sound, boolean sent) {
        var before = sound.getSound();
        EntitySounds.ask(sound, except);
        return sound(level, except, x, y, z, sound, sound.getSound() == before, sent);
    }

    /** As {@link #place} for a sound that follows an entity; its event has asked the old mods already. */
    public static PlayLevelSoundEvent.AtEntity entity(Level level, Player except, Entity at, PlayLevelSoundEvent.AtEntity sound) {
        return entity(level, except, at, sound, false);
    }

    /** {@code sent}: what {@link #takeSent} said of it. */
    public static PlayLevelSoundEvent.AtEntity entity(Level level, Player except, Entity at, PlayLevelSoundEvent.AtEntity sound, boolean sent) {
        return sound(level, except, at.getX(), at.getY(), at.getZ(), sound, true, sent);
    }

    /** {@code same}: no old mod replaced the sound, so the name the caller gave it still holds. */
    private static <E extends PlayLevelSoundEvent> E sound(Level level, Player except, double x, double y, double z, E sound, boolean same, boolean sent) {
        if (!heard() || !onItsThread(level)) return sound;
        String name = null;
        Call call = CALL.get();
        if (call != null && !call.reached) { // the first one is the caller's; what a listener plays meanwhile is another
            call.reached = true;
            if (same) name = call.name;
        }
        if (sound.isCanceled() || sound.getSound() == null) return sound;
        String called = name;
        EntitySounds.aside(() -> { // what a listener plays is not the entity's
            for (Teller teller : tellers) {
                if (!TOLD.get().contains(teller) && (!sent || teller.hearsServersSounds())) teller.sound(level, except, x, y, z, sound, called);
            }
        });
        return sound;
    }

    public static void effect(Level level, Player except, int type, BlockPos pos, int data) {
        if (tellers.length == 0 || !onItsThread(level)) return;
        for (Teller teller : tellers) if (!TOLD.get().contains(teller)) teller.effect(level, except, type, pos, data);
    }

    public static void broadcast(Level level, int type, BlockPos pos, int data) {
        if (tellers.length == 0 || !onItsThread(level)) return;
        for (Teller teller : tellers) if (!TOLD.get().contains(teller)) teller.broadcast(level, type, pos, data);
    }

    public static void cracks(Level level, int breaker, BlockPos pos, int progress) {
        if (tellers.length == 0 || !onItsThread(level)) return;
        for (Teller teller : tellers) if (!TOLD.get().contains(teller)) teller.cracks(level, breaker, pos, progress);
    }

    /** Runs what the caller has told the listeners of {@code by} of itself. */
    public static void told(Teller by, Runnable done) {
        if (tellers.length == 0) {
            done.run();
            return;
        }
        var told = TOLD.get();
        told.add(by);
        try {
            done.run();
        } finally {
            told.remove(told.size() - 1);
        }
    }

    /** Listeners and event handlers live on their level's thread; generation workers play sounds too. */
    private static boolean onItsThread(Level level) {
        if (level instanceof ServerLevel server) return server.getServer().isSameThread();
        return level.isClientSide() && net.minecraft.client.Minecraft.getInstance().isSameThread();
    }
}
