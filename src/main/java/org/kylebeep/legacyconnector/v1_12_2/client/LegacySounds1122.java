package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** 1.12.2 sounds as modern sound instances: the sound event id is the same, tickable sounds are updated by the modern sound manager. */
public final class LegacySounds1122 {
    /**
     * Legacy sound to its modern instance. The instance is held WEAKLY: a tickable instance references its legacy sound (the key), so a strong value in a
     * WeakHashMap kept every key alive for good (SRParasites' Venkrol tornado creates a new looping sound whenever isSoundPlaying says no: 70 leaked per second).
     * While a sound plays the sound manager holds the instance, which holds the key, so the entry stays exactly that long.
     */
    private static final Map<ISound, java.lang.ref.WeakReference<SoundInstance>> PLAYING = new WeakHashMap<>();
    /** A mod paused all sounds. Kept here: the legacy sound manager has one boolean ({@code loaded}), and mods look it up by its type. */
    public static boolean paused;
    /** A freshly started sound is not active in the engine until its channel is acquired; legacy mods ask isSoundPlaying right after, and start another one. */
    private static final long START_GRACE_NANOS = 750_000_000L;
    private static final Map<SoundInstance, Long> STARTED = new WeakHashMap<>();

    private LegacySounds1122() {}

    private static SoundSource source(ISound sound) {
        try {
            return sound.getCategory() == null ? SoundSource.MASTER : SoundSource.valueOf(sound.getCategory().name());
        } catch (IllegalArgumentException e) {
            return SoundSource.MASTER;
        }
    }

    /** The modern instance for a legacy sound (made and remembered here); null for a sound without a name. */
    public static SoundInstance instance(ISound sound) {
        if (sound == null || sound.getSoundLocation() == null) return null;
        var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.soundId(sound.getSoundLocation().mcc$modern());
        net.minecraft.client.resources.sounds.Sound entry = fixedEntry(sound, id);
        SoundInstance instance;
        if (sound instanceof ITickableSound tickable) {
            instance = new Tickable(tickable, id, source(sound), entry);
        } else {
            // no attenuation is no fall-off; only a sound without a position plays at the listener (see LegacySoundPlacement)
            boolean none = sound.getAttenuationType() == ISound.AttenuationType.NONE;
            boolean relative = none && org.kylebeep.legacyconnector.core.LegacySoundPlacement.atListener(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
            // where the point shows in the world: a sound of a block on a ship plays at the ship (see WorldPositions)
            var at = relative ? new net.minecraft.world.phys.Vec3(sound.getXPosF(), sound.getYPosF(), sound.getZPosF())
                    : org.kylebeep.legacyconnector.core.WorldPositions.projectClient(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
            instance = new Simple(id, source(sound), sound.getVolume(), sound.getPitch(), sound.canRepeat(),
                    sound.getRepeatDelay(), none ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR,
                    at.x, at.y, at.z, relative, entry);
        }
        synchronized (PLAYING) {
            PLAYING.put(sound, new java.lang.ref.WeakReference<>(instance));
        }
        return instance;
    }

    /**
     * The sound file a legacy sound plays when its name is no sound event, or null. 1.12's SoundManager played {@code getSound()}, the entry
     * {@code createAccessor} picked, and a sound may answer that entry's own name as its location (a music handler's wrapper that forces one
     * track of an event does): played by that name the modern engine found no event and stayed silent.
     */
    private static net.minecraft.client.resources.sounds.Sound fixedEntry(ISound sound, net.minecraft.resources.ResourceLocation id) {
        try {
            if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null) return null;
            var entry = sound.getSound();
            if (entry == null) {
                sound.createAccessor(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getSoundHandler());
                entry = sound.getSound();
            }
            if (entry == null || entry == legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.MISSING_SOUND || entry.getSoundLocation() == null
                    || entry.getType() != legacyconnector.v1_12_2.net.minecraft.client.audio.Sound.Type.FILE) return null;
            return new net.minecraft.client.resources.sounds.Sound(entry.getSoundLocation().mcc$modern(),
                    net.minecraft.util.valueproviders.ConstantFloat.of(entry.getVolume()), net.minecraft.util.valueproviders.ConstantFloat.of(entry.getPitch()),
                    entry.getWeight(), net.minecraft.client.resources.sounds.Sound.Type.FILE, entry.isStreaming(), false, 16);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The sound event of an instance that plays a fixed file ({@link #fixedEntry}): resolving gives that file. */
    private static net.minecraft.client.sounds.WeighedSoundEvents resolveFixed(net.minecraft.resources.ResourceLocation id) {
        return new net.minecraft.client.sounds.WeighedSoundEvents(id, null);
    }

    /** A plain legacy sound; with an entry, it plays that file instead of resolving its name. */
    private static final class Simple extends SimpleSoundInstance {
        private final net.minecraft.client.resources.sounds.Sound entry;

        Simple(net.minecraft.resources.ResourceLocation id, SoundSource source, float volume, float pitch, boolean looping, int delay,
                SoundInstance.Attenuation attenuation, double x, double y, double z, boolean relative, net.minecraft.client.resources.sounds.Sound entry) {
            super(id, source, volume, pitch, RandomSource.create(), looping, delay, attenuation, x, y, z, relative);
            this.entry = entry;
        }

        @Override
        public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            if (entry == null) return super.resolve(manager);
            this.sound = entry;
            return resolveFixed(getLocation());
        }
    }

    /** The legacy sound a modern instance plays, or a record standing in for a modern sound (for PlaySoundEvent handlers). */
    public static ISound legacy(SoundInstance instance) {
        synchronized (PLAYING) {
            for (var e : PLAYING.entrySet()) if (e.getValue().get() == instance) return e.getKey();
        }
        var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.legacySoundId(instance.getLocation());
        legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category;
        try {
            category = legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.valueOf(instance.getSource().name());
        } catch (IllegalArgumentException e) {
            category = legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.MASTER;
        }
        boolean resolved = instance.getSound() != null;
        return new legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord(
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath()), category,
                resolved ? instance.getVolume() : 1.0F, resolved ? instance.getPitch() : 1.0F, instance.isLooping(), instance.getDelay(),
                instance.getAttenuation() == SoundInstance.Attenuation.NONE ? ISound.AttenuationType.NONE : ISound.AttenuationType.LINEAR,
                (float) instance.getX(), (float) instance.getY(), (float) instance.getZ());
    }

    public static void play(ISound sound, int delay) {
        SoundInstance instance = instance(sound);
        if (instance == null) return;
        var manager = Minecraft.getInstance().getSoundManager();
        synchronized (PLAYING) {
            STARTED.put(instance, System.nanoTime());
        }
        org.kylebeep.legacyconnector.core.client.EngineSounds.putBack(instance);
        if (delay > 0) manager.playDelayed(instance, delay);
        else manager.play(instance);
    }

    public static boolean isPlaying(ISound sound) {
        SoundInstance instance;
        Long started;
        synchronized (PLAYING) {
            var ref = PLAYING.get(sound);
            instance = ref == null ? null : ref.get();
            started = instance == null ? null : STARTED.get(instance);
        }
        if (instance == null || org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(instance)) return false;
        if (Minecraft.getInstance().getSoundManager().isActive(instance)) return true;
        return started != null && System.nanoTime() - started < START_GRACE_NANOS && !(instance instanceof AbstractTickableSoundInstance t && t.isStopped());
    }

    /**
     * The sounds still playing, the game's own too, each with a source name (1.12's {@code SoundManager.invPlayingSounds}: sound to paulscode source).
     * A snapshot: changing it changes nothing, {@link #takeOut} does.
     */
    public static Map<ISound, String> playing() {
        return playing(org.kylebeep.legacyconnector.core.client.EngineSounds.now(), Minecraft.getInstance().getSoundManager()::isActive);
    }

    static Map<ISound, String> playing(java.util.Collection<SoundInstance> engine, java.util.function.Predicate<SoundInstance> active) {
        Map<ISound, String> out = new java.util.LinkedHashMap<>();
        var known = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<SoundInstance, Boolean>());
        synchronized (PLAYING) {
            for (var e : PLAYING.entrySet()) {
                var value = e.getValue().get();
                if (value == null) continue;
                known.add(org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.playing(value)); // the engine may play the sound as its wrapper
                if (active.test(value) && !org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(value)) out.put(e.getKey(), sourceName(value));
            }
            for (SoundInstance games : engine) {
                if (known.contains(games) || org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(games)) continue;
                ISound view = legacy(games);
                PLAYING.put(view, new java.lang.ref.WeakReference<>(games)); // so that a mod can ask for it and stop it
                out.put(view, sourceName(games));
            }
        }
        return out;
    }

    /** The source name of one sound of {@link #playing()}, null when it does not play. */
    public static String source(Object sound) {
        SoundInstance value;
        synchronized (PLAYING) {
            var ref = PLAYING.get(sound);
            value = ref == null ? null : ref.get();
        }
        return value != null && !org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(value) && Minecraft.getInstance().getSoundManager().isActive(value) ? sourceName(value) : null;
    }

    /** Every legacy sound the engine was given and that is still held, with its modern instance. */
    private static Map<ISound, SoundInstance> given() {
        Map<ISound, SoundInstance> out = new java.util.LinkedHashMap<>();
        synchronized (PLAYING) {
            for (var e : PLAYING.entrySet()) {
                var value = e.getValue().get();
                if (value != null) out.put(e.getKey(), value);
            }
        }
        return out;
    }

    /** 1.12's {@code delayedSounds}: the legacy sounds that wait for their start (a live view, see {@link org.kylebeep.legacyconnector.core.client.DelayedSounds}). */
    public static Map<ISound, Integer> delayed() {
        return new org.kylebeep.legacyconnector.core.client.DelayedSounds<>(LegacySounds1122::given, LegacySounds1122::instance);
    }

    /** 1.12's {@code playingSoundsStopTime}: the engine tick before which a sound of {@link #playing()} is not taken for ended, by source name. A snapshot. */
    public static Map<String, Integer> stopTimes() {
        Map<String, Integer> out = new java.util.HashMap<>();
        var ticks = org.kylebeep.legacyconnector.core.client.DelayedSounds.engineTicks("soundDeleteTime");
        for (SoundInstance instance : given().values()) {
            // the engine may play the sound as its wrapper (SoundEngineWrappedSoundMixin)
            Integer tick = ticks.get(org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.playing(instance));
            if (tick != null) out.put(sourceName(instance), tick);
        }
        return out;
    }

    private static String sourceName(SoundInstance sound) {
        return Integer.toHexString(System.identityHashCode(sound));
    }

    /**
     * Sets the pitch of a sound of {@link #playing()} by its source name (1.12's {@code sndSystem.setPitch(channel, pitch)}). False when no legacy sound has
     * that name.
     */
    public static boolean setPitch(String source, float pitch) {
        SoundInstance found = null;
        synchronized (PLAYING) {
            for (var ref : PLAYING.values()) {
                var value = ref.get();
                if (value != null && sourceName(value).equals(source)) found = value;
            }
        }
        if (found == null) return false;
        Object engine = Fields1122.get(net.minecraft.client.sounds.SoundManager.class, Minecraft.getInstance().getSoundManager(), "soundEngine");
        if (engine != null && Fields1122.get(net.minecraft.client.sounds.SoundEngine.class, engine, "instanceToChannel") instanceof Map<?, ?> channels
                // the engine may play the sound as its wrapper (SoundEngineWrappedSoundMixin)
                && channels.get(org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.playing(found))
                        instanceof net.minecraft.client.sounds.ChannelAccess.ChannelHandle channel) {
            channel.execute(c -> c.setPitch(pitch));
        }
        return true;
    }

    /** A mod takes the sound out of the sound manager's map: it goes on, but the manager has forgotten it (no longer playing for it, not stopped by it). */
    public static void takeOut(Object sound) {
        synchronized (PLAYING) {
            var ref = PLAYING.get(sound);
            if (ref != null) org.kylebeep.legacyconnector.core.client.EngineSounds.takeOut(ref.get());
        }
    }

    public static void stop(ISound sound) {
        SoundInstance instance;
        synchronized (PLAYING) {
            var ref = PLAYING.remove(sound);
            instance = ref == null ? null : ref.get();
        }
        if (instance != null && !org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(instance)) Minecraft.getInstance().getSoundManager().stop(instance);
    }

    /** A tickable legacy sound: each tick runs its update and copies its position, volume and pitch. */
    private static final class Tickable extends AbstractTickableSoundInstance {
        private final ITickableSound legacy;
        private final net.minecraft.client.resources.sounds.Sound entry;

        Tickable(ITickableSound legacy, net.minecraft.resources.ResourceLocation id, SoundSource source, net.minecraft.client.resources.sounds.Sound entry) {
            super(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id), source, RandomSource.create());
            this.legacy = legacy;
            this.entry = entry;
            this.looping = legacy.canRepeat();
            this.delay = legacy.getRepeatDelay();
            // no attenuation is no fall-off; only a sound without a position plays at the listener (see LegacySoundPlacement)
            boolean none = legacy.getAttenuationType() == ISound.AttenuationType.NONE;
            this.relative = none && org.kylebeep.legacyconnector.core.LegacySoundPlacement.atListener(legacy.getXPosF(), legacy.getYPosF(), legacy.getZPosF());
            this.attenuation = none ? Attenuation.NONE : Attenuation.LINEAR;
            copy();
        }

        private void copy() {
            var at = relative ? new net.minecraft.world.phys.Vec3(legacy.getXPosF(), legacy.getYPosF(), legacy.getZPosF())
                    : org.kylebeep.legacyconnector.core.WorldPositions.projectClient(legacy.getXPosF(), legacy.getYPosF(), legacy.getZPosF());
            this.x = at.x;
            this.y = at.y;
            this.z = at.z;
            this.volume = legacy.getVolume();
            this.pitch = legacy.getPitch();
        }

        @Override
        public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            if (entry == null) return super.resolve(manager);
            this.sound = entry;
            return resolveFixed(getLocation());
        }

        @Override
        public void tick() {
            try {
                legacy.update();
                copy();
                if (legacy.isDonePlaying()) stop();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound").warn("A legacy moving sound failed and was stopped: {}", e.toString());
                stop();
            }
        }
    }
}
