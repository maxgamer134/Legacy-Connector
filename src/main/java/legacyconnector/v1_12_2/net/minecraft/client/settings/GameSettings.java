package legacyconnector.v1_12_2.net.minecraft.client.settings;

/**
 * 1.12.2 options as a view over the modern ones: the fields mods read are phantoms answered from {@code Minecraft.options} (a few can be
 * set too); the key bindings wrap the game's own key mappings.
 */
public class GameSettings {
    /**
     * 1.12's options file (private there): mods read it by reflection for settings of their own kept in it (PotionCore reads its key
     * bindings' inverted flags). It is the game's options.txt, which holds the same {@code name:value} lines.
     */
    private java.io.File optionsFile = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("options.txt").toFile();
    @Deprecated
    public int thirdPersonView;
    @Deprecated
    /** Whether usage statistics are sent (the layer never sends any: the setting only reads back what was set). */
    public boolean snooperEnabled = true;
    /** 1.12's free debug camera switch (the F3+C view): kept for mods that read it. */
    public boolean debugCamEnable;
    public boolean fancyGraphics;
    @Deprecated
    /** The skin layers the player has switched on. */
    public java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts> getModelParts() {
        java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts> out =
                java.util.EnumSet.noneOf(legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts.class);
        var options = net.minecraft.client.Minecraft.getInstance().options;
        for (var part : legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts.values()) {
            if (options.isModelPartEnabled(part.mcc$modern())) out.add(part);
        }
        return out;
    }

    /** The private set of the skin layers switched on (Customizable Player Models reads it by reflection each time it syncs): the game's own options. */
    public static java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts> mcc$get$setModelParts(GameSettings s) {
        return s.getModelParts();
    }

    public static void mcc$set$setModelParts(GameSettings s, java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts> parts) {
        for (var part : legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts.values()) {
            if (s.getModelParts().contains(part) != parts.contains(part)) s.setModelPartEnabled(part, parts.contains(part));
        }
    }

    /** Switches one skin layer and tells the server, so other players see it too. */
    public void setModelPartEnabled(legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts part, boolean enable) {
        net.minecraft.client.Minecraft.getInstance().options.toggleModelPart(part.mcc$modern(), enable);
    }

    public void switchModelPartEnabled(legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts part) {
        setModelPartEnabled(part, !net.minecraft.client.Minecraft.getInstance().options.isModelPartEnabled(part.mcc$modern()));
    }

    /** Sends the settings a server knows (language, view distance, chat, skin layers, main hand); nothing outside a world. */
    public void sendSettingsToServer() {
        net.minecraft.client.Minecraft.getInstance().options.broadcastOptions();
    }

    public boolean advancedItemTooltips;
    @Deprecated
    public int particleSetting;
    @Deprecated
    public boolean showDebugInfo;
    @Deprecated
    public boolean hideGUI;
    @Deprecated
    public int mipmapLevels;
    @Deprecated
    public String language;
    @Deprecated
    public boolean anaglyph;
    @Deprecated
    public float fovSetting;
    @Deprecated
    public float gammaSetting;
    @Deprecated
    public int renderDistanceChunks;
    @Deprecated
    public boolean touchscreen;
    @Deprecated
    public int guiScale;
    @Deprecated
    public boolean forceUnicodeFont;
    @Deprecated
    public boolean invertMouse;
    @Deprecated
    public float mouseSensitivity;
    @Deprecated
    public boolean smoothCamera;
    @Deprecated
    public int ambientOcclusion;
    @Deprecated
    public int attackIndicator;
    @Deprecated
    public boolean chatLinksPrompt;
    @Deprecated
    public boolean reducedDebugInfo;
    @Deprecated
    public boolean viewBobbing;
    @Deprecated
    public float chatOpacity;
    @Deprecated
    public boolean fboEnable;
    @Deprecated
    public boolean useVbo;
    @Deprecated
    public boolean autoJump;
    @Deprecated
    public boolean heldItemTooltips;
    @Deprecated
    public boolean entityShadows;
    @Deprecated
    public boolean enableVsync;
    @Deprecated
    public boolean fullScreen;
    @Deprecated
    public int limitFramerate;
    @Deprecated
    public float chatScale;
    @Deprecated
    public float chatWidth;
    @Deprecated
    public boolean showSubtitles;
    @Deprecated
    public boolean hideServerAddress;
    @Deprecated
    public boolean pauseOnLostFocus;

    public KeyBinding keyBindForward = key(o -> o.keyUp);
    public KeyBinding keyBindLeft = key(o -> o.keyLeft);
    public KeyBinding keyBindBack = key(o -> o.keyDown);
    public KeyBinding keyBindRight = key(o -> o.keyRight);
    public KeyBinding keyBindJump = key(o -> o.keyJump);
    public KeyBinding keyBindSneak = key(o -> o.keyShift);
    public KeyBinding keyBindSprint = key(o -> o.keySprint);
    public KeyBinding keyBindInventory = key(o -> o.keyInventory);
    public KeyBinding keyBindSwapHands = key(o -> o.keySwapOffhand);
    public KeyBinding keyBindDrop = key(o -> o.keyDrop);
    public KeyBinding keyBindUseItem = key(o -> o.keyUse);
    public KeyBinding keyBindAttack = key(o -> o.keyAttack);
    public KeyBinding keyBindPickBlock = key(o -> o.keyPickItem);
    public KeyBinding keyBindChat = key(o -> o.keyChat);
    public KeyBinding keyBindPlayerList = key(o -> o.keyPlayerList);
    public KeyBinding keyBindCommand = key(o -> o.keyCommand);
    public KeyBinding keyBindScreenshot = key(o -> o.keyScreenshot);
    public KeyBinding keyBindTogglePerspective = key(o -> o.keyTogglePerspective);
    public KeyBinding keyBindSmoothCamera = key(o -> o.keySmoothCamera);
    public KeyBinding keyBindFullscreen = key(o -> o.keyFullscreen);
    public KeyBinding keyBindSpectatorOutlines = key(o -> o.keySpectatorOutlines);
    public KeyBinding keyBindAdvancements = key(o -> o.keyAdvancements);
    public KeyBinding keyBindSaveToolbar = key(o -> o.keySaveHotbarActivator);
    public KeyBinding keyBindLoadToolbar = key(o -> o.keyLoadHotbarActivator);
    public KeyBinding[] keyBindsHotbar = hotbar();

    private final org.kylebeep.legacyconnector.core.client.KeyArray<KeyBinding> mcc$keyBindings =
            new org.kylebeep.legacyconnector.core.client.KeyArray<>(mcc$gameKeys(this), KeyBinding::mcc$registeredCount, KeyBinding::mcc$registered);
    // Phantoms: 1.8.9's four keys of the Twitch stream. There is no stream, so the controls screen does not list them (they are not in
    // keyBindings either); each is made when a mod asks for it.
    private KeyBinding mcc$keyBindStreamStartStop, mcc$keyBindStreamPauseUnpause, mcc$keyBindStreamCommercials, mcc$keyBindStreamToggleMic;
    @Deprecated
    public KeyBinding keyBindStreamStartStop;

    public static KeyBinding mcc$get$keyBindStreamStartStop(GameSettings s) {
        if (s.mcc$keyBindStreamStartStop == null) s.mcc$keyBindStreamStartStop = new KeyBinding("key.streamStartStop", 64, "key.categories.stream");
        return s.mcc$keyBindStreamStartStop;
    }

    public static void mcc$set$keyBindStreamStartStop(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamStartStop = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamPauseUnpause;

    public static KeyBinding mcc$get$keyBindStreamPauseUnpause(GameSettings s) {
        if (s.mcc$keyBindStreamPauseUnpause == null) s.mcc$keyBindStreamPauseUnpause = new KeyBinding("key.streamPauseUnpause", 65, "key.categories.stream");
        return s.mcc$keyBindStreamPauseUnpause;
    }

    public static void mcc$set$keyBindStreamPauseUnpause(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamPauseUnpause = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamCommercials;

    public static KeyBinding mcc$get$keyBindStreamCommercials(GameSettings s) {
        if (s.mcc$keyBindStreamCommercials == null) s.mcc$keyBindStreamCommercials = new KeyBinding("key.streamCommercial", 0, "key.categories.stream");
        return s.mcc$keyBindStreamCommercials;
    }

    public static void mcc$set$keyBindStreamCommercials(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamCommercials = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamToggleMic;

    public static KeyBinding mcc$get$keyBindStreamToggleMic(GameSettings s) {
        if (s.mcc$keyBindStreamToggleMic == null) s.mcc$keyBindStreamToggleMic = new KeyBinding("key.streamToggleMic", 0, "key.categories.stream");
        return s.mcc$keyBindStreamToggleMic;
    }

    public static void mcc$set$keyBindStreamToggleMic(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamToggleMic = value;
    }

    /** All bindings: the game's and the ones mods registered. */
    @Deprecated
    public KeyBinding[] keyBindings;

    private static net.minecraft.client.Minecraft mc() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    private static KeyBinding key(java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> get) {
        try {
            return KeyBinding.mcc$vanilla(get.apply(mc().options));
        } catch (RuntimeException | LinkageError e) {
            return new KeyBinding("key.legacy.unbound", 0, "key.categories.misc");
        }
    }

    private static KeyBinding[] hotbar() {
        KeyBinding[] out = new KeyBinding[9];
        for (int i = 0; i < 9; i++) {
            final int slot = i;
            out[i] = key(o -> o.keyHotbarSlots[slot]);
        }
        return out;
    }

    /** 1.8.9's "Alternate Blocks" option (random models of a block). The modern game always uses them; this reads back what was set. */
    public boolean allowBlockAlternatives = true;
    /** Phantom: whether the title screen shows Realms news and invites, the modern option of the same name. */
    @Deprecated
    public boolean realmsNotifications;

    public static boolean mcc$get$realmsNotifications(GameSettings s) {
        try {
            return mc().options.realmsNotifications().get();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static void mcc$set$realmsNotifications(GameSettings s, boolean value) {
        try {
            mc().options.realmsNotifications().set(value);
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** Phantom: the tutorial step the options hold, the modern option of the same name ({@link #mcc$get$tutorialStep}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps tutorialStep;

    public static legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps mcc$get$tutorialStep(GameSettings s) {
        return legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps.getTutorial(
                org.kylebeep.legacyconnector.v1_12_2.client.Tutorials1122.currentStep());
    }

    /** Sets the option (saved with the options, as 1.12.2 did when it next wrote them). */
    public static void mcc$set$tutorialStep(GameSettings s, legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps v) {
        try {
            org.kylebeep.legacyconnector.v1_12_2.client.Tutorials1122.setOption(v == null ? "none" : v.getName());
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /**
     * Phantom: the resource packs the player chose, by name ({@link #mcc$get$resourcePacks}): the game's selected packs in its order, a pack
     * file by its file name (as {@code ResourcePackRepository.Entry.getResourcePackName()} gives it), without the packs the game always
     * loads (the vanilla assets, the mods' resources), which 1.12.2 did not list either.
     */
    @Deprecated
    public java.util.List<String> resourcePacks;

    /** A live view: 1.12.2 mods take names out of the list in place. */
    public static java.util.List<String> mcc$get$resourcePacks(GameSettings s) {
        try {
            if (mc().options.resourcePacks != null) {
                var repo = mc().getResourcePackRepository();
                return new org.kylebeep.legacyconnector.v1_12_2.client.ChosenPacks1122(() -> mc().options.resourcePacks, id -> {
                    var pack = repo.getPack(id);
                    return pack != null && pack.isRequired();
                }, name -> repo.getPack("file/" + name) != null ? "file/" + name : name);
            }
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
        return new java.util.ArrayList<>();
    }

    /** Sets the chosen packs by name (applied at the next resource reload, as in 1.12.2); the packs the game always loads stay. */
    public static void mcc$set$resourcePacks(GameSettings s, java.util.List<String> names) {
        try {
            var repo = mc().getResourcePackRepository();
            java.util.List<String> ids = new java.util.ArrayList<>();
            for (String id : mc().options.resourcePacks) {
                var pack = repo.getPack(id);
                if (pack != null && pack.isRequired()) ids.add(id);
            }
            if (names != null) {
                var always = java.util.Set.copyOf(ids);
                for (String name : names) {
                    String id = repo.getPack("file/" + name) != null ? "file/" + name : name;
                    // a name may be there twice for a moment: two entries change places one after the other
                    if (!always.contains(id)) ids.add(id);
                }
            }
            mc().options.resourcePacks = ids;
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** Phantom: the chosen packs made for another version ({@link #mcc$get$incompatibleResourcePacks}), by name as in {@link #resourcePacks}. */
    @Deprecated
    public java.util.List<String> incompatibleResourcePacks;

    /** A live view: 1.12.2 mods clear the list and add to it before they save the options. */
    public static java.util.List<String> mcc$get$incompatibleResourcePacks(GameSettings s) {
        java.util.List<String> ids;
        try {
            ids = mc().options.incompatibleResourcePacks;
        } catch (RuntimeException | LinkageError e) {
            ids = null; // options not available (dedicated server)
        }
        return ids == null ? new java.util.ArrayList<>() : new org.kylebeep.legacyconnector.v1_12_2.client.PackNames1122(ids);
    }

    public static void mcc$set$incompatibleResourcePacks(GameSettings s, java.util.List<String> names) {
        try {
            java.util.List<String> ids = new java.util.ArrayList<>();
            if (names != null) new org.kylebeep.legacyconnector.v1_12_2.client.PackNames1122(ids).addAll(names);
            mc().options.incompatibleResourcePacks = ids;
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** Phantom: what the narrator reads (0 nothing, 1 all, 2 chat, 3 system: the modern option has the same four). */
    @Deprecated
    public int narrator;

    public static int mcc$get$narrator(GameSettings s) {
        try {
            return mc().options.narrator().get().getId();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** Writing 1.12.2's field announced nothing, so the option's value is written without its listener, which would speak and show a toast. */
    public static void mcc$set$narrator(GameSettings s, int v) {
        try {
            org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.OptionInstance.class, mc().options.narrator(), "value",
                    net.minecraft.client.NarratorStatus.byId(v));
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** Whether network connections use the system's own transport (epoll on Linux). */
    public boolean isUsingNativeTransport() {
        try {
            return mc().options.useNativeTransport();
        } catch (RuntimeException | LinkageError e) {
            return true; // 1.12.2's default
        }
    }

    /** The mipmap level changed: the block textures and models are made anew when the options screen closes ({@link #onGuiClosed}). */
    private boolean needsBlockModelRefresh;

    /** An options screen closed. 1.12.2 reloaded the block models here after another mipmap level; the modern game reloads all resources for that. */
    public void onGuiClosed() {
        if (!needsBlockModelRefresh) return;
        needsBlockModelRefresh = false;
        try {
            mc().updateMaxMipLevel(mc().options.mipmapLevels().get());
            legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.instance().refreshResources();
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static int mcc$get$thirdPersonView(GameSettings s) {
        try {
            var o = mc().options;
            return o.getCameraType().ordinal();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$thirdPersonView(GameSettings s, int v) {
        try {
            var o = mc().options;
            o.setCameraType(net.minecraft.client.CameraType.values()[Math.floorMod(v, 3)]);
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static boolean mcc$get$fancyGraphics(GameSettings s) {
        try {
            var o = mc().options;
            return o.graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$fancyGraphics(GameSettings s, boolean v) {
        try {
            var o = mc().options;
            // a save and restore of the field keeps Fabulous (LegacyOptionValues)
            o.graphicsMode().set(net.minecraft.client.GraphicsStatus.byId(
                    org.kylebeep.legacyconnector.v1_12_2.client.LegacyOptionValues.graphicsMode(v, o.graphicsMode().get().getId())));
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static boolean mcc$get$advancedItemTooltips(GameSettings s) {
        try {
            var o = mc().options;
            return o.advancedItemTooltips;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$advancedItemTooltips(GameSettings s, boolean v) {
        try {
            var o = mc().options;
            o.advancedItemTooltips = v;
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static int mcc$get$particleSetting(GameSettings s) {
        try {
            var o = mc().options;
            return o.particles().get().getId();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$particleSetting(GameSettings s, int v) {
        try {
            var o = mc().options;
            o.particles().set(net.minecraft.client.ParticleStatus.byId(v));
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static boolean mcc$get$showDebugInfo(GameSettings s) {
        try {
            var mc = mc();
            return mc.getDebugOverlay().showDebugScreen();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$showDebugInfo(GameSettings s, boolean v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.core.client.DebugScreen.show(v);
    }

    public static boolean mcc$get$hideGUI(GameSettings s) {
        try {
            var o = mc().options;
            return o.hideGui;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$hideGUI(GameSettings s, boolean v) {
        try {
            var o = mc().options;
            o.hideGui = v;
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static int mcc$get$mipmapLevels(GameSettings s) {
        try {
            var o = mc().options;
            return o.mipmapLevels().get();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$mipmapLevels(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.MIPMAPS, v);
    }

    public static String mcc$get$language(GameSettings s) {
        try {
            var o = mc().options;
            return o.languageCode;
        } catch (RuntimeException | LinkageError e) {
            return "en_us";
        }
    }

    public static void mcc$set$language(GameSettings s, String v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.language(v);
    }

    public static boolean mcc$get$anaglyph(GameSettings s) {
        return false;
    }

    public static void mcc$set$anaglyph(GameSettings s, boolean v) {
        // the modern game has no such option
    }

    public static float mcc$get$fovSetting(GameSettings s) {
        try {
            var o = mc().options;
            return (float) (int) o.fov().get();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    public static void mcc$set$fovSetting(GameSettings s, float v) {
        try {
            var o = mc().options;
            o.fov().set(org.kylebeep.legacyconnector.v1_12_2.client.LegacyOptionValues.fov(v)); // out of range: the option logs and resets to 70
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** The brightness, 0 to 1 for the player and anything for a mod: 100 sees in the dark, see OldOptions. */
    public static float mcc$get$gammaSetting(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.gamma();
    }

    public static void mcc$set$gammaSetting(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.gamma(v);
    }

    /** Phantom: the window width of options.txt. */
    @Deprecated
    public int overrideWidth;

    public static int mcc$get$overrideWidth(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_WIDTH, 0);
    }

    public static void mcc$set$overrideWidth(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_WIDTH, v);
    }

    /** Phantom: the window height of options.txt. */
    @Deprecated
    public int overrideHeight;

    public static int mcc$get$overrideHeight(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_HEIGHT, 0);
    }

    public static void mcc$set$overrideHeight(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_HEIGHT, v);
    }

    /** Phantom: the address of the last direct connection. */
    @Deprecated
    public String lastServer;

    public static String mcc$get$lastServer(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.lastServer();
    }

    public static void mcc$set$lastServer(GameSettings s, String v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.lastServer(v);
    }

    public static int mcc$get$renderDistanceChunks(GameSettings s) {
        try {
            var o = mc().options;
            return o.getEffectiveRenderDistance();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$renderDistanceChunks(GameSettings s, int v) {
        try {
            mc().options.renderDistance().set(Math.max(2, Math.min(32, v)));
        } catch (RuntimeException | LinkageError e) {
            // no client options (a server)
        }
    }

    public static boolean mcc$get$touchscreen(GameSettings s) {
        try {
            var o = mc().options;
            return o.touchscreen().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$touchscreen(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.TOUCHSCREEN, v);
    }

    public static int mcc$get$guiScale(GameSettings s) {
        return mcc$legacyGuiScale();
    }

    /** The GUI scale legacy code sees: its own last write of the field until that reaches the game's option, else the option (see LegacyGuiScale). */
    public static int mcc$legacyGuiScale() {
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacyGuiScale.read(GameSettings::mcc$modernGuiScale);
    }

    private static int mcc$modernGuiScale() {
        try {
            return mc().options.guiScale().get();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /**
     * 1.12's field was plain data (the scale applied at the next resize; mods set it around their own computation and restore it). The modern option
     * resizes and rebuilds the open screen at once, which re-entered the writing screen's initGui (Botania's Lexica Botania, #470): the write is
     * visible to legacy reads now and reaches the option once, on the next render-thread task, only if it still differs then.
     */
    public static void mcc$set$guiScale(GameSettings s, int v) {
        try {
            org.kylebeep.legacyconnector.v1_12_2.client.LegacyGuiScale.writeDeferred(v, GameSettings::mcc$modernGuiScale, value -> {
                try {
                    mc().options.guiScale().set(value);
                } catch (RuntimeException | LinkageError e) {
                    // an option the game refuses stays as it was
                }
            });
        } catch (RuntimeException | LinkageError e) {
            // no client options (a server)
        }
    }

    public static boolean mcc$get$forceUnicodeFont(GameSettings s) {
        try {
            var o = mc().options;
            return o.forceUnicodeFont().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$forceUnicodeFont(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.UNICODE_FONT, v);
    }

    public static boolean mcc$get$invertMouse(GameSettings s) {
        try {
            var o = mc().options;
            return o.invertYMouse().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$invertMouse(GameSettings s, boolean v) {
        try {
            mc().options.invertYMouse().set(v);
        } catch (RuntimeException | LinkageError e) {
            // no client options (a server)
        }
    }

    public static float mcc$get$mouseSensitivity(GameSettings s) {
        try {
            var o = mc().options;
            return o.sensitivity().get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    /** Same range in both versions (0 to 1, 0.5 by default). */
    public static void mcc$set$mouseSensitivity(GameSettings s, float v) {
        try {
            mc().options.sensitivity().set((double) Math.max(0.0F, Math.min(1.0F, v)));
        } catch (RuntimeException | LinkageError e) {
            // no client options (a server)
        }
    }

    public static boolean mcc$get$smoothCamera(GameSettings s) {
        try {
            var o = mc().options;
            return o.smoothCamera;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$smoothCamera(GameSettings s, boolean v) {
        try {
            var o = mc().options;
            o.smoothCamera = v;
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    /** 1.12: 0 off, 1 minimum, 2 maximum; the modern option is on or off, see OldOptions. */
    public static int mcc$get$ambientOcclusion(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion();
    }

    public static void mcc$set$ambientOcclusion(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion(v);
    }

    public static int mcc$get$attackIndicator(GameSettings s) {
        try {
            var o = mc().options;
            return o.attackIndicator().get().getId();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$attackIndicator(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.ATTACK_INDICATOR, v);
    }

    public static boolean mcc$get$chatLinksPrompt(GameSettings s) {
        try {
            var o = mc().options;
            return o.chatLinksPrompt().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$chatLinksPrompt(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS_PROMPT, v);
    }

    /** Phantom: whether web links in chat (and in mods' books) are clickable, the modern option. */
    @Deprecated
    public boolean chatLinks;

    public static boolean mcc$get$chatLinks(GameSettings s) {
        try {
            return mc().options.chatLinks().get();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static void mcc$set$chatLinks(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS, v);
    }

    public static boolean mcc$get$reducedDebugInfo(GameSettings s) {
        try {
            var o = mc().options;
            return o.reducedDebugInfo().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$reducedDebugInfo(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.REDUCED_DEBUG_INFO, v);
    }

    public static boolean mcc$get$viewBobbing(GameSettings s) {
        try {
            var o = mc().options;
            return o.bobView().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$viewBobbing(GameSettings s, boolean v) {
        try {
            var o = mc().options;
            o.bobView().set(v);
        } catch (RuntimeException | LinkageError e) {
            // options not available (dedicated server)
        }
    }

    public static float mcc$get$chatOpacity(GameSettings s) {
        try {
            var o = mc().options;
            return o.chatOpacity().get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    public static void mcc$set$chatOpacity(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_OPACITY, v);
    }

    public static boolean mcc$get$fboEnable(GameSettings s) {
        return true;
    }

    public static void mcc$set$fboEnable(GameSettings s, boolean v) {
        // the modern game has no such option
    }

    public static boolean mcc$get$useVbo(GameSettings s) {
        return true;
    }

    public static void mcc$set$useVbo(GameSettings s, boolean v) {
        // the modern game has no such option
    }

    public static boolean mcc$get$autoJump(GameSettings s) {
        try {
            var o = mc().options;
            return o.autoJump().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$autoJump(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.AUTO_JUMP, v);
    }

    public static boolean mcc$get$heldItemTooltips(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.heldItemNames();
    }

    public static void mcc$set$heldItemTooltips(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.heldItemNames(v);
    }

    public static boolean mcc$get$entityShadows(GameSettings s) {
        try {
            var o = mc().options;
            return o.entityShadows().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$entityShadows(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.ENTITY_SHADOWS, v);
    }

    public static boolean mcc$get$enableVsync(GameSettings s) {
        try {
            var o = mc().options;
            return o.enableVsync().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$enableVsync(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.VSYNC, v);
    }

    public static boolean mcc$get$fullScreen(GameSettings s) {
        try {
            var o = mc().options;
            return o.fullscreen().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$fullScreen(GameSettings s, boolean v) {
        // 1.12.2 wrote down with it what Minecraft.toggleFullscreen had done; writing it changed no window
    }

    public static int mcc$get$limitFramerate(GameSettings s) {
        try {
            var o = mc().options;
            return o.framerateLimit().get();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$limitFramerate(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.FRAMERATE, v);
    }

    public static float mcc$get$chatScale(GameSettings s) {
        try {
            var o = mc().options;
            return o.chatScale().get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    public static void mcc$set$chatScale(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_SCALE, v);
    }

    public static float mcc$get$chatWidth(GameSettings s) {
        try {
            var o = mc().options;
            return o.chatWidth().get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    public static void mcc$set$chatWidth(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_WIDTH, v);
    }

    public static boolean mcc$get$showSubtitles(GameSettings s) {
        try {
            var o = mc().options;
            return o.showSubtitles().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$showSubtitles(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.SUBTITLES, v);
    }

    public static boolean mcc$get$hideServerAddress(GameSettings s) {
        try {
            var o = mc().options;
            return o.hideServerAddress;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$hideServerAddress(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.HIDE_SERVER_ADDRESS, v);
    }

    public static boolean mcc$get$pauseOnLostFocus(GameSettings s) {
        try {
            var o = mc().options;
            return o.pauseOnLostFocus;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$pauseOnLostFocus(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.PAUSE_ON_LOST_FOCUS, v);
    }

    public static KeyBinding[] mcc$get$keyBindings(GameSettings s) {
        return s.mcc$keyBindings.get();
    }

    /** Mods add their keys to the array themselves, the way before ClientRegistry: the new ones are registered. */
    public static void mcc$set$keyBindings(GameSettings s, KeyBinding[] keys) {
        if (keys != null) s.mcc$keyBindings.set(keys, KeyBinding::mcc$register);
    }

    /** The game's keys in the order of 1.12.2's constructor. */
    private static KeyBinding[] mcc$gameKeys(GameSettings s) {
        return org.apache.commons.lang3.ArrayUtils.addAll(new KeyBinding[] {
                s.keyBindAttack, s.keyBindUseItem, s.keyBindForward, s.keyBindLeft, s.keyBindBack, s.keyBindRight, s.keyBindJump, s.keyBindSneak, s.keyBindSprint,
                s.keyBindDrop, s.keyBindInventory, s.keyBindChat, s.keyBindPlayerList, s.keyBindPickBlock, s.keyBindCommand, s.keyBindScreenshot,
                s.keyBindTogglePerspective, s.keyBindSmoothCamera, s.keyBindFullscreen, s.keyBindSpectatorOutlines, s.keyBindSwapHands,
                s.keyBindSaveToolbar, s.keyBindLoadToolbar, s.keyBindAdvancements}, s.keyBindsHotbar);
    }

    /** Whether the binding's key (or mouse button) is held right now. */
    public static boolean isKeyDown(KeyBinding key) {
        return mcc$isKeyDown(key);
    }

    /** The underlying key poll, also usable when a legacy mixin's overwrite cannot handle a binding. */
    public static boolean mcc$isKeyDown(KeyBinding key) {
        int code = key.getKeyCode();
        if (code == 0 || code < 0 && org.kylebeep.legacyconnector.core.input.MouseButtons.fromLegacyBinding(code) < 0) return false;
        try {
            long window = mc().getWindow().getWindow();
            if (code < 0) return org.kylebeep.legacyconnector.core.input.MouseButtons.down(window, code + 100);
            int glfw = org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.toGlfw(code);
            return glfw > 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, glfw); // a code without a key: asking GLFW logs "Invalid key"
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The display name of an LWJGL 2 key code (mouse buttons are negative). */
    public static String getKeyDisplayString(int key) {
        if (key < 0) {
            return org.kylebeep.legacyconnector.core.input.MouseButtons.displayName(key + 100);
        }
        int glfw = org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.toGlfw(key);
        if (glfw <= 0) return "Key " + key;
        return com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(glfw).getDisplayName().getString();
    }

    /** The volume of a sound category (0-1, the master volume not included). */
    public float getSoundLevel(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category) {
        try {
            return mc().options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.valueOf(category.name()));
        } catch (RuntimeException | LinkageError e) {
            return 1.0F;
        }
    }

    /** Phantom: the volume per sound category, read from and written to the modern options (a map a mod changes in place is seen as well). */
    @Deprecated
    private java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, Float> soundLevels;

    public static java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, Float> mcc$get$soundLevels(GameSettings g) {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> {
            java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, Float> out =
                    new java.util.EnumMap<>(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.class);
            for (var c : legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.values()) out.put(c, g.getSoundLevel(c));
            return out;
        }, (c, volume) -> g.setSoundLevel(c, volume), c -> g.setSoundLevel(c, 1.0F)); // a category without an entry was at full volume
    }

    public static void mcc$set$soundLevels(GameSettings g, java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.SoundCategory, Float> levels) {
        if (levels == null) return;
        levels.forEach((c, v) -> {
            if (c != null && v != null) g.setSoundLevel(c, v);
        });
    }

    public void setSoundLevel(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume) {
        try {
            mc().options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.valueOf(category.name())).set((double) volume);
        } catch (RuntimeException | LinkageError e) {
            // no client options
        }
    }

    public void saveOptions() {
        try {
            mc().options.save();
        } catch (RuntimeException | LinkageError e) {
            // no client options
        }
    }

    /**
     * Reads options.txt again: a mod that puts a pack's own file in place before the first start calls it so the game takes those values. While mods
     * load the client is still being built, and the options would fail on the parts not made yet; the read then waits for the client thread.
     */
    public void loadOptions() {
        net.minecraft.client.Minecraft mc = mc();
        if (mc == null) return;
        if (!mc.isSameThread() || mc.getGpuWarnlistManager() == null || mc.getSoundManager() == null) mc.tell(() -> org.kylebeep.legacyconnector.core.client.OptionsFile.load(mc.options));
        else org.kylebeep.legacyconnector.core.client.OptionsFile.load(mc.options);
    }

    public void setOptionKeyBinding(KeyBinding key, int keyCode) {
        key.setKeyCode(keyCode);
        saveOptions();
    }

    // ------------------------------------------------------------------ area R2b: more options, the Options enum

    /** Phantoms answered from the game's options. */
    @Deprecated
    public boolean chatColours;
    @Deprecated
    public float chatHeightFocused;
    @Deprecated
    public float chatHeightUnfocused;
    @Deprecated
    public int clouds;
    @Deprecated
    public boolean showDebugProfilerChart;
    @Deprecated
    public boolean showLagometer;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide mainHand;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty difficulty;

    /** Phantom: which chat messages show (the game's chat visibility option). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility chatVisibility;

    public static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility mcc$get$chatVisibility(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility.FULL;
        return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility.mcc$of(net.minecraft.client.Minecraft.getInstance().options.chatVisibility().get());
    }

    public static void mcc$set$chatVisibility(GameSettings s, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility v) {
        if (v != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) net.minecraft.client.Minecraft.getInstance().options.chatVisibility().set(v.mcc$modern());
    }

    public static boolean mcc$get$chatColours(GameSettings s) {
        return Opt.bool(Options.CHAT_COLOR);
    }

    public static void mcc$set$chatColours(GameSettings s, boolean v) {
        Opt.setBool(Options.CHAT_COLOR, v);
    }

    public static float mcc$get$chatHeightFocused(GameSettings s) {
        return Opt.floatValue(Options.CHAT_HEIGHT_FOCUSED);
    }

    public static void mcc$set$chatHeightFocused(GameSettings s, float v) {
        Opt.setFloat(Options.CHAT_HEIGHT_FOCUSED, v);
    }

    public static float mcc$get$chatHeightUnfocused(GameSettings s) {
        return Opt.floatValue(Options.CHAT_HEIGHT_UNFOCUSED);
    }

    public static void mcc$set$chatHeightUnfocused(GameSettings s, float v) {
        Opt.setFloat(Options.CHAT_HEIGHT_UNFOCUSED, v);
    }

    /** The cloud mode in effect: none when the render distance is under 4 chunks (1.12's {@code shouldRenderClouds}). */
    public int shouldRenderClouds() {
        return mcc$get$renderDistanceChunks(this) >= 4 ? mcc$get$clouds(this) : 0;
    }

    /** 0 off, 1 fast, 2 fancy. */
    public static int mcc$get$clouds(GameSettings s) {
        try {
            return switch (mc().options.cloudStatus().get()) {
                case OFF -> 0;
                case FAST -> 1;
                default -> 2;
            };
        } catch (RuntimeException | LinkageError e) {
            return 2;
        }
    }

    public static void mcc$set$clouds(GameSettings s, int v) {
        try {
            mc().options.cloudStatus().set(v <= 0 ? net.minecraft.client.CloudStatus.OFF : v == 1 ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.FANCY);
        } catch (RuntimeException | LinkageError e) {
            // no client options
        }
    }

    public static boolean mcc$get$showDebugProfilerChart(GameSettings s) {
        try {
            return mc().getDebugOverlay().showProfilerChart();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static boolean mcc$get$showLagometer(GameSettings s) {
        try {
            return mc().getDebugOverlay().showFpsCharts();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide mcc$get$mainHand(GameSettings s) {
        try {
            return legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.mcc$of(mc().options.mainHand().get());
        } catch (RuntimeException | LinkageError e) {
            return legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT;
        }
    }

    public static void mcc$set$mainHand(GameSettings s, legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide v) {
        try {
            if (v != null) mc().options.mainHand().set(v.mcc$modern());
        } catch (RuntimeException | LinkageError e) {
            // no client options
        }
    }

    /** The difficulty of the world played in (the game keeps no client difficulty option any more). */
    public static legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty mcc$get$difficulty(GameSettings s) {
        try {
            var level = mc().level;
            return legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.mcc$of(level == null ? net.minecraft.world.Difficulty.NORMAL : level.getDifficulty());
        } catch (RuntimeException | LinkageError e) {
            return legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.NORMAL;
        }
    }

    /** The value of an on/off option. */
    public boolean getOptionOrdinalValue(Options option) {
        return Opt.bool(option);
    }

    /** Steps an option: on/off options flip, the others move to their next value. */
    public void setOptionValue(Options option, int value) {
        if (option.isBoolean()) {
            Opt.setBool(option, !Opt.bool(option));
        } else if (option == Options.RENDER_DISTANCE) {
            setOptionFloatValue(option, net.minecraft.util.Mth.clamp((float) (mcc$get$renderDistanceChunks(this) + value), option.getValueMin(), option.getValueMax()));
        } else {
            Opt.cycle(option, value);
        }
        saveOptions();
    }

    public float getOptionFloatValue(Options option) {
        return Opt.floatValue(option);
    }

    public void setOptionFloatValue(Options option, float value) {
        float before = option == Options.MIPMAP_LEVELS ? Opt.floatValue(option) : 0.0F;
        Opt.setFloat(option, value);
        if (option == Options.MIPMAP_LEVELS && before != Opt.floatValue(option)) needsBlockModelRefresh = true;
    }

    private static final String[] GUISCALES = {"options.guiScale.auto", "options.guiScale.small", "options.guiScale.normal", "options.guiScale.large"};
    private static final String[] PARTICLES = {"options.particles.all", "options.particles.decreased", "options.particles.minimal"};
    private static final String[] AMBIENT_OCCLUSIONS = {"options.ao.off", "options.ao.min", "options.ao.max"};
    private static final String[] CLOUDS_TYPES = {"options.off", "options.clouds.fast", "options.clouds.fancy"};
    private static final String[] ATTACK_INDICATORS = {"options.off", "options.attack.crosshair", "options.attack.hotbar"};
    private static final String[] NARRATOR_MODES = {"options.narrator.off", "options.narrator.all", "options.narrator.chat", "options.narrator.system"};

    private static String getTranslation(String[] keys, int value) {
        return mcc$words(org.kylebeep.legacyconnector.core.client.OldOptionTexts.pick(keys, value));
    }

    private static String mcc$words(String key) {
        return legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format(key);
    }

    /** The option's button text ("FOV: Normal", "Sensitivity: 100%", "Auto-Jump: ON"). */
    public String getKeyBinding(Options option) {
        String label = legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format(option.getTranslation()) + ": ";
        if (option.isBoolean()) return label + legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format(Opt.bool(option) ? "options.on" : "options.off");
        if (option.isFloat()) {
            float value = Opt.floatValue(option);
            return label + org.kylebeep.legacyconnector.core.client.OldOptionTexts.slider(option.name(), value, option.normalizeValue(value), option.getValueMax(), GameSettings::mcc$words,
                    fps -> legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("options.framerate", fps),
                    chunks -> legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("options.chunks", chunks));
        }
        return label + Opt.text(option);
    }

    /** The bridge between the legacy options and the game's. */
    private static final class Opt {
        private Opt() {}

        static net.minecraft.client.OptionInstance<Boolean> boolOption(Options option) {
            var o = mc().options;
            return switch (option) {
                case INVERT_MOUSE -> o.invertYMouse();
                case VIEW_BOBBING -> o.bobView();
                case CHAT_COLOR -> o.chatColors();
                case CHAT_LINKS -> o.chatLinks();
                case CHAT_LINKS_PROMPT -> o.chatLinksPrompt();
                case USE_FULLSCREEN -> o.fullscreen();
                case ENABLE_VSYNC -> o.enableVsync();
                case TOUCHSCREEN -> o.touchscreen();
                case FORCE_UNICODE_FONT -> o.forceUnicodeFont();
                case REDUCED_DEBUG_INFO -> o.reducedDebugInfo();
                case ENTITY_SHADOWS -> o.entityShadows();
                case SHOW_SUBTITLES -> o.showSubtitles();
                case REALMS_NOTIFICATIONS -> o.realmsNotifications();
                case AUTO_JUMP -> o.autoJump();
                default -> null;
            };
        }

        static boolean bool(Options option) {
            try {
                if (option == Options.FBO_ENABLE || option == Options.USE_VBO) return true;
                var o = boolOption(option);
                return o != null && o.get();
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        static void setBool(Options option, boolean value) {
            try {
                var o = boolOption(option);
                if (o != null) o.set(value);
            } catch (RuntimeException | LinkageError e) {
                // no client options
            }
        }

        static float floatValue(Options option) {
            try {
                var o = mc().options;
                return switch (option) {
                    case SENSITIVITY -> o.sensitivity().get().floatValue();
                    case FOV -> o.fov().get();
                    case GAMMA -> org.kylebeep.legacyconnector.core.client.OldOptions.gamma();
                    case RENDER_DISTANCE -> o.renderDistance().get();
                    case FRAMERATE_LIMIT -> o.framerateLimit().get();
                    case CHAT_OPACITY -> o.chatOpacity().get().floatValue();
                    case CHAT_SCALE -> o.chatScale().get().floatValue();
                    case CHAT_WIDTH -> o.chatWidth().get().floatValue();
                    case CHAT_HEIGHT_FOCUSED -> o.chatHeightFocused().get().floatValue();
                    case CHAT_HEIGHT_UNFOCUSED -> o.chatHeightUnfocused().get().floatValue();
                    case MIPMAP_LEVELS -> o.mipmapLevels().get();
                    default -> 0.0F;
                };
            } catch (RuntimeException | LinkageError e) {
                return 0.0F;
            }
        }

        static void setFloat(Options option, float v) {
            try {
                var o = mc().options;
                switch (option) {
                    case SENSITIVITY -> o.sensitivity().set((double) v);
                    case FOV -> o.fov().set(org.kylebeep.legacyconnector.v1_12_2.client.LegacyOptionValues.fov(Math.round(v)));
                    case GAMMA -> org.kylebeep.legacyconnector.core.client.OldOptions.gamma(v);
                    case RENDER_DISTANCE -> o.renderDistance().set(Math.round(v));
                    case FRAMERATE_LIMIT -> org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.FRAMERATE, (int) v);
                    case CHAT_OPACITY -> o.chatOpacity().set((double) v);
                    case CHAT_SCALE -> o.chatScale().set((double) v);
                    case CHAT_WIDTH -> o.chatWidth().set((double) v);
                    case CHAT_HEIGHT_FOCUSED -> o.chatHeightFocused().set((double) v);
                    case CHAT_HEIGHT_UNFOCUSED -> o.chatHeightUnfocused().set((double) v);
                    case MIPMAP_LEVELS -> o.mipmapLevels().set(Math.round(v));
                    default -> {
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                // no client options, or a value the option does not take
            }
        }

        static <T> T next(T[] values, T current, int step) {
            int i = java.util.Arrays.asList(values).indexOf(current);
            return values[Math.floorMod(i + step, values.length)];
        }

        static void cycle(Options option, int step) {
            try {
                var o = mc().options;
                switch (option) {
                    case GUI_SCALE -> o.guiScale().set((o.guiScale().get() + step) & 3);
                    case ATTACK_INDICATOR -> mcc$set$attackIndicator(null, Math.floorMod(mcc$get$attackIndicator(null) + step, 3));
                    case NARRATOR -> mcc$set$narrator(null, mc().getNarrator().isActive() ? Math.floorMod(mcc$get$narrator(null) + step, NARRATOR_MODES.length) : 0);
                    case PARTICLES -> o.particles().set(next(net.minecraft.client.ParticleStatus.values(), o.particles().get(), step));
                    case GRAPHICS -> o.graphicsMode().set(next(net.minecraft.client.GraphicsStatus.values(), o.graphicsMode().get(), step));
                    case RENDER_CLOUDS -> o.cloudStatus().set(next(net.minecraft.client.CloudStatus.values(), o.cloudStatus().get(), step));
                    case MAIN_HAND -> o.mainHand().set(o.mainHand().get().getOpposite());
                    case AMBIENT_OCCLUSION -> org.kylebeep.legacyconnector.v1_12_2.client.DeferredOption.smoothLighting(!org.kylebeep.legacyconnector.v1_12_2.client.DeferredOption.smoothLighting());
                    case CHAT_VISIBILITY -> o.chatVisibility().set(next(net.minecraft.world.entity.player.ChatVisiblity.values(), o.chatVisibility().get(), step));
                    default -> {
                    }
                }
                if (option == Options.GUI_SCALE) mc().resizeDisplay();
            } catch (RuntimeException | LinkageError e) {
                // no client options
            }
        }

        static String text(Options option) {
            try {
                var o = mc().options;
                return switch (option) {
                    case GUI_SCALE -> org.kylebeep.legacyconnector.core.client.OldOptionTexts.scale(GUISCALES, mcc$get$guiScale(null), GameSettings::mcc$words);
                    case PARTICLES -> getTranslation(PARTICLES, mcc$get$particleSetting(null));
                    case GRAPHICS -> o.graphicsMode().get().getCaption().getString();
                    case RENDER_CLOUDS -> getTranslation(CLOUDS_TYPES, mcc$get$clouds(null));
                    case ATTACK_INDICATOR -> getTranslation(ATTACK_INDICATORS, mcc$get$attackIndicator(null));
                    case NARRATOR -> mc().getNarrator().isActive() ? getTranslation(NARRATOR_MODES, mcc$get$narrator(null)) : mcc$words("options.narrator.notavailable");
                    case MAIN_HAND -> o.mainHand().get().getCaption().getString();
                    case AMBIENT_OCCLUSION -> getTranslation(AMBIENT_OCCLUSIONS, mcc$get$ambientOcclusion(null));
                    case CHAT_VISIBILITY -> legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format(o.chatVisibility().get().getKey());
                    default -> "";
                };
            } catch (RuntimeException | LinkageError e) {
                return "";
            }
        }
    }

    /** 1.12's options: on/off ones, sliders (with their range and step) and cycling ones. */
    public enum Options {
        INVERT_MOUSE("options.invertMouse", false, true),
        SENSITIVITY("options.sensitivity", true, false),
        FOV("options.fov", true, false, 30.0F, 110.0F, 1.0F),
        GAMMA("options.gamma", true, false),
        SATURATION("options.saturation", true, false),
        RENDER_DISTANCE("options.renderDistance", true, false, 2.0F, 16.0F, 1.0F),
        VIEW_BOBBING("options.viewBobbing", false, true),
        ANAGLYPH("options.anaglyph", false, true),
        FRAMERATE_LIMIT("options.framerateLimit", true, false, 10.0F, 260.0F, 10.0F),
        FBO_ENABLE("options.fboEnable", false, true),
        RENDER_CLOUDS("options.renderClouds", false, false),
        GRAPHICS("options.graphics", false, false),
        AMBIENT_OCCLUSION("options.ao", false, false),
        GUI_SCALE("options.guiScale", false, false),
        PARTICLES("options.particles", false, false),
        CHAT_VISIBILITY("options.chat.visibility", false, false),
        CHAT_COLOR("options.chat.color", false, true),
        CHAT_LINKS("options.chat.links", false, true),
        CHAT_OPACITY("options.chat.opacity", true, false),
        CHAT_LINKS_PROMPT("options.chat.links.prompt", false, true),
        SNOOPER_ENABLED("options.snooper", false, true),
        USE_FULLSCREEN("options.fullscreen", false, true),
        ENABLE_VSYNC("options.vsync", false, true),
        USE_VBO("options.vbo", false, true),
        TOUCHSCREEN("options.touchscreen", false, true),
        CHAT_SCALE("options.chat.scale", true, false),
        CHAT_WIDTH("options.chat.width", true, false),
        CHAT_HEIGHT_FOCUSED("options.chat.height.focused", true, false),
        CHAT_HEIGHT_UNFOCUSED("options.chat.height.unfocused", true, false),
        MIPMAP_LEVELS("options.mipmapLevels", true, false, 0.0F, 4.0F, 1.0F),
        FORCE_UNICODE_FONT("options.forceUnicodeFont", false, true),
        REDUCED_DEBUG_INFO("options.reducedDebugInfo", false, true),
        ENTITY_SHADOWS("options.entityShadows", false, true),
        MAIN_HAND("options.mainHand", false, false),
        ATTACK_INDICATOR("options.attackIndicator", false, false),
        ENABLE_WEAK_ATTACKS("options.enableWeakAttacks", false, true),
        SHOW_SUBTITLES("options.showSubtitles", false, true),
        REALMS_NOTIFICATIONS("options.realmsNotifications", false, true),
        AUTO_JUMP("options.autoJump", false, true),
        NARRATOR("options.narrator", false, false);

        private final boolean isFloat;
        private final boolean isBoolean;
        private final String translation;
        private final float valueStep;
        private float valueMin;
        private float valueMax;

        Options(String translation, boolean isFloat, boolean isBoolean) {
            this(translation, isFloat, isBoolean, 0.0F, 1.0F, 0.0F);
        }

        Options(String translation, boolean isFloat, boolean isBoolean, float valueMin, float valueMax, float valueStep) {
            this.translation = translation;
            this.isFloat = isFloat;
            this.isBoolean = isBoolean;
            this.valueMin = valueMin;
            this.valueMax = valueMax;
            this.valueStep = valueStep;
        }

        public static Options byOrdinal(int ordinal) {
            for (Options o : values()) if (o.getOrdinal() == ordinal) return o;
            return null;
        }

        public boolean isFloat() {
            return isFloat;
        }

        public boolean isBoolean() {
            return isBoolean;
        }

        public int getOrdinal() {
            return ordinal();
        }

        public int returnEnumOrdinal() {
            return ordinal();
        }

        public String getTranslation() {
            return translation;
        }

        public float getValueMin() {
            return valueMin;
        }

        public float getValueMax() {
            return valueMax;
        }

        public void setValueMax(float value) {
            this.valueMax = value;
        }

        public float normalizeValue(float value) {
            return net.minecraft.util.Mth.clamp((snapToStepClamp(value) - valueMin) / (valueMax - valueMin), 0.0F, 1.0F);
        }

        public float denormalizeValue(float value) {
            return snapToStepClamp(valueMin + (valueMax - valueMin) * net.minecraft.util.Mth.clamp(value, 0.0F, 1.0F));
        }

        public float snapToStepClamp(float value) {
            if (valueStep > 0.0F) value = valueStep * (float) Math.round(value / valueStep);
            return net.minecraft.util.Mth.clamp(value, valueMin, valueMax);
        }
    }
}
