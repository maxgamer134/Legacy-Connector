package org.kylebeep.legacyconnector.v1_7_10.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Legacy positioned sounds fall off with distance the way 1.7.10 (and 1.12.2) let them: in software. Their sound library
 * (paulscode) computed a linear source's gain itself ({@code 1 - distance / range}, range = 16 blocks times the volume when
 * that is above 1) and handed it to OpenAL as the source gain. The modern engine leaves the fall-off to OpenAL's distance
 * model, which only works on mono buffers: a stereo file plays at full volume wherever the listener is. Most mods of that
 * time ship stereo files (111 of ChromatiCraft's 147 sounds), so their machine hums, pylon pulses and rituals came out at full
 * volume from far away. A legacy linear sound is therefore played without OpenAL attenuation (its position still pans mono
 * files) and with the 1.7.10 gain recomputed every tick from the listener's distance.
 *
 * <p>Applies to sounds a legacy mod plays through {@code SoundHandler} and to world sounds whose event belongs to a legacy
 * mod's namespace (played through the level, they reach the client as ordinary sound packets).</p>
 */
public final class LegacyAttenuation implements TickableSoundInstance {
    private final SoundInstance inner;
    private boolean stopped;
    /** A dimension's sound reduction (Galacticraft's vacuum, see DimensionSounds1710); 1 normally. */
    private float divisor = 1.0F;

    private LegacyAttenuation(SoundInstance inner) {
        this.inner = inner;
    }

    /**
     * Each wrapped sound's wrapper (by identity; weak both ways, a wrapper holds its sound and the engine holds the wrapper while it plays). The engine only knows the wrapper, but whoever played the sound keeps the original
     * and stops it by that: the level renderer stops a jukebox's song this way, so an ejected legacy disc played on.
     */
    private static final java.util.Map<SoundInstance, LegacyAttenuation> WRAPPERS = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();

    /** The sound with 1.7.10's software fall-off when it is a positioned linear sound; anything else is returned as it is. */
    public static SoundInstance wrap(SoundInstance sound) {
        if (sound == null || sound instanceof LegacyAttenuation || sound.isRelative() || sound.getAttenuation() != SoundInstance.Attenuation.LINEAR) {
            return sound;
        }
        LegacyAttenuation wrapper = new LegacyAttenuation(sound);
        WRAPPERS.put(sound, wrapper);
        return wrapper;
    }

    /** The instance the engine plays for {@code sound}: its wrapper when it was wrapped, else the sound itself (for stop and isActive). */
    public static SoundInstance playing(SoundInstance sound) {
        if (sound == null || sound instanceof LegacyAttenuation) return sound;
        LegacyAttenuation wrapper = WRAPPERS.get(sound);
        return wrapper != null ? wrapper : sound;
    }

    /** The sound itself, without the fall-off around it: what it was asked to play at. */
    public static SoundInstance inner(SoundInstance sound) {
        return sound instanceof LegacyAttenuation wrapper ? wrapper.inner : sound;
    }

    /** World sounds of legacy mods' namespaces get the software fall-off too (registered on the game bus, client only). */
    public static void register(IEventBus gameBus) {
        gameBus.addListener((PlaySoundEvent e) -> {
            SoundInstance sound = e.getSound();
            if (sound == null || !(sound instanceof LegacyAttenuation || legacyNamespace(sound.getLocation()))) return;
            SoundInstance played = wrap(sound);
            e.setSound(mergeSameTick(played) ? null : played);
        });
    }

    /** Plays of this client tick by what they play and where; cleared when the tick changes. */
    private static final java.util.Map<String, SoundInstance> THIS_TICK = new java.util.HashMap<>();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(LegacyAttenuation::stoppingAll);
    }
    private static int thisTick = Integer.MIN_VALUE;

    /**
     * True when {@code sound} repeats a legacy one-shot already started this client tick at the same spot: the two are merged. paulscode
     * started such plays together (the same buffer, in the same mixing pass), so they summed into one louder play; the modern engine starts
     * each a few milliseconds apart and the copies comb into a buzz (Thaumcraft's warp whisper, played once per warp point when many arrive in
     * one packet burst). The earlier play is made that much louder instead, capped at full volume. Loops and tickable sounds are never merged
     * (their owners steer each instance), nor are plays of different ticks, positions or sliders, nor a play into one that was stopped
     * meanwhile ({@link #stopping}).
     */
    static boolean mergeSameTick(SoundInstance sound) {
        int tick;
        try {
            tick = Minecraft.getInstance().gui.getGuiTicks();
        } catch (RuntimeException e) {
            return false;
        }
        return mergeSameTick(sound, tick);
    }

    static boolean mergeSameTick(SoundInstance sound, int tick) {
        SoundInstance inner = sound instanceof LegacyAttenuation w ? w.inner : sound;
        if (inner.isLooping() || inner instanceof TickableSoundInstance) return false;
        String key = inner.getLocation() + "|" + inner.getSource() + "|" + inner.isRelative() + "|" + Math.round(inner.getX() * 8) + ","
                + Math.round(inner.getY() * 8) + "," + Math.round(inner.getZ() * 8);
        synchronized (THIS_TICK) {
            if (tick != thisTick) {
                THIS_TICK.clear();
                thisTick = tick;
            }
            SoundInstance first = THIS_TICK.putIfAbsent(key, sound);
            if (first == null) return false;
            if (first instanceof LegacyAttenuation w) w.merged++;
            return true;
        }
    }

    /**
     * The engine is told to stop {@code sound}: gives the instance it plays for it ({@link #playing}) and forgets that play, so the same sound started
     * again within the tick is heard. A block that restarts its sound on the click and once more on the server's message (stop, play) does that: in
     * single player the message is there before the next tick, and the restart was merged into the play just stopped, which left silence.
     */
    public static SoundInstance stopping(SoundInstance sound) {
        SoundInstance played = playing(sound);
        synchronized (THIS_TICK) {
            THIS_TICK.values().removeIf(first -> first == played);
        }
        return played;
    }

    /** The engine stops every sound: none of this tick's plays is left to merge into. */
    public static void stoppingAll() {
        synchronized (THIS_TICK) {
            THIS_TICK.clear();
        }
    }

    /** How many identical plays of one tick this play stands for (see {@link #mergeSameTick}). */
    private int merged = 1;

    private static volatile Set<String> namespaces;

    /** Whether a sound event belongs to a legacy mod: its asset namespaces, or a sound file played for one ({@code legacyconnector:legacy_file/...}). */
    static boolean legacyNamespace(ResourceLocation location) {
        if (location == null) return false;
        String ns = location.getNamespace();
        if (ns.equals("legacyconnector")) return location.getPath().startsWith("legacy_file/");
        if (ns.equals("minecraft")) return false;
        Set<String> known = namespaces;
        if (known == null) namespaces = known = collectNamespaces();
        return known.contains(ns);
    }

    private static Set<String> collectNamespaces() {
        Set<String> out = new HashSet<>();
        for (var mod : LegacyMods.all()) {
            try {
                if (mod.modernId != null) out.add(mod.modernId);
                if (mod.legacyId != null) out.add(org.kylebeep.legacyconnector.core.Ids.namespace(mod.legacyId));
                Path assets = mod.container == null ? null : mod.container.getModInfo().getOwningFile().getFile().findResource("assets");
                if (assets != null && Files.isDirectory(assets)) {
                    try (var dirs = Files.list(assets)) {
                        dirs.filter(Files::isDirectory).forEach(d -> out.add(d.getFileName().toString().replace("/", "")));
                    }
                }
            } catch (Exception | LinkageError e) {
                // a mod whose file cannot be listed keeps the namespaces found so far
            }
        }
        out.remove("minecraft");
        return Set.copyOf(out);
    }

    /** Where the listener is, null without one; replaceable for tests. */
    static java.util.function.Supplier<Vec3> LISTENER = LegacyAttenuation::camera;

    static Vec3 camera() {
        try {
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            return camera.isInitialized() ? camera.getPosition() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** How far this play is heard, in blocks; negative until it is worked out at its start. */
    private volatile float range = -1.0F;

    /**
     * How far this play is heard. The original gave it to the sound library when it started the sound: 16 blocks, or what a hook at that number answers
     * (a mod's sounds that carry further), times the volume when that is above 1. A volume that changes later left it alone; only
     * {@code setDistOrRoll} on the sound's source changed it ({@link #mcc$range}).
     */
    private float range() {
        float known = range;
        if (known >= 0.0F) return known;
        Sound sound = inner.getSound();
        if (sound == null) return 16.0F;
        float base = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.attenuationDistance(inner, sound.getAttenuationDistance());
        return range = Math.max(inner.getVolume(), 1.0F) * base;
    }

    /** A mod sets how far its playing sound is heard, in blocks ({@code SoundSystem.setDistOrRoll} on the source it was told of). */
    public void mcc$range(float blocks) {
        if (blocks >= 0.0F) range = blocks; // not for NaN
    }

    /** 1.7.10's linear gain at the listener's distance: 1 at the source, 0 at {@link #range}. */
    private float gain() {
        float range = range();
        Vec3 listener = LISTENER.get();
        if (listener == null) return 1.0F;
        double dx = inner.getX() - listener.x, dy = inner.getY() - listener.y, dz = inner.getZ() - listener.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 0.0D) return 1.0F;
        if (distance >= range) return 0.0F;
        return (float) (1.0D - distance / range);
    }

    /**
     * 1.7.10's source volume: the sound's volume times its category's slider, capped at 1, times the gain. The modern engine
     * multiplies what this returns by the slider again (and caps it), so the slider is divided out here.
     */
    @Override
    public float getVolume() {
        if (inner.getSound() == null) return 0.0F; // not resolved yet (the engine resolves before it asks)
        float loudness = loudness();
        return loudness <= 0.0F ? 0.0F : loudness * gain();
    }

    /** {@link #getVolume} right at the source; the sound is resolved. */
    private float loudness() {
        float volume = inner.getVolume();
        SoundSource source = inner.getSource();
        float slider = source == null || source == SoundSource.MASTER ? 1.0F : Minecraft.getInstance().options.getSoundSourceVolume(source);
        if (slider <= 0.0F || volume <= 0.0F) return 0.0F;
        return Math.min(volume * slider * merged, 1.0F) / slider / divisor;
    }

    @Override
    public SoundInstance.Attenuation getAttenuation() {
        return SoundInstance.Attenuation.NONE;
    }

    @Override
    public boolean isRelative() {
        return false;
    }

    /**
     * A loop or a moving sound out of range starts silent and is heard as it or the listener comes near. The original left a sound out only when its own
     * volume was 0 and never looked at the distance. A mod's moving sound depends on that, it has no place yet when it starts (it is at 0, 0, 0) and goes to
     * its entity with its first tick. A sound that plays once at a place out of range is still left out: the old library gave its channel to the next
     * sound when none was free, today's keeps it until the sound ends and refuses the next.
     */
    @Override
    public boolean canStartSilent() {
        return inner.isLooping() || inner.canStartSilent() || inner instanceof TickableSoundInstance && inner.getSound() != null && loudness() > 0.0F;
    }

    @Override
    public void tick() {
        if (inner instanceof TickableSoundInstance t) {
            t.tick();
            if (t.isStopped()) stopped = true;
        }
    }

    @Override
    public boolean isStopped() {
        return stopped || inner instanceof TickableSoundInstance t && t.isStopped();
    }

    @Override
    public boolean canPlaySound() {
        return inner.canPlaySound();
    }

    @Override
    public ResourceLocation getLocation() {
        return inner.getLocation();
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        range = -1.0F; // the engine starts it (again)
        return inner.resolve(manager);
    }

    @Override
    public Sound getSound() {
        return inner.getSound();
    }

    @Override
    public SoundSource getSource() {
        return inner.getSource();
    }

    @Override
    public boolean isLooping() {
        return inner.isLooping();
    }

    @Override
    public int getDelay() {
        return inner.getDelay();
    }

    @Override
    public float getPitch() {
        return inner.getPitch();
    }

    @Override
    public double getX() {
        return inner.getX();
    }

    @Override
    public double getY() {
        return inner.getY();
    }

    @Override
    public double getZ() {
        return inner.getZ();
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return inner.getStream(buffers, sound, looping);
    }

    /** Divides the volume by {@code amount} (a dimension that muffles sound). */
    public void mcc$divide(float amount) {
        if (amount > 0.0F) divisor *= amount;
    }

    /** The sound this one plays with the legacy fall-off. */
    public SoundInstance mcc$inner() {
        return inner;
    }
}
