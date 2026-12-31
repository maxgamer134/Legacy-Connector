package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** FML's server steps and its IMCEvent reach FML's bus and the coremods' containers; a step's state is entered after its event. */
class ServerSteps1122Test {
    private static final List<String> HEARD = new ArrayList<>();

    private static void heard(String who, FMLEvent event) {
        HEARD.add(who + " " + event.getClass().getSimpleName() + " " + Loader.instance().getLoaderState());
    }

    public static final class Certain {
        @Subscribe public void started(FMLServerStartedEvent event) {
            heard("certain", event);
        }

        @Subscribe public void stopping(FMLServerStoppingEvent event) {
            heard("certain", event);
        }

        @Subscribe public void stopped(FMLServerStoppedEvent event) {
            heard("certain", event);
        }

        @Subscribe public void messages(FMLInterModComms.IMCEvent event) {
            heard("certain", event);
        }
    }

    public static final class Any {
        @Subscribe public void any(FMLEvent event) {
            HEARD.add("any " + event.getClass().getSimpleName());
        }
    }

    public static final class Core extends DummyModContainer {
        Core() {
            super(new ModMetadata());
            getMetadata().modId = "serverstepscore";
        }

        @Override
        public boolean registerBus(EventBus bus, LoadController controller) {
            bus.register(this);
            return true;
        }

        @Subscribe public void started(FMLServerStartedEvent event) {
            heard("core", event);
        }

        @Subscribe public void messages(FMLInterModComms.IMCEvent event) {
            heard("core", event);
        }
    }

    @BeforeAll
    static void paths(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void theStepsAreHeardInThePreviousStateAndInFmlsOrder() throws Exception {
        var controller = Loader.class.getDeclaredField("modController");
        controller.setAccessible(true);
        var channel = LoadController.class.getDeclaredField("masterChannel");
        channel.setAccessible(true);
        EventBus master = (EventBus) channel.get(controller.get(Loader.instance()));
        LoaderState before = Loader.instance().getLoaderState();
        Certain certain = new Certain();
        Any any = new Any();
        master.register(any);
        master.register(certain);
        Loader.mcc$registerCoreModBus(new Core());
        try {
            Loader.mcc$setState(LoaderState.POSTINITIALIZATION);
            Loader.mcc$distributeImc();
            HEARD.add("mods");
            Loader.mcc$afterMods();
            assertEquals(List.of("certain IMCEvent POSTINITIALIZATION", "core IMCEvent POSTINITIALIZATION", "mods", "any IMCEvent"), HEARD);

            HEARD.clear();
            Loader.mcc$setState(LoaderState.SERVER_STARTING);
            Loader.mcc$serverStep(LoaderState.SERVER_STARTED, () -> HEARD.add("mods"));
            assertEquals(List.of("certain FMLServerStartedEvent SERVER_STARTING", "core FMLServerStartedEvent SERVER_STARTING", "mods",
                    "any FMLServerStartedEvent"), HEARD);
            assertEquals(LoaderState.SERVER_STARTED, Loader.instance().getLoaderState());

            HEARD.clear();
            Loader.mcc$serverStep(LoaderState.SERVER_STOPPING, () -> HEARD.add("mods"));
            Loader.mcc$serverStep(LoaderState.SERVER_STOPPED, () -> HEARD.add("mods"));
            assertEquals(List.of("certain FMLServerStoppingEvent SERVER_STARTED", "mods", "any FMLServerStoppingEvent",
                    "certain FMLServerStoppedEvent SERVER_STOPPING", "mods", "any FMLServerStoppedEvent"), HEARD);
            assertEquals(LoaderState.AVAILABLE, Loader.instance().getLoaderState());
        } finally {
            master.unregister(any);
            master.unregister(certain);
            HEARD.clear();
            Loader.mcc$setState(before);
        }
    }
}
