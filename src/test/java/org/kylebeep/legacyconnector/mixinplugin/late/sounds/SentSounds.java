package org.kylebeep.legacyconnector.mixinplugin.late.sounds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.LevelTells;

/** Gives sound packets to the game's packet listener and prints who was told: a version that played them past its listeners, and one that did not. */
public final class SentSounds {
    private SentSounds() {}

    private static final class Told implements LevelTells.Teller {
        private final boolean through;
        int sounds;

        Told(boolean through) {
            this.through = through;
        }

        @Override
        public boolean hearsServersSounds() {
            return through;
        }

        @Override
        public void sound(Level level, Player except, double x, double y, double z, PlayLevelSoundEvent sound, String name) {
            sounds++;
        }

        @Override
        public void effect(Level level, Player except, int type, BlockPos pos, int data) {}

        @Override
        public void broadcast(Level level, int type, BlockPos pos, int data) {}

        @Override
        public void cracks(Level level, int breaker, BlockPos pos, int progress) {}
    }

    /** Knows one entity. */
    private static class Place extends ClientLevel {
        Entity one;

        Place() {
            super(null, null, null, null, 0, 0, null, null, false, 0);
        }

        @Override
        public Entity getEntity(int id) {
            return one;
        }
    }

    private static final Told PAST = new Told(false), THROUGH = new Told(true);

    private static void told(String what, Runnable play) {
        PAST.sounds = THROUGH.sounds = 0;
        try {
            play.run();
        } catch (NullPointerException e) {
            // this client has no sound engine; the listeners were told before
        }
        System.out.println(what + ": past=" + PAST.sounds + " through=" + THROUGH.sounds);
    }

    public static void run() throws Exception {
        GameForTests.boot();
        try (var game = new RunningGame()) {
            Minecraft mc = game.minecraft;
            Allocated.set(mc, Minecraft.class, "gameThread", Thread.currentThread());
            LocalPlayer player = Allocated.of(LocalPlayer.class);
            Allocated.set(player, Entity.class, "position", new Vec3(1, 2, 3));
            Place level = Allocated.of(Place.class);
            level.one = player;
            Allocated.set(level, ClientLevel.class, "minecraft", mc);
            Allocated.set(level, Level.class, "isClientSide", true);
            Allocated.set(level, Level.class, "threadSafeRandom", RandomSource.create(1));
            mc.player = player;
            mc.level = level;
            ClientPacketListener listener = Allocated.of(ClientPacketListener.class);
            Allocated.set(listener, ClientCommonPacketListenerImpl.class, "minecraft", mc);
            Allocated.set(listener, ClientPacketListener.class, "level", level);
            LevelTells.listen(PAST);
            LevelTells.listen(THROUGH);

            Holder<SoundEvent> moo = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.COW_AMBIENT);
            told("own place", () -> level.playSeededSound(player, 1, 2, 3, moo, SoundSource.NEUTRAL, 1, 1, 5));
            told("own entity", () -> level.playSeededSound(player, player, moo, SoundSource.NEUTRAL, 1, 1, 5));
            told("sent place", () -> listener.handleSoundEvent(new ClientboundSoundPacket(moo, SoundSource.NEUTRAL, 1, 2, 3, 1, 1, 5)));
            told("sent entity", () -> listener.handleSoundEntityEvent(new ClientboundSoundEntityPacket(moo, SoundSource.NEUTRAL, player, 1, 1, 5)));
            told("sent game event", () -> listener.handleGameEvent(new ClientboundGameEventPacket(ClientboundGameEventPacket.ARROW_HIT_PLAYER, 0)));
            told("own after", () -> level.playSeededSound(player, 1, 2, 3, moo, SoundSource.NEUTRAL, 1, 1, 5));
        }
    }
}
