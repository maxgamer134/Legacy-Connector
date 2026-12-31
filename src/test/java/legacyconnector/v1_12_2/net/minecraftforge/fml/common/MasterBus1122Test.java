package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The order on FML's own bus, the loader's state while mods' messages are delivered, and the active mod list mods reorder. */
class MasterBus1122Test {
    private static final List<String> HEARD = new ArrayList<>();

    public static final class Certain {
        @Subscribe public void preInit(FMLPreInitializationEvent event) {
            HEARD.add("certain preInit");
        }

        @Subscribe public void postInit(FMLPostInitializationEvent event) {
            HEARD.add("certain postInit " + Loader.instance().getLoaderState());
        }
    }

    public static final class Any {
        @Subscribe public void any(FMLEvent event) {
            HEARD.add("any " + event.getClass().getSimpleName());
        }
    }

    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static EventBus master() throws Exception {
        var controller = Loader.class.getDeclaredField("modController");
        controller.setAccessible(true);
        var channel = LoadController.class.getDeclaredField("masterChannel");
        channel.setAccessible(true);
        return (EventBus) channel.get(controller.get(Loader.instance()));
    }

    @Test
    void aListenerForTheBaseEventHearsAfterTheModsAndMessagesComeInPostInitialization() throws Exception {
        EventBus master = master();
        Certain certain = new Certain();
        Any any = new Any();
        LoaderState before = Loader.instance().getLoaderState();
        master.register(any);
        master.register(certain);
        try {
            Loader.mcc$setState(LoaderState.LOADING);
            Loader.mcc$distributeState(LoaderState.PREINITIALIZATION, null, null);
            HEARD.add("mods");
            Loader.mcc$afterMods();
            Loader.mcc$distributeState(LoaderState.INITIALIZATION);
            Loader.mcc$afterMods();
            HEARD.clear();
            // as the platform does before it posts the messages
            Loader.mcc$setState(LoaderState.POSTINITIALIZATION);
            assertEquals(LoaderState.ModState.INITIALIZED, Loader.instance().getModState(Loader.instance().getMinecraftModContainer()));
            Loader.mcc$distributeState(LoaderState.POSTINITIALIZATION);
            Loader.mcc$distributeState(LoaderState.POSTINITIALIZATION);
            HEARD.add("mods");
            Loader.mcc$afterMods();
            assertEquals(List.of("certain postInit POSTINITIALIZATION", "mods", "any FMLPostInitializationEvent"), HEARD);
        } finally {
            master.unregister(any);
            master.unregister(certain);
            HEARD.clear();
            Loader.mcc$setState(before);
        }
    }

    @Test
    void theStepsFollowAModThatMovesItselfInTheActiveList() throws Exception {
        LoadController controller = new LoadController();
        ModContainer first = container("first");
        ModContainer second = container("second");
        controller.mcc$activate(List.of(first, second));
        var field = LoadController.class.getDeclaredField("activeModList");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var active = (List<ModContainer>) field.get(controller);
        assertSame(active, controller.getActiveModList());
        active.remove(first);
        active.add(first);
        assertEquals(List.of(second, first), controller.mcc$steps(List.of(first, second), c -> c));
    }

    private static ModContainer container(String id) {
        ModMetadata metadata = new ModMetadata();
        metadata.modId = id;
        return new DummyModContainer(metadata);
    }
}
