package org.kylebeep.legacyconnector;

import com.google.gson.JsonObject;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Map;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** A hosted mod as the runtime knows it: the translated jar it was loaded from and the place its own jar had when it was translated. */
public final class HostedRecords {
    private HostedRecords() {}

    @SuppressWarnings("unchecked")
    private static <T> T answers(Class<T> type, Map<String, Object> values) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> values.get(m.getName()));
    }

    public static LegacyModRecord of(String version, String id, Path translated, Path source) {
        return of(version, id, "example.Main", translated, source);
    }

    public static LegacyModRecord of(String version, String id, String mainClass, Path translated, Path source) {
        IModFile file = answers(IModFile.class, Map.of("getFilePath", translated));
        IModInfo info = answers(IModInfo.class, Map.of("getModId", id, "getNamespace", id, "getVersion", new org.apache.maven.artifact.versioning.DefaultArtifactVersion("1"),
                "getOwningFile", answers(IModFileInfo.class, Map.of("getFile", file))));
        ModContainer container = new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("sourcePath", source.toString());
        return new LegacyModRecord(version, id, mainClass, container, null, meta);
    }
}
