package org.kylebeep.legacyconnector.core.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The "Customize" button of mods' world types on the world creation screen. Up to 1.12.2 the button called the type itself, which opened a screen that
 * wrote the settings into the creation screen; 1.16 kept one editor per type. 1.21.1 has an editor per world preset
 * ({@link RegisterPresetEditorsEvent}), and each mod's type is a preset, so each type that has settings gets one. The mods may say so long after that
 * event, therefore the types are asked each time a creation screen opens.
 */
public final class WorldTypeEditors {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldTypes");

    private WorldTypeEditors() {}

    /** The legacy creation screen standing for the modern one: where a type's screen reads and writes the settings. */
    public interface Settings {
        String mcc$options();

        void mcc$options(String options);
    }

    /**
     * A world type of a mod.
     *
     * @param name what the world's data calls it (null: the world keeps no such name)
     * @param editor its screen, null when it has no settings
     * @param pressed told when a world of the type is about to be made
     */
    public record Type(String name, PresetEditor editor, Runnable pressed) {}

    /** One version's world types, and its stand-in of a creation screen (null when it kept no settings text). */
    private record Version(Supplier<Map<ResourceLocation, Type>> types, Function<CreateWorldScreen, Settings> settings) {}

    private static final List<Version> VERSIONS = new CopyOnWriteArrayList<>();
    private static RegisterPresetEditorsEvent editors;
    private static CreateWorldScreen shown;
    private static final Map<String, Object> VIEWS = new HashMap<>();
    private static ResourceLocation selected;
    private static Screen justOpened;
    private static String recreated;
    /** The settings of the world made anew that every version's stand-in started with; null when there were none or another type was chosen since. */
    private static String started;
    private static boolean listening;

    /** One version's world types; {@code settings} answers the stand-in of a creation screen, or is null when the version kept no settings text. */
    public static synchronized void add(Supplier<Map<ResourceLocation, Type>> types, Function<CreateWorldScreen, Settings> settings) {
        VERSIONS.add(new Version(types, settings));
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WorldTypeEditors::onOpening);
    }

    /** The event writes into the table the game goes on reading, so it is kept for the types that come later. */
    public static void onRegister(RegisterPresetEditorsEvent event) {
        editors = event;
    }

    /** The stand-in of this creation screen, the same one while the screen lives (the game opens it anew when a type's screen goes back to it). */
    @SuppressWarnings("unchecked")
    public static synchronized <T> T view(CreateWorldScreen screen, String version, Supplier<T> make) {
        if (shown != screen) {
            shown = screen;
            VIEWS.clear();
        }
        Object known = VIEWS.get(version);
        if (known == null) VIEWS.put(version, known = make.get());
        return (T) known;
    }

    /** Runs what opens a type's screen; the game then shows what this returns, which is open already. */
    public static Screen open(CreateWorldScreen from, Runnable opens) {
        try {
            opens.run();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The settings screen of a world type failed to open", e);
        }
        Screen now = Minecraft.getInstance().screen;
        return justOpened = now == null ? from : now;
    }

    private static void onOpening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        Screen again = justOpened;
        justOpened = null;
        if (again != null && again == screen && event.getCurrentScreen() == screen) {
            event.setCanceled(true); // open already
            return;
        }
        if (screen instanceof TitleScreen || screen instanceof SelectWorldScreen || screen instanceof ReceivingLevelScreen) forget();
        if (!(screen instanceof CreateWorldScreen create)) return;
        if (editors != null) register(types(), editors);
        if (watched == create) return;
        watched = create;
        WorldCreationUiState state = create.getUiState();
        if (recreated != null) typeOfOldWorld(state);
        selected = idOf(state);
        if (recreated != null) setAll(create, recreated);
        started = recreated;
        recreated = null;
        state.addListener(s -> {
            // another type starts without settings
            ResourceLocation now = idOf(s);
            if (watched != create || java.util.Objects.equals(now, selected)) return;
            selected = now;
            started = null;
            setAll(create, "");
        });
    }

    /** The type of this name that makes the overworld with this kind of generator (two mods may have a type of the same name), or null. */
    static ResourceLocation typeNamed(String name, Class<?> generator, Map<ResourceLocation, Type> types, Function<ResourceLocation, Class<?>> generatorOf) {
        for (Map.Entry<ResourceLocation, Type> type : types.entrySet()) {
            if (name.equals(type.getValue().name()) && generatorOf.apply(type.getKey()) == generator) return type.getKey();
        }
        return null;
    }

    /** Whether a world whose type has this name may be of a mod's type, {@code known} when the game told a type of its own. */
    static boolean namesModType(String name, boolean known) {
        return !known || !"default".equals(name) && !"flat".equals(name);
    }

    /**
     * "Re-Create" of a world of a mod's type. Up to 1.12.2 the new world started with the old one's type ({@code recreateFromExistingWorld} copies its
     * index), so its settings could be opened; 1.21.1 knows only the flat and the debug world again, calls every other one of its own noise generator "Default" and the
     * rest "Custom", which has no settings.
     */
    private static void typeOfOldWorld(WorldCreationUiState state) {
        try {
            ChunkGenerator old = state.getSettings().selectedDimensions().overworld();
            String name = GeneratorOptions1122.typeName(old);
            if (!namesModType(name, state.getWorldType().preset() != null)) return;
            var presets = state.getSettings().worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET);
            for (Version version : VERSIONS) {
                if (version.settings() == null) continue; // 1.16 called it "Custom" too
                ResourceLocation id = typeNamed(name, old.getClass(), typesOf(version), key -> presets
                        .getOptional(ResourceKey.create(Registries.WORLD_PRESET, key)).map(p -> p.createWorldDimensions().overworld().getClass()).orElse(null));
                if (id == null) continue;
                state.setWorldType(new WorldCreationUiState.WorldTypeEntry(presets.getHolderOrThrow(ResourceKey.create(Registries.WORLD_PRESET, id))));
                return;
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The world type of the world to make anew could not be told", e);
        }
    }

    private static void setAll(CreateWorldScreen screen, String options) {
        for (Version version : VERSIONS) if (version.settings() != null) version.settings().apply(screen).mcc$options(options);
    }

    /** The creation screen is left for good. */
    private static synchronized void forget() {
        shown = null;
        watched = null;
        started = null;
        VIEWS.clear();
    }

    private static CreateWorldScreen watched;

    private static Map<ResourceLocation, Type> types() {
        Map<ResourceLocation, Type> all = new HashMap<>();
        for (Version version : VERSIONS) all.putAll(typesOf(version));
        return all;
    }

    private static Map<ResourceLocation, Type> typesOf(Version version) {
        try {
            return version.types().get();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("World types could not be asked for their settings screens", e);
            return Map.of();
        }
    }

    static void register(Map<ResourceLocation, Type> types, RegisterPresetEditorsEvent into) {
        types.forEach((id, type) -> {
            if (type.editor() != null) into.register(ResourceKey.create(Registries.WORLD_PRESET, id), type.editor());
        });
    }

    private static ResourceLocation idOf(WorldCreationUiState state) {
        var preset = state.getWorldType().preset();
        return preset == null ? null : preset.unwrapKey().map(ResourceKey::location).orElse(null);
    }

    /** The world of this screen is about to be made: its type hears of it, and its settings go with the save. */
    public static void creating(CreateWorldScreen screen) {
        if (VERSIONS.isEmpty()) return;
        WorldCreationUiState state = screen.getUiState();
        ResourceLocation id = idOf(state);
        Type type = null;
        Version owner = null;
        for (Version version : VERSIONS) {
            Type known = typesOf(version).get(id);
            if (known == null) continue;
            type = known;
            owner = version;
        }
        if (type != null && type.pressed() != null) {
            try {
                type.pressed().run();
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("World type {} failed as its world was made", type.name(), e);
            }
        }
        String own = null;
        List<String> others = new ArrayList<>();
        for (Version version : VERSIONS) {
            if (version.settings() == null) continue;
            String options = version.settings().apply(screen).mcc$options();
            if (version == owner) own = options == null ? "" : options;
            else others.add(options);
        }
        String options = chosen(own, others, started);
        if (options.isEmpty()) GeneratorOptions1122.noneForNextWorld();
        else GeneratorOptions1122.forNextWorld(state.getTargetFolder(), type == null ? null : type.name(), options);
    }

    /**
     * The settings the new world gets.
     *
     * @param own what the stand-in of the chosen type's version holds; null when the type is of no version that has one
     * @param others what the other versions' hold: a mod of another version may have written there
     * @param started what all of them started with: that alone says nothing against {@code own}
     */
    static String chosen(String own, List<String> others, String started) {
        if (own != null && !own.isEmpty()) return own;
        for (String options : others) {
            if (options != null && !options.isEmpty() && (own == null || !options.equals(started))) return options;
        }
        return "";
    }

    /** A world is about to be made anew from this save (null: that is over): the creation screen starts with its settings. */
    public static void recreating(Path save) {
        recreated = save == null || VERSIONS.isEmpty() ? null : GeneratorOptions1122.saved(save);
    }
}
