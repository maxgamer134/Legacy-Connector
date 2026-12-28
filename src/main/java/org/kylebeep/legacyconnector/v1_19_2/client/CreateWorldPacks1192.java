package org.kylebeep.legacyconnector.v1_19_2.client;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;

/** The data pack choice of 1.19.2's create world screen, for mods' mixins that call its private methods. */
public final class CreateWorldPacks1192 {
    private CreateWorldPacks1192() {
    }

    /** Implemented by the layer's mixin on the screen. */
    public interface Screen {
        Pair<Path, PackRepository> legacyconnector$packSettings(WorldDataConfiguration config);

        void legacyconnector$applyNewPackConfig(PackRepository repository, WorldDataConfiguration config, Consumer<WorldDataConfiguration> onAbort);

        void legacyconnector$openDataPackSelectionScreen(WorldDataConfiguration config);
    }

    /** Implemented by the layer's mixin on the screen's state. */
    public interface State {
        boolean legacyconnector$tryUpdateDataConfiguration(WorldDataConfiguration config);
    }

    private static WorldDataConfiguration config(CreateWorldScreen screen) {
        return screen.getUiState().getSettings().dataConfiguration();
    }

    /** 1.19.2's {@code getDataPackSelectionSettings()}: the screen's temporary folder and repository, null when they could not be made. */
    public static Pair<File, PackRepository> packSettings(CreateWorldScreen screen) {
        Pair<Path, PackRepository> packs = ((Screen) screen).legacyconnector$packSettings(config(screen));
        return packs == null ? null : Pair.of(packs.getFirst().toFile(), packs.getSecond());
    }

    /**
     * 1.19.2's {@code tryApplyNewDataPacks(repository)}: nothing more to do when the enabled packs stay, else the world's settings are loaded anew behind
     * the validation screen. 1.21.1's method of the name also sets this screen and may ask about experimental features first, which 1.19.2's did not.
     */
    public static void tryApply(CreateWorldScreen screen, PackRepository repository) {
        List<String> selected = ImmutableList.copyOf(repository.getSelectedIds());
        List<String> disabled = repository.getAvailableIds().stream().filter(id -> !selected.contains(id)).collect(ImmutableList.toImmutableList());
        WorldDataConfiguration config = new WorldDataConfiguration(new DataPackConfig(selected, disabled), config(screen).enabledFeatures());
        if (((State) screen.getUiState()).legacyconnector$tryUpdateDataConfiguration(config)) return;
        Screen own = (Screen) screen;
        Minecraft.getInstance().schedule(() -> own.legacyconnector$applyNewPackConfig(repository, config, own::legacyconnector$openDataPackSelectionScreen));
    }
}
