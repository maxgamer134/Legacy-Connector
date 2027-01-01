package legacyconnector.v1_12_2.net.minecraft.client.audio;

/**
 * The client's sound player. Legacy sounds are played as modern sound instances (tickable ones are updated every tick); each played sound
 * is remembered with its instance so {@link #isSoundPlaying} and {@link #stopSound} work on it.
 */
public class SoundHandler implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener,
        legacyconnector.v1_12_2.net.minecraft.util.ITickable {
    public static final SoundHandler mcc$INSTANCE = new SoundHandler();
    public static final Sound MISSING_SOUND = new Sound("meta:missing_sound", 1.0F, 1.0F, 1, Sound.Type.FILE, false);
    private final java.util.Map<ISoundEventListener, net.minecraft.client.sounds.SoundEventListener> listeners = new java.util.concurrent.ConcurrentHashMap<>();

    /** The sound events by name (a live view of the game's). */
    public final SoundRegistry soundRegistry = new SoundRegistry();

    public SoundHandler() {
    }

    /** 1.12's constructor: a second handler. It plays through the game's engine like the first, with the game's resources and options. */
    public SoundHandler(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager,
            legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings gameSettingsIn) {
    }

    /** The {@link SoundManager} a mod has put in place of the usual one: what mods play goes through it. An Object, as mods may look for the one field of that type. */
    private Object mcc$replaced;

    /** Phantom: the sound engine (redirected to {@link #mcc$get$sndManager}). */
    @Deprecated
    public SoundManager sndManager;

    public static SoundManager mcc$get$sndManager(SoundHandler h) {
        return h == null || h.mcc$replaced == null ? SoundManager.mcc$INSTANCE : (SoundManager) h.mcc$replaced;
    }

    public static void mcc$set$sndManager(SoundHandler h, SoundManager manager) {
        h.mcc$replaced = manager;
    }

    /** Every listener of every handler: they hear of a mod's sound before anybody looks at the volume. */
    private static final java.util.List<ISoundEventListener> mcc$HEARING = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void mcc$tell(ISound sound, SoundEventAccessor event) {
        for (ISoundEventListener listener : mcc$HEARING) listener.soundPlay(sound, event);
    }

    /** The sound event of sounds.json with this name, or null when there is none. */
    public SoundEventAccessor getAccessor(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) {
        var sounds = location == null ? null : mcc$sounds();
        return sounds == null ? null : SoundEventAccessor.mcc$of(location, sounds.getSoundEvent(
                org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.soundId(location.mcc$modern())));
    }

    /** Null while the mods load: 1.12.2 had its sounds by then, today's game makes its sound manager after them. */
    static net.minecraft.client.sounds.SoundManager mcc$sounds() {
        var game = net.minecraft.client.Minecraft.getInstance();
        return game == null ? null : game.getSoundManager();
    }

    /** Told about every sound that starts (with the legacy view of the sound and its event). */
    public void addListener(ISoundEventListener listener) {
        if (listener == null) return;
        net.minecraft.client.sounds.SoundEventListener modern = (sound, accessor, range) -> {
            if (org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.isLegacy(sound)) return; // told already
            var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.legacySoundId(sound.getLocation());
            var location = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath());
            listener.soundPlay(org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.legacy(sound), SoundEventAccessor.mcc$of(location, accessor));
        };
        if (listeners.putIfAbsent(listener, modern) != null) return;
        mcc$HEARING.add(listener);
        net.minecraft.client.Minecraft.getInstance().getSoundManager().addListener(modern);
    }

    public void removeListener(ISoundEventListener listener) {
        var modern = listener == null ? null : listeners.remove(listener);
        if (modern == null) return;
        mcc$HEARING.remove(listener);
        net.minecraft.client.Minecraft.getInstance().getSoundManager().removeListener(modern);
    }

    /** Stops the sounds with this event name (all when empty) in the category (all when null). */
    public void stop(String sound, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category) {
        var id = sound == null || sound.isEmpty() ? null : net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(sound));
        if (id != null) id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.soundId(id);
        net.minecraft.sounds.SoundSource source = null;
        if (category != null) {
            try {
                source = net.minecraft.sounds.SoundSource.valueOf(category.name());
            } catch (IllegalArgumentException e) {
                source = null;
            }
        }
        net.minecraft.client.Minecraft.getInstance().getSoundManager().stop(id, source);
    }

    public void playSound(ISound sound) {
        mcc$get$sndManager(this).playSound(sound);
    }

    public void playDelayedSound(ISound sound, int delay) {
        mcc$get$sndManager(this).playDelayedSound(sound, delay);
    }

    public boolean isSoundPlaying(ISound sound) {
        return mcc$get$sndManager(this).isSoundPlaying(sound);
    }

    public void stopSound(ISound sound) {
        mcc$get$sndManager(this).stopSound(sound);
    }

    public void stopSounds() {
        mcc$get$sndManager(this).stopAllSounds();
    }

    public void pauseSounds() {
        mcc$get$sndManager(this).pauseAllSounds();
    }

    public void resumeSounds() {
        mcc$get$sndManager(this).resumeAllSounds();
    }

    /** Stops every sound and closes the engine, which lets go of its files; it starts again with the next resource reload. */
    public void unloadSounds() {
        mcc$get$sndManager(this).unloadSoundSystem();
    }

    public void setSoundLevel(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume) {
        mcc$get$sndManager(this).setVolume(category, volume);
    }

    /** The modern sound manager ticks the sounds. */
    @Override
    public void update() {
    }

    /**
     * Reads the sounds.json files again and starts the engine, also after {@link #unloadSounds}. Only mods call this (for sounds that came while the game
     * runs); the game reloads its own sounds with the resources.
     */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) {
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.core.client.SoundDefinitions.reread();
        else if (SoundManager.mcc$INSTANCE.mcc$unloaded()) SoundManager.mcc$INSTANCE.reloadSoundSystem();
    }

    /**
     * Adds the sounds of a list to the event {@code location}, made when there is none or the list replaces it. The event is found through
     * {@link #soundRegistry}; the game's engine plays an event by its own table, so sounds added to an event it knows are not heard.
     */
    public void loadSoundResource(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location, SoundList sounds) {
        SoundEventAccessor event = soundRegistry.getObject(location);
        if (event == null || sounds.canReplaceExisting()) {
            event = new SoundEventAccessor(location, sounds.getSubtitle());
            if (!sounds.canReplaceExisting() && mcc$sounds() == null) event.addSound(new GamesOwn(location));
            soundRegistry.add(event);
        }
        for (Sound sound : sounds.mcc$sounds(location.getNamespace())) {
            if (sound.getType() == Sound.Type.FILE) {
                var file = sound.getSoundAsOggLocation();
                if (net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(file.mcc$modern()).isEmpty()) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Sounds").warn("File {} does not exist, cannot add it to event {}", file, location);
                    continue;
                }
                event.addSound(sound);
            } else {
                event.addSound(new Nested(sound));
            }
        }
    }

    /** The game's own sounds of an event a mod added to before the game had them. */
    private final class GamesOwn implements ISoundEventAccessor<Sound> {
        private final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation event;

        GamesOwn(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation event) {
            this.event = event;
        }

        @Override
        public int getWeight() {
            SoundEventAccessor game = getAccessor(event);
            return game == null ? 0 : game.getWeight();
        }

        @Override
        public Sound cloneEntry() {
            SoundEventAccessor game = getAccessor(event);
            return game == null ? MISSING_SOUND : game.cloneEntry();
        }
    }

    /** An entry that names another event: one of that event's sounds, with this entry's volume and pitch on top. */
    private final class Nested implements ISoundEventAccessor<Sound> {
        private final Sound entry;

        Nested(Sound entry) {
            this.entry = entry;
        }

        @Override
        public int getWeight() {
            SoundEventAccessor event = soundRegistry.getObject(entry.getSoundLocation());
            return event == null ? 0 : event.getWeight();
        }

        @Override
        public Sound cloneEntry() {
            SoundEventAccessor event = soundRegistry.getObject(entry.getSoundLocation());
            if (event == null) return MISSING_SOUND;
            Sound picked = event.cloneEntry();
            return new Sound(picked.getSoundLocation().toString(), picked.getVolume() * entry.getVolume(), picked.getPitch() * entry.getPitch(),
                    entry.getWeight(), Sound.Type.FILE, picked.isStreaming() || entry.isStreaming());
        }
    }
}
