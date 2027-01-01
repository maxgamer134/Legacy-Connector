package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonArray;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ILanguageAdapter;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.SidedProxy;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLConstructionEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLFingerprintViolationEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.HostedRecords;
import org.kylebeep.legacyconnector.SignedJars;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * When a mod hears that its jar lacks the signature it asks for. FMLModContainer.constructMod posts that before it sets the proxies, but it is a subscriber of
 * the same bus, and Guava hands out an event posted there only after every subscriber had the current one: the proxies are set and the mod's own construction
 * handlers are done.
 */
class LateFingerprint1710Test {
    private static final List<String> HEARD = new ArrayList<>();
    @TempDir
    Path dir;
    private LoaderState before;
    private final Platform1710 platform = new Platform1710();
    private Map<Object, Object> hosts;

    public static class Proxy {
        String name() {
            return "the proxy";
        }
    }

    private static String active() {
        ModContainer active = Loader.instance().activeModContainer();
        return active == null ? "nobody" : active.getModId();
    }

    @Mod(modid = "lateproxy", certificateFingerprint = "00")
    public static class UsesProxy {
        @SidedProxy(clientSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy", serverSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy")
        public static Proxy proxy;

        @Mod.EventHandler
        public void violated(FMLFingerprintViolationEvent event) {
            HEARD.add("violation " + proxy.name() + " " + event.expectedFingerprint + " " + active() + " " + state("lateproxy"));
        }
    }

    @Mod(modid = "lateorder", certificateFingerprint = "00")
    public static class Order {
        @Mod.EventHandler
        public void violated(FMLFingerprintViolationEvent event) {
            HEARD.add("violation");
        }

        @Mod.EventHandler
        public void constructed(FMLConstructionEvent event) {
            HEARD.add("construction");
        }
    }

    @Mod(modid = "latefailure", certificateFingerprint = "00")
    public static class Fails extends Order {
        static final IllegalStateException REFUSED = new IllegalStateException("not the author's jar");

        @Override
        @Mod.EventHandler
        public void constructed(FMLConstructionEvent event) {
            super.constructed(event);
        }

        @Override
        @Mod.EventHandler
        public void violated(FMLFingerprintViolationEvent event) {
            throw REFUSED;
        }
    }

    /** As scalac writes {@code object Singleton}: the annotation and static forwarders here, the object and its fields on {@code Singleton$}. */
    @Mod(modid = "latesingleton", certificateFingerprint = "00", modLanguage = "scala")
    public static class Singleton {
        @Mod.EventHandler
        public static void violated(FMLFingerprintViolationEvent event) {
            Singleton$.MODULE$.violated(event);
        }
    }

    public static class Singleton$ {
        public static final Singleton$ MODULE$ = new Singleton$();
        @SidedProxy(clientSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy", serverSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy")
        private Proxy proxy;

        @Mod.EventHandler
        public void violated(FMLFingerprintViolationEvent event) {
            HEARD.add("violation " + proxy.name());
        }
    }

    @Mod(modid = "lateadapter", certificateFingerprint = "00", modLanguageAdapter = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Adapter")
    public static class Adapted {
        @SidedProxy(clientSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy", serverSide = "org.kylebeep.legacyconnector.v1_7_10.LateFingerprint1710Test$Proxy")
        public static Proxy proxy;
        boolean complete;

        @Mod.EventHandler
        public void violated(FMLFingerprintViolationEvent event) {
            HEARD.add("violation " + proxy.name() + " " + complete);
        }
    }

    public static class Adapter implements ILanguageAdapter {
        private Object made;

        @Override
        public Object getNewInstance(FMLModContainer container, Class<?> type, ClassLoader loader, java.lang.reflect.Method factory) throws Exception {
            return made = type.getConstructor().newInstance();
        }

        @Override
        public boolean supportsStatics() {
            return true;
        }

        @Override
        public void setProxy(Field target, Class<?> owner, Object proxy) throws IllegalAccessException {
            target.set(null, proxy);
        }

        @Override
        public void setInternalProxies(ModContainer mod, Side side, ClassLoader loader) {
            ((Adapted) made).complete = true;
        }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void aGame() throws Exception {
        GameForTests.boot();
        HEARD.clear();
        before = Loader.instance().getLoaderState();
        // the host types of entities are there already: the game's registries are closed in a unit test
        var fallback = LegacyHosts.class.getDeclaredField("FALLBACK");
        fallback.setAccessible(true);
        var types = (Map<Object, Object>) fallback.get(null);
        if (types.isEmpty()) {
            types.put(LegacyHosts.Kind.ENTITY, EntityType.PIG);
            hosts = types;
        }
    }

    @AfterEach
    void done() {
        Loader.mcc$setState(before);
        if (hosts != null) hosts.clear();
    }

    /** The state FML's controller holds for the mod. */
    private static Object state(String id) {
        try {
            var states = LoadController.class.getDeclaredField("STATES");
            states.setAccessible(true);
            return String.valueOf(((Map<?, ?>) states.get(null)).get(id));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private LegacyModRecord construct(String id, Class<?> main) throws Exception {
        LegacyModRecord mod = mod(id, main);
        platform.construct(mod);
        return mod;
    }

    private LegacyModRecord mod(String id, Class<?> main) throws Exception {
        Path jar = SignedJars.unsigned(dir, id + ".jar", main.getName().replace('.', '/') + ".class");
        LegacyModRecord mod = HostedRecords.of("1.7.10", id, main.getName(), dir.resolve("translated.jar"), jar);
        var proxies = new JsonArray(); // the loader's list
        for (Class<?> owner : new Class<?>[] {UsesProxy.class, Singleton$.class, Adapted.class}) {
            if (owner.getName().startsWith(main.getName())) proxies.add(owner.getName() + "#proxy");
        }
        mod.metadata.add("sidedProxies", proxies);
        return mod;
    }

    @Test
    void itsProxyIsSet() throws Exception {
        LegacyModRecord mod = construct("lateproxy", UsesProxy.class);
        assertEquals(List.of("violation the proxy 00 lateproxy null"), HEARD);
        assertSame(UsesProxy.class, mod.instance.getClass());
        assertEquals("nobody", active());
        assertEquals("Constructed", state("lateproxy"));
    }

    @Test
    void itsConstructionHandlersComeFirst() throws Exception {
        construct("lateorder", Order.class);
        assertEquals(List.of("construction", "violation"), HEARD);
    }

    @Test
    void whatItThrowsEndsTheModsConstruction() throws Exception {
        LegacyModRecord mod = mod("latefailure", Fails.class);
        assertSame(Fails.REFUSED, assertThrows(IllegalStateException.class, () -> platform.construct(mod)));
        assertEquals(List.of("construction"), HEARD);
        assertEquals("nobody", active());
        assertEquals("Errored", state("latefailure"));
    }

    @Test
    void aScalaObjectHearsItOnce() throws Exception {
        construct("latesingleton", Singleton.class);
        assertEquals(List.of("violation the proxy"), HEARD);
    }

    @Test
    void aLanguageAdapterHasSetAllItsProxies() throws Exception {
        construct("lateadapter", Adapted.class);
        assertEquals(List.of("violation the proxy true"), HEARD);
    }

    @Test
    void aJarThatCannotBeReadSaysNothing() throws Exception {
        LegacyModRecord gone = HostedRecords.of("1.7.10", "lateorder", Order.class.getName(), dir.resolve("translated.jar"), dir.resolve("gone.jar"));
        platform.construct(gone);
        assertEquals(List.of("construction"), HEARD);
    }
}
