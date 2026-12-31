package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ModCandidate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** A coremod's container asks at construction which mod an annotated class is of: every mod has its container then, and the scanned (translated) jar is its file. */
class ConstructedContainers1710Test {
    @TempDir
    Path dir;
    private List<LegacyModRecord> mods;
    private List<LegacyModRecord> modsBefore;
    private Map<String, LegacyModRecord> byId;
    private Map<String, LegacyModRecord> byIdBefore;

    @SuppressWarnings("unchecked")
    private static <T> T field(String name) throws Exception {
        Field f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    @BeforeEach
    void emptyGame() throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        mods = field("MODS");
        byId = field("BY_LEGACY_ID");
        modsBefore = new ArrayList<>(mods);
        byIdBefore = new HashMap<>(byId);
        mods.clear();
        byId.clear();
    }

    @AfterEach
    void restore() {
        mods.clear();
        mods.addAll(modsBefore);
        byId.clear();
        byId.putAll(byIdBefore);
        org.kylebeep.legacyconnector.core.ModOrderForTests.forget();
    }

    @SuppressWarnings("unchecked")
    private static <T> T answers(Class<T> type, Map<String, Object> values) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> values.get(m.getName()));
    }

    private LegacyModRecord mod(String id) throws Exception {
        Path installed = Files.createFile(dir.resolve(id + ".jar"));
        IModFile file = answers(IModFile.class, Map.of("getFilePath", dir.resolve(id + "-0123.jar")));
        IModInfo info = answers(IModInfo.class, Map.of("getModId", id, "getNamespace", id, "getVersion", new org.apache.maven.artifact.versioning.DefaultArtifactVersion("1"), "getOwningFile", answers(IModFileInfo.class, Map.of("getFile", file))));
        ModContainer container = new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("sourcePath", installed.toString());
        return new LegacyModRecord("1.7.10", id, "example.Main", container, null, meta);
    }

    @Test
    void theScannedJarNamesItsModBeforeTheModIsConstructed() throws Exception {
        LegacyModRecord first = mod("first"), second = mod("second");
        mods.add(first);
        mods.add(second);
        Platform1710.containersFirst(LegacyMods.all());
        var found = new ModCandidate(dir.resolve("second-0123.jar").toFile()).getContainedMods();
        assertEquals(1, found.size());
        assertSame(second.platformData, found.get(0));
    }

    @Test
    void aContainerThatIsThereStays() throws Exception {
        LegacyModRecord mod = mod("one");
        Platform1710.containersFirst(List.of(mod));
        Object container = mod.platformData;
        Platform1710.containersFirst(List.of(mod));
        assertSame(container, mod.platformData);
    }
}
