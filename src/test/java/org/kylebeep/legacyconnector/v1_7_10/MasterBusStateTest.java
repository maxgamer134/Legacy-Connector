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
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPostInitializationEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPreInitializationEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What a listener on FML's own bus and a coremod's container see of the loader. FML 7.10 entered a state (LoadController.transition) before it posted the state's
 * event. Its load controller was the first listener for the base event there and handed it to the mods: a listener for a certain event heard it before them.
 */
class MasterBusStateTest {
    private static final List<String> HEARD = new ArrayList<>();

    /** As a library inside a mod does it: subscribed to {@code LoadController.masterChannel}, found by reflection. */
    public static final class Library {
        @Subscribe
        public void preInit(FMLPreInitializationEvent event) {
            HEARD.add("bus preInit " + Loader.instance().getLoaderState() + " " + Loader.instance().hasReachedState(LoaderState.PREINITIALIZATION));
        }

        @Subscribe
        public void postInit(FMLPostInitializationEvent event) {
            HEARD.add("bus postInit " + Loader.instance().getLoaderState());
        }
    }

    public static final class Any {
        @Subscribe
        public void any(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLEvent event) {
            HEARD.add("any " + event.getClass().getSimpleName());
        }
    }

    public static final class Core extends DummyModContainer {
        Core() {
            super(new ModMetadata());
            getMetadata().modId = "MasterBusCore";
        }

        @Override
        public boolean registerBus(EventBus bus, LoadController controller) {
            bus.register(this);
            return true;
        }

        @Subscribe
        public void preInit(FMLPreInitializationEvent event) {
            HEARD.add("container preInit " + Loader.instance().getLoaderState());
        }

        @Subscribe
        public void postInit(FMLPostInitializationEvent event) {
            HEARD.add("container postInit " + Loader.instance().getLoaderState());
        }
    }

    @BeforeAll
    static void folder(@TempDir java.nio.file.Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void aStatesEventIsHeardInThatStateAndTheBaseEventAfterTheMods() throws Exception {
        var controller = Loader.class.getDeclaredField("modController");
        controller.setAccessible(true);
        var channel = LoadController.class.getDeclaredField("masterChannel");
        channel.setAccessible(true);
        EventBus master = (EventBus) channel.get(controller.get(Loader.instance()));
        Library library = new Library();
        LoaderState before = Loader.instance().getLoaderState();
        Any any = new Any();
        master.register(any);
        master.register(library);
        Loader.mcc$registerCoreModBus(new Core());
        try {
            Platform1710 platform = new Platform1710();
            Loader.mcc$setState(LoaderState.CONSTRUCTING);
            platform.coreModPhase("preInit");
            HEARD.add("the mods");
            platform.coreModPhase("preInitDone");
            platform.coreModPhase("postInit");
            HEARD.add("the mods");
            platform.coreModPhase("postInitDone");
            assertEquals(List.of("bus preInit PREINITIALIZATION true", "container preInit PREINITIALIZATION", "the mods", "any FMLPreInitializationEvent",
                    "bus postInit POSTINITIALIZATION", "container postInit POSTINITIALIZATION", "the mods", "any FMLPostInitializationEvent"), HEARD);
        } finally {
            master.unregister(any);
            master.unregister(library);
            Loader.mcc$setState(before);
        }
    }
}
