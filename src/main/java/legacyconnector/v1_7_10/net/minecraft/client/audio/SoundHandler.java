package legacyconnector.v1_7_10.net.minecraft.client.audio;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacySoundFiles;

/**
 * The client's sound engine: legacy code hands it sounds by their 1.7.10 name. Each legacy sound played is remembered with
 * the modern sound instance playing it, so {@link #isSoundPlaying}, {@link #stopSound} and delayed sounds work on it.
 */
public class SoundHandler implements legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener,
        legacyconnector.v1_7_10.net.minecraft.server.gui.IUpdatePlayerListBox {
    public static final SoundHandler INSTANCE = new SoundHandler();

    static {
        // 1.7.10 created its sound manager with the handler; mods find it in the handler's SoundManager field (IC2). Reading
        // the manager initialises it, which sets that field (when the manager is the one initialising, it is null here and
        // its constructor sets the field right after).
        SoundManager manager = SoundManager.INSTANCE;
        if (manager != null) INSTANCE.sndManager = manager;
    }

    /** The sound manager behind this handler (set by the manager; mods read it by reflection). */
    SoundManager sndManager;
    /** The entry 1.7.10 returned for a sound it had no file for. */
    public static final SoundPoolEntry missing_sound = new SoundPoolEntry(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("meta:missing_sound"), 0.0D, 0.0D, false);

    /**
     * 1.7.10's sound registry: the events legacy code registers itself ({@link #getSound} looks here first, then asks the modern sound manager). Mods
     * read or replace it ({@code sndRegistry} / {@code field_147697_e}: The Betweenlands swaps in its own registry in init and fails to load
     * without the field).
     */
    public SoundRegistry sndRegistry = new SoundRegistry();

    /**
     * The sound event of that name: one a mod registered, else the game's own sound under its legacy name ({@code mob.zombie.say}) as a pool that
     * picks among the modern event's files, with their volume and pitch; null for an unknown name.
     */
    public SoundEventAccessorComposite getSound(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        if (location == null) return null;
        Object registered = sndRegistry == null ? null : sndRegistry.getObject((Object) location);
        if (registered instanceof SoundEventAccessorComposite composite) return composite;
        String name = location.getResourceDomain().equals("minecraft") ? location.getResourcePath() : location.getResourceDomain() + ":" + location.getResourcePath();
        SoundEvent event = SoundBridge.sound(MUSIC_RENAMES.getOrDefault(name, name));
        if (event == null) return null;
        return new ModernEvent(location, event.getLocation(), SoundCategory.mcc$of(SoundBridge.legacySource(name, SoundSource.MASTER)));
    }

    /** An event of the modern sound manager seen as a legacy pool: every pick asks it for one of its (weighted) sounds. */
    private static final class ModernEvent extends SoundEventAccessorComposite {
        private final net.minecraft.resources.Identifier event;
        private final RandomSource random = RandomSource.create();

        ModernEvent(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location, net.minecraft.resources.Identifier event, SoundCategory category) {
            super(location, 1.0D, 1.0D, category);
            this.event = event;
        }

        @Override
        public int func_148721_a() {
            return 1;
        }

        @Override
        public SoundPoolEntry func_148720_g() {
            WeighedSoundEvents events = net.minecraft.client.Minecraft.getInstance().getSoundManager().getSoundEvent(event);
            net.minecraft.client.resources.sounds.Sound sound = events == null ? null : events.getSound(random);
            if (sound == null || sound == net.minecraft.client.sounds.SoundManager.EMPTY_SOUND) return missing_sound;
            net.minecraft.resources.Identifier file = sound.getLocation();
            return new SoundPoolEntry(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(file.getNamespace(), "sounds/" + file.getPath() + ".ogg"),
                    sound.getPitch().sample(random), sound.getVolume().sample(random), sound.shouldStream());
        }
    }
    private final Map<ISound, SoundInstance> playing = new WeakHashMap<>();
    /** 1.7.10's music events under their modern names. */
    private static final Map<String, String> MUSIC_RENAMES = Map.of("music.game.creative", "music.creative", "music.game.end", "music.end",
            "music.game.end.dragon", "music.dragon", "music.game.end.credits", "music.credits", "music.game.nether", "music.nether.nether_wastes",
            "minecart.base", "entity.minecart.riding", "minecart.inside", "entity.minecart.inside");

    /** {@code -Dlegacyconnector.soundDebug=true}: logs every legacy sound handed to the engine (name, legacy class, looping, tickable) and when a tickable one ends. */
    private static final boolean mcc$DEBUG = Flags.SOUND_DEBUG.on();

    private static void mcc$debug(String what, ISound sound, String name) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sounds").info("{} {} ({}) loop={} tickable={} vol={} pitch={}", what, name,
                sound.getClass().getName(), sound.canRepeat(), sound instanceof ITickableSound, sound.getVolume(), sound.getPitch());
    }

    public void playSound(ISound sound) {
        SoundInstance instance = mcc$instance(sound);
        if (instance != null) net.minecraft.client.Minecraft.getInstance().getSoundManager().play(instance);
    }

    public void playDelayedSound(ISound sound, int delayTicks) {
        SoundInstance instance = mcc$instance(sound);
        if (instance != null) net.minecraft.client.Minecraft.getInstance().getSoundManager().playDelayed(instance, delayTicks);
    }

    /**
     * The modern instance for a legacy sound (made and remembered here); null when the sound name is unknown. A location
     * naming a sound file rather than an event (DragonAPI's {@code custom_path:Reika/ChromatiCraft/Sounds/gui4.ogg}) plays
     * that file, found as 1.7.10 found it ({@link LegacySoundFiles}).
     */
    /** A legacy sound that stands for a modern instance the game already made (the coremod place of the music start: the hook's own playSound plays the game's music). */
    private ISound mcc$boundSound;
    private SoundInstance mcc$boundInstance;

    /** Binds a legacy sound to the modern instance its next {@link #playSound} plays (null, null: unbinds). Game thread only. */
    public void mcc$bind(ISound sound, SoundInstance instance) {
        mcc$boundSound = sound;
        mcc$boundInstance = instance;
        if (sound != null && instance != null) {
            synchronized (playing) {
                playing.put(sound, instance);
            }
        }
    }

    public SoundInstance mcc$instance(ISound sound) {
        if (sound != null && sound == mcc$boundSound && mcc$boundInstance != null) {
            SoundInstance bound = mcc$boundInstance;
            mcc$boundSound = null;
            mcc$boundInstance = null;
            return bound;
        }
        if (sound == null || sound.getPositionedSoundLocation() == null) return null;
        var location = sound.getPositionedSoundLocation();
        LegacySoundFiles.LegacyFile file = LegacySoundFiles.find(sound, location);
        SoundEvent event;
        String name = null;
        if (file != null) {
            event = SoundEvent.createVariableRangeEvent(file.id());
        } else {
            name = location.getResourceDomain().equals("minecraft") ? location.getResourcePath() : location.getResourceDomain() + ":" + location.getResourcePath();
            event = SoundBridge.sound(MUSIC_RENAMES.getOrDefault(name, name));
        }
        if (event == null) {
            if (mcc$DEBUG) mcc$debug("unknown sound", sound, String.valueOf(location));
            return null;
        }
        if (mcc$DEBUG) mcc$debug("play", sound, String.valueOf(event.getLocation()));
        // 1.7.10 took the slider from the event's sounds.json category (a mod's own ISound naming one of its events)
        SoundSource source = sound instanceof PositionedSoundRecord r && r.mcc$category != null ? r.mcc$category.mcc$source()
                : SoundBridge.legacySource(name, SoundSource.MASTER);
        SoundInstance instance;
        if (sound instanceof ITickableSound tickable) {
            instance = new Tickable(event, source, tickable, file);
        } else if (sound.getAttenuationType() == ISound.AttenuationType.NONE
                && org.kylebeep.legacyconnector.core.LegacySoundPlacement.atListener(sound.getXPosF(), sound.getYPosF(), sound.getZPosF())) {
            // a sound without a position plays at the listener; one with a position plays there without fall-off (see LegacySoundPlacement)
            instance = new Simple(event.getLocation(), source, sound.getVolume(), sound.getPitch(), sound.canRepeat(),
                    sound.getRepeatDelay(), SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true, file);
        } else {
            // where the point shows in the world: a sound of a block on a ship plays at the ship (see WorldPositions)
            var at = org.kylebeep.legacyconnector.core.WorldPositions.projectClient(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
            instance = new Simple(event.getLocation(), source, sound.getVolume(), sound.getPitch(), sound.canRepeat(),
                    sound.getRepeatDelay(), sound.getAttenuationType() == ISound.AttenuationType.NONE ? SoundInstance.Attenuation.NONE
                    : SoundInstance.Attenuation.LINEAR, at.x, at.y, at.z, false, file);
        }
        // 1.7.10's software fall-off with distance (stereo files were attenuated too); see LegacyAttenuation
        instance = org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.wrap(instance);
        SoundInstance previous;
        synchronized (playing) {
            previous = playing.put(sound, instance);
        }
        if (previous != null && previous != instance) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null && mc.getSoundManager() != null) mc.getSoundManager().stop(previous);
        }
        return instance;
    }

    /** The legacy sound a modern instance plays, or a positioned record standing in for a modern sound. */
    public ISound mcc$legacy(SoundInstance instance) {
        synchronized (playing) {
            for (var e : playing.entrySet()) if (e.getValue() == instance) return e.getKey();
        }
        var location = instance.getLocation();
        PositionedSoundRecord record = new PositionedSoundRecord(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(location.getNamespace(), location.getPath()),
                instance.getSound() == null ? 1.0F : instance.getVolume(), instance.getSound() == null ? 1.0F : instance.getPitch(),
                (float) instance.getX(), (float) instance.getY(), (float) instance.getZ());
        record.mcc$category = SoundCategory.mcc$of(instance.getSource());
        return record;
    }

    public void stopSound(ISound sound) {
        SoundInstance instance;
        synchronized (playing) {
            instance = playing.remove(sound);
        }
        if (instance != null) net.minecraft.client.Minecraft.getInstance().getSoundManager().stop(instance);
    }

    /** The legacy sounds still playing, for the sound manager's {@code playingSounds} view (keyed by an id of the sound, as 1.7.10 keyed them by a UUID string). */
    java.util.Map<String, ISound> mcc$playingSounds() {
        java.util.List<ISound> sounds;
        synchronized (playing) {
            sounds = new java.util.ArrayList<>(playing.keySet());
        }
        java.util.Map<String, ISound> out = new java.util.LinkedHashMap<>();
        for (ISound s : sounds) if (s != null && isSoundPlaying(s)) out.put(Integer.toHexString(System.identityHashCode(s)), s);
        return out;
    }

    /** {@link #mcc$playingSounds} the other way round, live: {@code invPlayingSounds}. */
    java.util.Map<ISound, String> mcc$invPlayingSounds() {
        return new org.kylebeep.legacyconnector.core.client.LiveMap<>(() -> {
            java.util.Map<ISound, String> out = new java.util.LinkedHashMap<>();
            mcc$playingSounds().forEach((source, sound) -> out.put(sound, source));
            return out;
        }, sound -> sound instanceof ISound s && isSoundPlaying(s) ? Integer.toHexString(System.identityHashCode(s)) : null);
    }

    java.util.Map<ISound, Integer> mcc$delayedSounds() {
        return new org.kylebeep.legacyconnector.core.client.DelayedSounds<>(() -> {
            synchronized (playing) {
                java.util.Map<ISound, SoundInstance> out = new java.util.LinkedHashMap<>();
                playing.forEach((sound, instance) -> {
                    if (sound != null && instance != null) out.put(sound, instance);
                });
                return out;
            }
        }, this::mcc$instance);
    }

    public boolean isSoundPlaying(ISound sound) {
        SoundInstance instance;
        synchronized (playing) {
            instance = playing.get(sound);
        }
        return instance != null && net.minecraft.client.Minecraft.getInstance().getSoundManager().isActive(instance);
    }

    public void pauseSounds() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().pause();
    }

    public void resumeSounds() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().resume();
    }

    public void stopSounds() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().stop();
    }

    public void setListener(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, float partialTicks) {
    }

    public void update() {
    }

    /**
     * Rebuilds the sound list from the resource packs and restarts the engine: a mod calls this for sounds that came while the game runs
     * ({@code SoundDefinitions}), the game's own resource reload does not come through here.
     */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager) {
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.core.client.SoundDefinitions.reread();
    }

    /** A legacy sound played once (or repeating); a sound file plays as the one-sound event built for it. */
    private static final class Simple extends SimpleSoundInstance {
        private final LegacySoundFiles.LegacyFile file;

        Simple(net.minecraft.resources.Identifier location, SoundSource source, float volume, float pitch, boolean looping, int delay,
                SoundInstance.Attenuation attenuation, double x, double y, double z, boolean relative, LegacySoundFiles.LegacyFile file) {
            super(location, source, volume, pitch, RandomSource.create(), looping, delay, attenuation, x, y, z, relative);
            this.file = file;
        }

        @Override
        public WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            if (file == null) return super.resolve(manager);
            WeighedSoundEvents events = file.resolve(manager);
            if (events != null) this.sound = file.sound();
            return events;
        }
    }

    /** A legacy sound updated every tick: its position, volume and pitch are copied each time, and it ends when the legacy sound says so. */
    private static final class Tickable extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        private final ITickableSound legacy;
        private final LegacySoundFiles.LegacyFile file;

        Tickable(SoundEvent event, SoundSource source, ITickableSound legacy, LegacySoundFiles.LegacyFile file) {
            super(event, source, RandomSource.create());
            this.legacy = legacy;
            this.file = file;
            this.looping = legacy.canRepeat();
            this.delay = legacy.getRepeatDelay();
            // A sound without attenuation has no fall-off; it plays at the listener only when it has no position (see LegacySoundPlacement):
            // 1.7.10 placed the others at their position, so OpenAL still panned them
            boolean none = legacy.getAttenuationType() == ISound.AttenuationType.NONE;
            this.relative = none && org.kylebeep.legacyconnector.core.LegacySoundPlacement.atListener(legacy.getXPosF(), legacy.getYPosF(), legacy.getZPosF());
            if (none) this.attenuation = net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE;
            copy();
        }

        private void copy() {
            this.volume = legacy.getVolume();
            this.pitch = legacy.getPitch();
            if (this.relative) return;
            var at = org.kylebeep.legacyconnector.core.WorldPositions.projectClient(legacy.getXPosF(), legacy.getYPosF(), legacy.getZPosF());
            this.x = at.x;
            this.y = at.y;
            this.z = at.z;
        }

        @Override
        public WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            if (file == null) return super.resolve(manager);
            WeighedSoundEvents events = file.resolve(manager);
            if (events != null) this.sound = file.sound();
            return events;
        }

        @Override
        public void tick() {
            legacy.update();
            copy();
            if (legacy.isDonePlaying()) {
                if (mcc$DEBUG) mcc$debug("done", legacy, String.valueOf(getLocation()));
                stop();
            }
        }
    }
}
