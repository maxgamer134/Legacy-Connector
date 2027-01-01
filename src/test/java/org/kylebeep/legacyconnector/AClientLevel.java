package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.BrokenOnClient;

/** A client's level that notes what is heard and seen in it; made without its constructor. The mixin of the real one is not applied in a unit test. */
public final class AClientLevel extends ClientLevel implements BrokenOnClient.OfLevel, org.kylebeep.legacyconnector.core.perf.LegacySlot {
    /** The sounds the client's player hears. */
    public List<String> heard;
    /** The items whose particles were thrown. */
    public List<String> thrown;
    public int action;
    private BrokenOnClient broken;
    private Object view;

    private AClientLevel() {
        super(null, null, null, null, 0, 0, null, null, false, 0L);
    }

    public static AClientLevel of() throws ReflectiveOperationException {
        var level = Allocated.of(AClientLevel.class);
        level.heard = new ArrayList<>();
        level.thrown = new ArrayList<>();
        level.broken = new BrokenOnClient();
        Allocated.set(level, Level.class, "isClientSide", true);
        Allocated.set(level, Level.class, "random", RandomSource.create(0));
        Allocated.set(level, Level.class, "threadSafeRandom", RandomSource.createThreadSafe());
        return level;
    }

    /** This client's own player. */
    public Me player() throws ReflectiveOperationException {
        var me = new Me(BlocksLevel.of(java.util.Map.of()).withServer());
        Allocated.set(me, Entity.class, "level", this);
        return me;
    }

    public static final class Me extends Player {
        private Me(Level level) {
            super(level, net.minecraft.core.BlockPos.ZERO, 0.0F, new com.mojang.authlib.GameProfile(new java.util.UUID(5, 6), "Me"));
        }

        @Override
        public boolean isLocalPlayer() {
            return true;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    /** As the real one: only what the client's own player causes is played. */
    @Override
    public void playSeededSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
        if (player != null) heard.add(sound.value().getLocation().getPath());
    }

    @Override
    public void playSeededSound(Player player, Entity at, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
        if (player != null) heard.add(sound.value().getLocation().getPath());
    }

    /** A sound the client plays by itself. */
    @Override
    public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay) {
        heard.add(sound.getLocation().getPath());
    }

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
        thrown.add(particle instanceof ItemParticleOption item ? item.getItem().getItem().getClass().getSimpleName() : "?");
    }

    @Override
    public BrokenOnClient legacyconnector$broken() {
        return broken;
    }

    @Override
    public int legacyconnector$action() {
        return action;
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
