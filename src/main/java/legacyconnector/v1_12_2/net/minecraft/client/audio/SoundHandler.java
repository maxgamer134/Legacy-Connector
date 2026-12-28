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

    /** Phantom: the sound engine (redirected to {@link #mcc$get$sndManager}). */
    @Deprecated
    public SoundManager sndManager;

    public static SoundManager mcc$get$sndManager(SoundHandler h) {
        return SoundManager.mcc$INSTANCE;
    }

    /** The sound event of sounds.json with this name, or null when there is none. */
    public SoundEventAccessor getAccessor(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) {
        if (location == null) return null;
        return SoundEventAccessor.mcc$of(location, net.minecraft.client.Minecraft.getInstance().getSoundManager().getSoundEvent(
                org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.soundId(location.mcc$modern())));
    }

    /** Told about every sound that starts (with the legacy view of the sound and its event). */
    public void addListener(ISoundEventListener listener) {
        if (listener == null) return;
        net.minecraft.client.sounds.SoundEventListener modern = (sound, accessor, range) -> {
            var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.legacySoundId(sound.getIdentifier());
            var location = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath());
            listener.soundPlay(org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.legacy(sound), SoundEventAccessor.mcc$of(location, accessor));
        };
        if (listeners.putIfAbsent(listener, modern) == null) net.minecraft.client.Minecraft.getInstance().getSoundManager().addListener(modern);
    }

    public void removeListener(ISoundEventListener listener) {
        var modern = listener == null ? null : listeners.remove(listener);
        if (modern != null) net.minecraft.client.Minecraft.getInstance().getSoundManager().removeListener(modern);
    }

    /** Stops the sounds with this event name (all when empty) in the category (all when null). */
    public void stop(String sound, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category) {
        var id = sound == null || sound.isEmpty() ? null : net.minecraft.resources.Identifier.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(sound));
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
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(sound, 0);
    }

    public void playDelayedSound(ISound sound, int delay) {
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(sound, delay);
    }

    public boolean isSoundPlaying(ISound sound) {
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.isPlaying(sound);
    }

    public void stopSound(ISound sound) {
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.stop(sound);
    }

    public void stopSounds() {
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.paused = false;
        net.minecraft.client.Minecraft.getInstance().getSoundManager().stop();
    }

    public void pauseSounds() {
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.paused = true;
        net.minecraft.client.Minecraft.getInstance().getSoundManager().pause();
    }

    public void resumeSounds() {
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.paused = false;
        net.minecraft.client.Minecraft.getInstance().getSoundManager().resume();
    }

    /** Stops every sound and closes the engine, which lets go of its files; it starts again with the next resource reload. */
    public void unloadSounds() {
        SoundManager.mcc$INSTANCE.unloadSoundSystem();
    }

    public void setSoundLevel(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume) {
        net.minecraft.client.Minecraft.getInstance().options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.valueOf(category.name())).set((double) volume);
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
