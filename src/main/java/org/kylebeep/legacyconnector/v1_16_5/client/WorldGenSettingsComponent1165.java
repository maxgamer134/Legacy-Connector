package org.kylebeep.legacyconnector.v1_16_5.client;

import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.levelgen.WorldGenSettings;

/**
 * Forward stage A1: 1.16's {@code WorldGenSettingsComponent} (MCP {@code WorldOptionsScreen}), the world type part of the create-world screen, read
 * and written through {@code createWorldScreen.worldGenSettingsComponent}. 1.19.3 moved its state into the screen's {@link WorldCreationUiState}; this
 * stand-in reads and writes that ({@code $get$}/{@code $set$} rows of forward/1.17.1 and 1.18.2, the last versions with each field): {@code preset} is the selected world type,
 * {@code settings} the options and dimensions, {@code registryHolder} the world generation registries. Render thread only.
 */
public final class WorldGenSettingsComponent1165 {
    private static final Map<CreateWorldScreen, WorldGenSettingsComponent1165> OF = new MapMaker().weakKeys().makeMap();

    private final WeakReference<CreateWorldScreen> screen;
    /** The value a mod last wrote to {@code preset}, read back while it is still the selected type. */
    private Optional<WorldPreset1165> written = Optional.empty();

    private WorldGenSettingsComponent1165(CreateWorldScreen screen) {
        this.screen = new WeakReference<>(screen);
    }

    /** {@code createWorldScreen.worldGenSettingsComponent}. */
    public static WorldGenSettingsComponent1165 of(CreateWorldScreen screen) {
        return screen == null ? null : OF.computeIfAbsent(screen, WorldGenSettingsComponent1165::new);
    }

    private WorldCreationUiState ui() {
        CreateWorldScreen s = screen.get();
        return s == null ? null : s.getUiState();
    }

    /** {@code component.preset}: the selected world type. */
    public static Optional<WorldPreset1165> preset(WorldGenSettingsComponent1165 c) {
        WorldCreationUiState ui = c == null ? null : c.ui();
        if (ui == null) return Optional.empty();
        var selected = ui.getWorldType().preset();
        if (selected == null) return Optional.empty();
        var key = selected.unwrapKey().orElse(null);
        if (key == null) return Optional.empty();
        if (c.written.isPresent() && c.written.get().key().equals(key)) return c.written;
        return Optional.of(WorldPreset1165.of(key));
    }

    /** {@code component.preset = value}: selects that world type on the screen (its dimensions follow, as the 1.16 button did). */
    public static void setPreset(WorldGenSettingsComponent1165 c, Optional<WorldPreset1165> value) {
        if (c == null) return;
        c.written = value == null ? Optional.empty() : value;
        WorldCreationUiState ui = c.ui();
        if (ui == null || c.written.isEmpty()) return;
        var key = c.written.get().key();
        for (List<WorldCreationUiState.WorldTypeEntry> list : List.of(ui.getNormalPresetList(), ui.getAltPresetList())) {
            for (WorldCreationUiState.WorldTypeEntry entry : list) {
                if (entry.preset() != null && entry.preset().is(key)) {
                    ui.setWorldType(entry);
                    return;
                }
            }
        }
    }

    /** {@code component.registryHolder}: the registries world generation reads. */
    public static RegistryAccess.Frozen registryHolder(WorldGenSettingsComponent1165 c) {
        WorldCreationUiState ui = c == null ? null : c.ui();
        return ui == null ? null : ui.getSettings().worldgenLoadContext();
    }

    /** {@code component.settings}: the options and dimensions the world will be made with. */
    public static WorldGenSettings settings(WorldGenSettingsComponent1165 c) {
        WorldCreationUiState ui = c == null ? null : c.ui();
        if (ui == null) return null;
        WorldCreationContext ctx = ui.getSettings();
        return new WorldGenSettings(ctx.options(), ctx.selectedDimensions());
    }

    /** {@code component.settings = value}: the world is made with these options and dimensions. */
    public static void setSettings(WorldGenSettingsComponent1165 c, WorldGenSettings value) {
        WorldCreationUiState ui = c == null ? null : c.ui();
        if (ui == null || value == null) return;
        ui.setSettings(ui.getSettings().withSettings(value.options(), value.dimensions()));
    }

    // 1.16's own methods, called by mods on the component (the fields above are read through an access transformer)

    /** 1.16 {@code registryHolder()}. */
    public RegistryAccess registryHolder() {
        return registryHolder(this);
    }

    /** 1.16 {@code updateSettings}: replaces {@code settings}, nothing more. */
    public void updateSettings(WorldGenSettings value) {
        setSettings(this, value);
    }

    /** 1.16 {@code isDebug()}. */
    public boolean isDebug() {
        WorldCreationUiState ui = ui();
        return ui != null && ui.isDebug();
    }

    /** 1.16 {@code makeSettings}: the settings with the seed of the seed box (1.21.1's options hold it already); a hardcore world has no bonus chest. */
    public WorldGenSettings makeSettings(boolean hardcore) {
        WorldGenSettings now = settings(this);
        return now == null || !hardcore ? now : new WorldGenSettings(now.options().withBonusChest(false), now.dimensions());
    }
}
