package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartedEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStoppedEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What FML 7.10 posted on its own bus and to the coremods' containers besides preInit, init and postInit, in its order and state. */
class FmlBusSteps1710Test {
    private static final List<String> HEARD = new ArrayList<>();

    private static void heard(String who, FMLEvent event) {
        HEARD.add(who + " " + event.getClass().getSimpleName() + " " + Loader.instance().getLoaderState());
    }

    public static final class Certain {
        @Subscribe public void construction(FMLConstructionEvent event) {
            HEARD.add("certain FMLConstructionEvent");
        }

        @Subscribe public void messages(FMLInterModComms.IMCEvent event) {
            heard("certain", event);
        }

        @Subscribe public void complete(FMLLoadCompleteEvent event) {
            heard("certain", event);
        }

        @Subscribe public void started(FMLServerStartedEvent event) {
            heard("certain", event);
        }

        @Subscribe public void stopped(FMLServerStoppedEvent event) {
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
            getMetadata().modId = "BusStepsCore";
        }

        @Override
        public boolean registerBus(EventBus bus, LoadController controller) {
            bus.register(this);
            return true;
        }

        @Subscribe public void messages(FMLInterModComms.IMCEvent event) {
            heard("core", event);
        }

        @Subscribe public void complete(FMLLoadCompleteEvent event) {
            heard("core", event);
        }

        @Subscribe public void started(FMLServerStartedEvent event) {
            heard("core", event);
        }
    }

    @BeforeAll
    static void folder(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theStepsReachFmlsBusAndTheContainers() throws Exception {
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
            Platform1710 platform = new Platform1710();
            platform.coreModPhase("construct");
            HEARD.add("mods");
            platform.coreModPhase("preInit");
            assertEquals(List.of("certain FMLConstructionEvent", "mods", "any FMLConstructionEvent"), HEARD);

            HEARD.clear();
            platform.coreModPhase("imc");
            HEARD.add("mods");
            platform.coreModPhase("imcDone");
            platform.coreModPhase("loadComplete");
            HEARD.add("mods");
            platform.coreModPhase("loadCompleteDone");
            assertEquals(List.of("certain IMCEvent POSTINITIALIZATION", "core IMCEvent POSTINITIALIZATION", "mods", "any IMCEvent",
                    "certain FMLLoadCompleteEvent AVAILABLE", "core FMLLoadCompleteEvent AVAILABLE", "mods", "any FMLLoadCompleteEvent"), HEARD);

            HEARD.clear();
            Platform1710.dispatchServer(LoaderState.SERVER_STARTED, FMLServerStartedEvent::new);
            assertEquals(List.of("certain FMLServerStartedEvent AVAILABLE", "core FMLServerStartedEvent AVAILABLE", "any FMLServerStartedEvent"),
                    HEARD);
            assertEquals(LoaderState.SERVER_STARTED, Loader.instance().getLoaderState());

            HEARD.clear();
            Platform1710.dispatchServer(LoaderState.SERVER_STOPPED, FMLServerStoppedEvent::new);
            assertEquals(List.of("certain FMLServerStoppedEvent SERVER_STARTED", "any FMLServerStoppedEvent"), HEARD);
            assertEquals(LoaderState.AVAILABLE, Loader.instance().getLoaderState());
        } finally {
            master.unregister(any);
            master.unregister(certain);
            HEARD.clear();
            Loader.mcc$setState(before);
        }
    }
}
