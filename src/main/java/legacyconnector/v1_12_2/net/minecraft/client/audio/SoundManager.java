package legacyconnector.v1_12_2.net.minecraft.client.audio;

/**
 * The sound engine behind the sound handler. Sounds play through the game's engine; 1.12's paulscode sound system ({@code sndSystem}) is
 * emulated for mods that drive raw sources by name: a source made from a URL streams through the game's engine.
 */
public class SoundManager {
    public static final SoundManager mcc$INSTANCE = new SoundManager(SoundHandler.mcc$INSTANCE, null);

    public final SoundHandler sndHandler;

    /** 1.12: true once the sound system started; the game's engine plays sounds when mods run. Mods find it as the one boolean field. */
    public boolean loaded = true;

    /** Restarts the sound engine (mods call it after adding sounds); the modern sound manager reloads its engine. */
    public void reloadSoundSystem() {
        try {
            net.minecraft.client.Minecraft.getInstance().getSoundManager().reload();
        } catch (RuntimeException | LinkageError e) {
            // no client sound engine
        }
    }

    /**
     * Stops every sound and closes the engine, which lets go of its files. {@link #loaded} stays as it is: the game starts its engine again
     * with its next resource reload, and nothing would set the flag back then.
     */
    public void unloadSoundSystem() {
        sndSystem.cleanup();
        try {
            net.minecraft.client.Minecraft.getInstance().getSoundManager().destroy();
        } catch (RuntimeException | LinkageError e) {
            // no client sound engine
        }
    }

    /** Whether the game's sound engine is closed. */
    boolean mcc$unloaded() {
        try {
            Object engine = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(net.minecraft.client.sounds.SoundManager.class,
                    net.minecraft.client.Minecraft.getInstance().getSoundManager(), "soundEngine");
            return engine instanceof net.minecraft.client.sounds.SoundEngine e
                    && !org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(net.minecraft.client.sounds.SoundEngine.class, e, "loaded");
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** 1.8.9: how loud the sound plays: its volume times its file's, at most 1, times the player's setting for the category (none for the master). */
    public float getNormalizedVolume(ISound sound, Sound entry, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category) {
        double volume = (double) sound.getVolume() * (double) entry.getVolume();
        float setting = category == null || category == legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.MASTER ? 1.0F
                : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(null).getSoundLevel(category);
        return (float) Math.max(0.0D, Math.min(1.0D, volume)) * setting;
    }

    /** The paulscode sound system as mods reach it by reflection (named sources). */
    public final SoundSystemStarterThread sndSystem = new SoundSystemStarterThread();

    /** Phantom: the legacy sounds playing now, by sound (live: mods keep the map). */
    @Deprecated
    public java.util.Map<ISound, String> invPlayingSounds;

    public static java.util.Map<ISound, String> mcc$get$invPlayingSounds(SoundManager m) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return new java.util.HashMap<>();
        return new org.kylebeep.legacyconnector.core.client.LiveMap<>(org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122::playing,
                org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122::source, org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122::takeOut);
    }

    /** This and the setters below do nothing: the modern sound engine has these lists itself, and a mod cannot put others in their place. */
    public static void mcc$set$invPlayingSounds(SoundManager m, java.util.Map<ISound, String> value) {
    }

    /** Phantom: the same sounds by source name (1.12's {@code playingSounds}, the map {@link #invPlayingSounds} is the inverse of), a live view; the game alone adds sounds, a mod can take one out. */
    @Deprecated
    public java.util.Map<String, ISound> playingSounds;

    public static java.util.Map<String, ISound> mcc$get$playingSounds(SoundManager m) {
        // read anew each time: a mod keeps the map and looks for its sounds in it later
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> {
            java.util.Map<String, ISound> out = new java.util.HashMap<>();
            mcc$get$invPlayingSounds(m).forEach((sound, source) -> out.put(source, sound));
            return out;
        }, (source, sound) -> {}, source -> mcc$get$invPlayingSounds(m).values().remove(source));
    }

    public static void mcc$set$playingSounds(SoundManager m, java.util.Map<String, ISound> value) {
    }

    /** Phantom: the game settings (the volumes). */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings options;

    public static legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings mcc$get$options(SoundManager m) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    public static void mcc$set$options(SoundManager m, legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings value) {
    }

    /** Phantom: the source names of {@link #playingSounds} by category; a snapshot. */
    @Deprecated
    private com.google.common.collect.Multimap<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, String> categorySounds;

    public static com.google.common.collect.Multimap<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, String> mcc$get$categorySounds(SoundManager m) {
        com.google.common.collect.Multimap<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, String> out = com.google.common.collect.HashMultimap.create();
        mcc$get$invPlayingSounds(m).forEach((sound, source) -> out.put(sound.getCategory(), source));
        return out;
    }

    public static void mcc$set$categorySounds(SoundManager m, com.google.common.collect.Multimap<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, String> value) {
    }

    /** Phantom: the sounds of {@link #playingSounds} that move; a snapshot (the game ticks them until they are stopped). */
    @Deprecated
    private java.util.List<ITickableSound> tickableSounds;

    public static java.util.List<ITickableSound> mcc$get$tickableSounds(SoundManager m) {
        java.util.List<ITickableSound> out = new java.util.ArrayList<>();
        for (ISound sound : mcc$get$invPlayingSounds(m).keySet()) if (sound instanceof ITickableSound ticking) out.add(ticking);
        return out;
    }

    public static void mcc$set$tickableSounds(SoundManager m, java.util.List<ITickableSound> value) {
    }

    /** Phantom: the sounds that wait for their start, with the engine tick they start at; live, a sound taken out does not start. */
    @Deprecated
    private java.util.Map<ISound, Integer> delayedSounds;

    public static java.util.Map<ISound, Integer> mcc$get$delayedSounds(SoundManager m) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return new java.util.HashMap<>();
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.delayed();
    }

    public static void mcc$set$delayedSounds(SoundManager m, java.util.Map<ISound, Integer> value) {
    }

    /** Phantom: the engine tick up to which a started sound counts as playing, by source name; a snapshot. */
    @Deprecated
    private java.util.Map<String, Integer> playingSoundsStopTime;

    public static java.util.Map<String, Integer> mcc$get$playingSoundsStopTime(SoundManager m) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return new java.util.HashMap<>();
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.stopTimes();
    }

    public static void mcc$set$playingSoundsStopTime(SoundManager m, java.util.Map<String, Integer> value) {
    }

    /** Phantom: the source names of the sounds that are paused; a snapshot: the engine pauses all it plays or none. */
    @Deprecated
    private java.util.List<String> pausedChannels;

    public static java.util.List<String> mcc$get$pausedChannels(SoundManager m) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return new java.util.ArrayList<>();
        var mc = net.minecraft.client.Minecraft.getInstance();
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.paused || mc != null && mc.isPaused() ? new java.util.ArrayList<>(mcc$get$playingSounds(m).keySet()) : new java.util.ArrayList<>();
    }

    public static void mcc$set$pausedChannels(SoundManager m, java.util.List<String> value) {
    }

    public SoundManager(SoundHandler handler, legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings options) {
        this.sndHandler = handler;
    }

    public void playSound(ISound sound) {
        sndHandler.playSound(sound);
    }

    public void playDelayedSound(ISound sound, int delay) {
        sndHandler.playDelayedSound(sound, delay);
    }

    public boolean isSoundPlaying(ISound sound) {
        return sndHandler.isSoundPlaying(sound);
    }

    public void stopSound(ISound sound) {
        sndHandler.stopSound(sound);
    }

    public void stopAllSounds() {
        sndHandler.stopSounds();
    }

    public void pauseAllSounds() {
        sndHandler.pauseSounds();
    }

    public void resumeAllSounds() {
        sndHandler.resumeSounds();
    }

    public void setVolume(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume) {
        sndHandler.setSoundLevel(category, volume);
    }

    /** The volume slider of a category; the master volume is the listener's and counts as 1 here. */
    private float getVolume(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category) {
        return category != null && category != legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.MASTER ? mcc$get$options(this).getSoundLevel(category) : 1.0F;
    }

    /** A URL that reads a file of the resource packs (for sources made in {@link #sndSystem}). */
    private static java.net.URL getURLForSoundResource(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) {
        try {
            return new java.net.URL(null, "mcsounddomain:" + location.getNamespace() + ":" + location.getPath(), new java.net.URLStreamHandler() {
                @Override
                protected java.net.URLConnection openConnection(java.net.URL url) {
                    return new java.net.URLConnection(url) {
                        @Override
                        public void connect() {
                        }

                        @Override
                        public java.io.InputStream getInputStream() throws java.io.IOException {
                            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
                        }
                    };
                }
            });
        } catch (java.net.MalformedURLException e) {
            throw new IllegalArgumentException(String.valueOf(location), e);
        }
    }

    /** 1.12's paulscode sound system (it extends paulscode's {@code SoundSystem}, which mods cast {@code sndSystem} to): sources by name. */
    public static class SoundSystemStarterThread extends legacyconnector.v1_12_2.paulscode.sound.SoundSystem {
        /** Also takes the names of {@link SoundManager#playingSounds}: those sounds play in the game's engine, not in the emulated sound system. */
        @Override
        public void setPitch(String sourcename, float value) {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
                    && org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.setPitch(sourcename, value)) return;
            super.setPitch(sourcename, value);
        }
    }
}
