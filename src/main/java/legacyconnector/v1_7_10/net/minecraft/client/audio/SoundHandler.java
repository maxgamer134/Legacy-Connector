package legacyconnector.v1_7_10.net.minecraft.client.audio;

import org.kylebeep.legacyconnector.core.client.SoundWalks;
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

    public SoundHandler() {}

    /** A handler of a mod's own; it plays through the game's one sound manager, as {@link #INSTANCE} does. */
    public SoundHandler(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager resources,
            legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings settings) {
        sndManager = SoundManager.INSTANCE;
        mcResourceManager = resources;
    }

    /** Null in the game's own handler, which asks the game's resources. */
    private legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager mcResourceManager;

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

    /**
     * One event of a sounds.json put among the registered ones, as 1.7.10 did with every entry while it loaded the packs (mods reach it to add an
     * event of their own): its sounds join the event of that name, or take its place.
     */
    private void loadSoundResource(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location, SoundList list) {
        SoundEventAccessorComposite known = getSound(location), composite;
        if (known != null && !list.canReplaceExisting() && sndRegistry.containsKey(location)) {
            composite = known;
        } else {
            composite = new SoundEventAccessorComposite(location, 1.0D, 1.0D, list.getSoundCategory());
            // the game's own events were in this registry too: they stay in the pool
            if (known instanceof ModernEvent own && own.exists() && !list.canReplaceExisting()) composite.addSoundToEventPool(known);
            sndRegistry.registerSound(composite);
        }
        for (Object o : list.getSoundList()) {
            SoundList.SoundEntry entry = (SoundList.SoundEntry) o;
            String name = entry.getSoundEntryName();
            var named = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(name);
            String domain = name.contains(":") ? named.getResourceDomain() : location.getResourceDomain();
            if (entry.getSoundEntryType() == SoundList.SoundEntry.Type.SOUND_EVENT) {
                composite.addSoundToEventPool(new OtherEvent(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(domain, name)));
                continue;
            }
            var file = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(domain, "sounds/" + named.getResourcePath() + ".ogg");
            try {
                var resources = mcResourceManager != null ? mcResourceManager
                        : legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
                resources.getResource(file);
            } catch (java.io.FileNotFoundException e) {
                LOG.warn("File {} does not exist, cannot add it to event {}", file, location);
                continue;
            } catch (java.io.IOException e) {
                LOG.warn("Could not load sound file {}, cannot add it to event {}", file, location, e);
                continue;
            }
            composite.addSoundToEventPool(new SoundEventAccessor(new SoundPoolEntry(file, entry.getSoundEntryPitch(), entry.getSoundEntryVolume(),
                    entry.isStreaming()), entry.getSoundEntryWeight()));
        }
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sound");

    /** An entry that names another event: whatever is registered under that name when it is picked. */
    private final class OtherEvent implements ISoundEventAccessor {
        private final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation event;

        OtherEvent(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation event) {
            this.event = event;
        }

        @Override
        public int func_148721_a() {
            SoundEventAccessorComposite other = getSound(event);
            return other == null || other instanceof ModernEvent game && !game.exists() ? 0 : other.func_148721_a();
        }

        @Override
        public Object func_148720_g() {
            SoundEventAccessorComposite other = getSound(event);
            return other == null ? missing_sound : other.func_148720_g();
        }
    }

    /** An event of the modern sound manager seen as a legacy pool: every pick asks it for one of its (weighted) sounds. */
    private static final class ModernEvent extends SoundEventAccessorComposite {
        private final net.minecraft.resources.ResourceLocation event;
        private final RandomSource random = RandomSource.create();

        ModernEvent(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location, net.minecraft.resources.ResourceLocation event, SoundCategory category) {
            super(location, 1.0D, 1.0D, category);
            this.event = event;
        }

        /** A name nobody declares answers too: a mod may ask before its sounds are there. */
        boolean exists() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game != null && game.getSoundManager().getSoundEvent(event) != null;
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
            net.minecraft.resources.ResourceLocation file = sound.getLocation();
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
        if (instance != null) SoundWalks.onGameThread(manager -> manager.play(instance));
    }

    public void playDelayedSound(ISound sound, int delayTicks) {
        SoundInstance known;
        synchronized (playing) {
            known = playing.get(sound);
        }
        // the sound is its own key in 1.7.10's queue: it waits once, and one queued again while it starts is taken out by the engine right after
        SoundInstance instance = SoundWalks.starting(known) ? known : mcc$instance(sound);
        if (instance != null && instance == known) org.kylebeep.legacyconnector.core.client.EngineSounds.putBack(instance);
        if (instance != null) SoundWalks.onGameThread(manager -> SoundWalks.queue(manager, known, instance, delayTicks));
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

    /**
     * The game's own sound {@code told} was told of as {@code heard}, and a handler answered {@code sound}: today's sound when it still goes by the name
     * it was told by (several of today's share one), else null.
     */
    static net.minecraft.resources.ResourceLocation mcc$meant(ISound sound, ISound heard, SoundInstance told) {
        if (sound == null || heard == null || sound.getPositionedSoundLocation() == null) return null;
        var now = told.getLocation();
        var name = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(now.getNamespace(), org.kylebeep.legacyconnector.v1_7_10.bridge.SoundNames1710.of(now));
        return name.equals(heard.getPositionedSoundLocation()) && name.equals(sound.getPositionedSoundLocation()) ? now : null;
    }

    /** The modern instance for what a handler wants played instead of {@code told}. */
    public SoundInstance mcc$instead(ISound sound, ISound heard, SoundInstance told) {
        return mcc$instance(sound, mcc$meant(sound, heard, told));
    }

    public SoundInstance mcc$instance(ISound sound) {
        return mcc$instance(sound, null);
    }

    private SoundInstance mcc$instance(ISound sound, net.minecraft.resources.ResourceLocation meant) {
        if (sound != null && sound == mcc$boundSound && mcc$boundInstance != null) {
            SoundInstance bound = mcc$boundInstance;
            mcc$boundSound = null;
            mcc$boundInstance = null;
            return bound;
        }
        if (sound == null || sound.getPositionedSoundLocation() == null) return null;
        var location = sound.getPositionedSoundLocation();
        LegacySoundFiles.LegacyFile file = meant != null ? null : LegacySoundFiles.find(sound, location);
        SoundEvent event;
        String name = null;
        SoundEventAccessorComposite own = file == null && meant == null && sndRegistry != null && sndRegistry.getObject((Object) location) instanceof SoundEventAccessorComposite c ? c : null;
        SoundPoolEntry picked = own == null ? null : own.func_148720_g();
        if (picked == missing_sound) return null;
        if (picked != null) file = LegacySoundFiles.find(sound, picked.getSoundPoolEntryLocation());
        if (file == null) picked = null;
        if (file != null) {
            event = SoundEvent.createVariableRangeEvent(file.id());
        } else {
            name = location.getResourceDomain().equals("minecraft") ? location.getResourcePath() : location.getResourceDomain() + ":" + location.getResourcePath();
            event = meant != null ? SoundEvent.createVariableRangeEvent(meant) : SoundBridge.sound(MUSIC_RENAMES.getOrDefault(name, name));
        }
        if (event == null) {
            if (mcc$DEBUG) mcc$debug("unknown sound", sound, String.valueOf(location));
            return null;
        }
        if (mcc$DEBUG) mcc$debug("play", sound, String.valueOf(event.getLocation()));
        // 1.7.10 took the slider from the event's sounds.json category (a mod's own ISound naming one of its events)
        SoundSource source = sound instanceof PositionedSoundRecord r && r.mcc$category != null ? r.mcc$category.mcc$source()
                : SoundBridge.legacySource(name, SoundSource.MASTER);
        if (picked != null && own.getSoundCategory() != null) source = own.getSoundCategory().mcc$source();
        float loud = picked == null ? 1.0F : (float) picked.getVolume(), high = picked == null ? 1.0F : (float) picked.getPitch();
        SoundInstance instance;
        if (sound instanceof ITickableSound tickable) {
            instance = new Tickable(event, source, tickable, file, loud, high);
        } else if (sound.getAttenuationType() == ISound.AttenuationType.NONE
                && org.kylebeep.legacyconnector.core.LegacySoundPlacement.atListener(sound.getXPosF(), sound.getYPosF(), sound.getZPosF())) {
            // a sound without a position plays at the listener; one with a position plays there without fall-off (see LegacySoundPlacement)
            instance = new Simple(event.getLocation(), source, sound.getVolume() * loud, sound.getPitch() * high, sound.canRepeat(),
                    sound.getRepeatDelay(), SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true, file);
        } else {
            // where the point shows in the world: a sound of a block on a ship plays at the ship (see WorldPositions)
            var at = org.kylebeep.legacyconnector.core.WorldPositions.projectClient(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
            instance = new Simple(event.getLocation(), source, sound.getVolume() * loud, sound.getPitch() * high, sound.canRepeat(),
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
            if (mc != null && mc.getSoundManager() != null) SoundWalks.onGameThread(manager -> manager.stop(previous));
        }
        return instance;
    }

    /** The legacy sound a modern instance plays, or a positioned record standing in for a modern sound. */
    public ISound mcc$legacy(SoundInstance instance) {
        // a hook in the engine's own code asks by the sound inside the layer's fall-off, a source event by the one around it
        SoundInstance itself = org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.inner(instance);
        synchronized (playing) {
            for (var e : playing.entrySet()) {
                if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.inner(e.getValue()) == itself) return e.getKey();
            }
        }
        var location = instance.getLocation();
        // as 1.7.10's own sounds: what was asked for, without the recording's own volume and pitch and without the fall-off
        SoundInstance asked = org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.inner(instance);
        return PositionedSoundRecord.mcc$view(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(location.getNamespace(),
                org.kylebeep.legacyconnector.v1_7_10.bridge.SoundNames1710.of(location)),
                org.kylebeep.legacyconnector.core.client.RequestedSound.volume(asked), org.kylebeep.legacyconnector.core.client.RequestedSound.pitch(asked), instance.isLooping(), instance.getDelay(),
                instance.getAttenuation() == SoundInstance.Attenuation.NONE ? ISound.AttenuationType.NONE : ISound.AttenuationType.LINEAR,
                (float) instance.getX(), (float) instance.getY(), (float) instance.getZ(), SoundCategory.mcc$of(instance.getSource()));
    }

    public void stopSound(ISound sound) {
        SoundInstance instance;
        synchronized (playing) {
            instance = playing.remove(sound);
        }
        if (instance != null && !org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(instance)) SoundWalks.onGameThread(manager -> manager.stop(instance));
    }

    /** The sounds still playing, the game's own too, for the sound manager's {@code playingSounds} view (keyed by an id of the sound, as 1.7.10 keyed them by a UUID string). */
    java.util.Map<String, ISound> mcc$playingSounds() {
        return mcc$playingSounds(org.kylebeep.legacyconnector.core.client.EngineSounds.now(), this::isSoundPlaying);
    }

    java.util.Map<String, ISound> mcc$playingSounds(java.util.Collection<SoundInstance> engine, java.util.function.Predicate<ISound> plays) {
        java.util.List<ISound> sounds, games = new java.util.ArrayList<>();
        synchronized (playing) {
            sounds = new java.util.ArrayList<>(playing.keySet());
            var known = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<SoundInstance, Boolean>());
            for (SoundInstance one : playing.values()) known.add(org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.playing(one));
            for (SoundInstance one : engine) {
                if (known.contains(one) || org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(one)) continue;
                ISound view = mcc$legacy(one);
                playing.put(view, one); // so that a mod can ask for it and stop it
                games.add(view);
            }
        }
        java.util.Map<String, ISound> out = new java.util.LinkedHashMap<>();
        for (ISound s : sounds) if (s != null && !mcc$takenOut(s) && plays.test(s)) out.put(Integer.toHexString(System.identityHashCode(s)), s);
        for (ISound s : games) out.put(Integer.toHexString(System.identityHashCode(s)), s);
        return out;
    }

    /** {@link #mcc$playingSounds} the other way round, live: {@code invPlayingSounds}. */
    java.util.Map<ISound, String> mcc$invPlayingSounds() {
        return new org.kylebeep.legacyconnector.core.client.LiveMap<>(() -> {
            java.util.Map<ISound, String> out = new java.util.LinkedHashMap<>();
            mcc$playingSounds().forEach((source, sound) -> out.put(sound, source));
            return out;
        }, sound -> sound instanceof ISound s && isSoundPlaying(s) ? Integer.toHexString(System.identityHashCode(s)) : null, this::mcc$takeOut);
    }

    /** {@link #mcc$playingSounds} live, for a mod that keeps it or takes a sound out of it. */
    java.util.Map<String, ISound> mcc$livePlayingSounds() {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(this::mcc$playingSounds, (source, sound) -> {}, source -> mcc$takeOut(mcc$playingSounds().get(source)));
    }

    /** A mod takes the sound out of the sound manager's map: it goes on, but the manager has forgotten it (no longer playing for it, not stopped by it). */
    void mcc$takeOut(Object sound) {
        synchronized (playing) {
            org.kylebeep.legacyconnector.core.client.EngineSounds.takeOut(playing.get(sound));
        }
    }

    private boolean mcc$takenOut(ISound sound) {
        synchronized (playing) {
            return org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(playing.get(sound));
        }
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
        return instance != null && !org.kylebeep.legacyconnector.core.client.EngineSounds.takenOut(instance)
                && net.minecraft.client.Minecraft.getInstance().getSoundManager().isActive(instance);
    }

    public void pauseSounds() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().pause();
    }

    public void resumeSounds() {
        net.minecraft.client.Minecraft.getInstance().getSoundManager().resume();
    }

    /** A volume slider was moved; the master one at nothing stops every sound, as 1.7.10 did. */
    public void setSoundLevel(SoundCategory category, float volume) {
        if (category == SoundCategory.MASTER && volume <= 0.0F) stopSounds();
        SoundManager.INSTANCE.setSoundCategoryVolume(category, volume);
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

        Simple(net.minecraft.resources.ResourceLocation location, SoundSource source, float volume, float pitch, boolean looping, int delay,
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
        private final float loud, high;

        Tickable(SoundEvent event, SoundSource source, ITickableSound legacy, LegacySoundFiles.LegacyFile file, float loud, float high) {
            super(event, source, RandomSource.create());
            this.loud = loud;
            this.high = high;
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
            this.volume = legacy.getVolume() * loud;
            this.pitch = legacy.getPitch() * high;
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
