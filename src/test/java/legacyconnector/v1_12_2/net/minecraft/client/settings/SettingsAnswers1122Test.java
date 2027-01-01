package legacyconnector.v1_12_2.net.minecraft.client.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.resources.LanguageManager;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's options, language and key bindings over the game's own. */
class SettingsAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> OptionInstance<T> holding(T value) throws ReflectiveOperationException {
        @SuppressWarnings("unchecked")
        OptionInstance<T> option = Allocated.of(OptionInstance.class);
        Allocated.set(option, OptionInstance.class, "value", value);
        return option;
    }

    private static OptionInstance<Double> unit(double value) {
        return new OptionInstance<>("test.unit", OptionInstance.noTooltip(), (name, v) -> Component.empty(), OptionInstance.UnitDouble.INSTANCE, value, v -> {});
    }

    private static void option(Options options, String field, Object value) throws ReflectiveOperationException {
        Allocated.set(options, Options.class, field, value);
    }

    /** The game's own broadcastOptions tells the server only while there is a player, as 1.12.2's sendSettingsToServer did: these tests count the asking. */
    private static final class Telling extends Options {
        int told;

        private Telling() {
            super(null, null);
        }

        @Override
        public void broadcastOptions() {
            told++;
        }
    }

    /** 1.12.2's private currentLanguage is the selected code. */
    @Test
    void theCurrentLanguageIsTheSelectedCode() throws Exception {
        try (var game = new RunningGame()) {
            var modern = Allocated.of(net.minecraft.client.resources.language.LanguageManager.class);
            var languages = new java.util.TreeMap<String, LanguageInfo>();
            languages.put("en_us", new LanguageInfo("US", "English", false));
            languages.put("de_de", new LanguageInfo("DE", "Deutsch", false));
            Allocated.set(modern, net.minecraft.client.resources.language.LanguageManager.class, "languages", languages);
            Allocated.set(modern, net.minecraft.client.resources.language.LanguageManager.class, "currentCode", "de_de");
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "languageManager", modern);
            var manager = LanguageManager.mcc$INSTANCE;
            assertEquals("de_de", LanguageManager.mcc$get$currentLanguage(manager));
            LanguageManager.mcc$set$currentLanguage(manager, "en_us");
            assertEquals("en_us", LanguageManager.mcc$get$currentLanguage(manager));
            assertEquals("en_us", modern.getSelected());
        }
    }

    @Test
    void theUnfocusedChatHeightIsTheOptions() throws Exception {
        try (var game = new RunningGame()) {
            var height = unit(0.25D);
            option(game.minecraft.options, "chatHeightUnfocused", height);
            var settings = Allocated.of(GameSettings.class);
            assertEquals(0.25F, GameSettings.mcc$get$chatHeightUnfocused(settings));
            GameSettings.mcc$set$chatHeightUnfocused(settings, 0.75F);
            assertEquals(0.75D, height.get());
        }
    }

    /** 1.12.2 answers a copy of the set of layers switched on. */
    @Test
    void theShownModelPartsAreTheOptions() throws Exception {
        try (var game = new RunningGame()) {
            option(game.minecraft.options, "modelParts", EnumSet.of(PlayerModelPart.CAPE, PlayerModelPart.HAT));
            assertEquals(Set.of(EnumPlayerModelParts.CAPE, EnumPlayerModelParts.HAT), Allocated.of(GameSettings.class).getModelParts());
        }
    }

    /** 1.12.2 adds or removes the layer and then tells the server. */
    @Test
    void aSwitchedModelPartIsKeptAndSent() throws Exception {
        try (var game = new RunningGame()) {
            var options = Allocated.of(Telling.class);
            option(options, "modelParts", EnumSet.noneOf(PlayerModelPart.class));
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "options", options);
            var settings = Allocated.of(GameSettings.class);
            settings.setModelPartEnabled(EnumPlayerModelParts.CAPE, true);
            assertTrue(options.isModelPartEnabled(PlayerModelPart.CAPE));
            assertEquals(1, options.told);
            settings.setModelPartEnabled(EnumPlayerModelParts.CAPE, false);
            assertFalse(options.isModelPartEnabled(PlayerModelPart.CAPE));
            assertEquals(2, options.told);
        }
    }

    @Test
    void sendingTheSettingsAsksTheGameTo() throws Exception {
        try (var game = new RunningGame()) {
            var options = Allocated.of(Telling.class);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "options", options);
            Allocated.of(GameSettings.class).sendSettingsToServer();
            assertEquals(1, options.told);
        }
    }

    /** 1.12.2 returns the option useNativeTransport. */
    @Test
    void nativeTransportIsTheOption() throws Exception {
        try (var game = new RunningGame()) {
            var settings = Allocated.of(GameSettings.class);
            game.minecraft.options.useNativeTransport = false;
            assertFalse(settings.isUsingNativeTransport());
            game.minecraft.options.useNativeTransport = true;
            assertTrue(settings.isUsingNativeTransport());
        }
    }

    /** 1.12.2's narrator: 0 nothing, 1 all, 2 chat, 3 system. */
    @Test
    void theNarratorIsItsNumber() throws Exception {
        try (var game = new RunningGame()) {
            var narrator = holding(NarratorStatus.CHAT);
            option(game.minecraft.options, "narrator", narrator);
            var settings = Allocated.of(GameSettings.class);
            assertEquals(2, GameSettings.mcc$get$narrator(settings));
            GameSettings.mcc$set$narrator(settings, 3);
            assertEquals(NarratorStatus.SYSTEM, narrator.get());
        }
    }

    private static Pack optional() throws ReflectiveOperationException {
        var pack = Allocated.of(Pack.class);
        Allocated.set(pack, Pack.class, "selectionConfig", new PackSelectionConfig(false, Pack.Position.TOP, false));
        return pack;
    }

    /** 1.12.2's resourcePacks is the list of the options itself: a name a mod adds to it stays in it. */
    @Test
    void aPackAddedToTheListStaysInIt() throws Exception {
        try (var game = new RunningGame()) {
            var repository = Allocated.of(PackRepository.class);
            Allocated.set(repository, PackRepository.class, "available", new HashMap<>(Map.of("file/x.zip", optional(), "file/y.zip", optional())));
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "resourcePackRepository", repository);
            game.minecraft.options.resourcePacks = new ArrayList<>(List.of("file/x.zip"));
            var settings = Allocated.of(GameSettings.class);
            assertEquals(List.of("x.zip"), GameSettings.mcc$get$resourcePacks(settings));
            GameSettings.mcc$get$resourcePacks(settings).add("y.zip");
            assertEquals(List.of("x.zip", "y.zip"), GameSettings.mcc$get$resourcePacks(settings));
        }
    }

    /** 1.12.2: from a render distance of 4 chunks the cloud option (0 off, 1 fast, 2 fancy), below it 0. */
    @Test
    void cloudsNeedFourChunks() throws Exception {
        try (var game = new RunningGame()) {
            var options = game.minecraft.options;
            option(options, "cloudStatus", holding(CloudStatus.FANCY));
            option(options, "renderDistance", holding(4));
            var settings = Allocated.of(GameSettings.class);
            assertEquals(2, settings.shouldRenderClouds());
            option(options, "cloudStatus", holding(CloudStatus.FAST));
            assertEquals(1, settings.shouldRenderClouds());
            option(options, "renderDistance", holding(3));
            assertEquals(0, settings.shouldRenderClouds());
        }
    }

    private static Map<SoundSource, OptionInstance<Double>> volumes(RunningGame game) throws ReflectiveOperationException {
        var volumes = new EnumMap<SoundSource, OptionInstance<Double>>(SoundSource.class);
        for (var source : SoundSource.values()) volumes.put(source, unit(1.0D));
        option(game.minecraft.options, "soundSourceVolumes", volumes);
        return volumes;
    }

    /** 1.12.2's map of the volumes that were set, per category. */
    @Test
    void theVolumeMapHoldsTheSetVolumes() throws Exception {
        try (var game = new RunningGame()) {
            var volumes = volumes(game);
            volumes.get(SoundSource.MUSIC).set(0.25D);
            var settings = Allocated.of(GameSettings.class);
            assertEquals(0.25F, GameSettings.mcc$get$soundLevels(settings).get(SoundCategory.MUSIC));
            assertEquals(0.25F, settings.getSoundLevel(SoundCategory.MUSIC));
            GameSettings.mcc$set$soundLevels(settings, Map.of(SoundCategory.BLOCKS, 0.5F));
            assertEquals(0.5D, volumes.get(SoundSource.BLOCKS).get());
        }
    }

    /** The field is 1.12.2's own map: a volume a mod puts into it is the category's volume from then on. */
    @Test
    void aVolumePutIntoTheMapCounts() throws Exception {
        try (var game = new RunningGame()) {
            volumes(game);
            var settings = Allocated.of(GameSettings.class);
            GameSettings.mcc$get$soundLevels(settings).put(SoundCategory.MUSIC, 0.25F);
            assertEquals(0.25F, settings.getSoundLevel(SoundCategory.MUSIC));
        }
    }

    /** 1.12.2's private unpressKey: not pressed any more and no presses left to take. */
    @Test
    void anUnpressedKeyIsUpAndForgotten() throws Exception {
        try (var game = new RunningGame()) {
            var modern = new net.minecraft.client.KeyMapping("test.key.unpressed", 65, "test.category");
            var binding = KeyBinding.mcc$vanilla(modern);
            var clicks = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
            clicks.setAccessible(true);
            modern.setDown(true);
            clicks.setInt(modern, 3);
            assertTrue(binding.isKeyDown());
            var unpress = KeyBinding.class.getDeclaredMethod("unpressKey");
            unpress.setAccessible(true);
            unpress.invoke(binding);
            assertFalse(binding.isKeyDown());
            assertFalse(binding.isPressed());
            assertEquals(0, clicks.getInt(modern));
        }
    }

    /** A pack menu changes the places of two packs by setting one entry after the other: for a moment one of them is there twice. */
    @Test
    void twoPacksChangePlaces() throws Exception {
        try (var game = new RunningGame()) {
            var repository = Allocated.of(PackRepository.class);
            Allocated.set(repository, PackRepository.class, "available", new HashMap<>(Map.of("file/x.zip", optional(), "file/y.zip", optional())));
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "resourcePackRepository", repository);
            game.minecraft.options.resourcePacks = new ArrayList<>(List.of("file/x.zip", "file/y.zip"));
            var settings = Allocated.of(GameSettings.class);
            java.util.Collections.swap(GameSettings.mcc$get$resourcePacks(settings), 0, 1);
            assertEquals(List.of("file/y.zip", "file/x.zip"), game.minecraft.options.resourcePacks);
        }
    }
}
