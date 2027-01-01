package org.kylebeep.legacyconnector.testsupport;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleFinder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.kylebeep.legacyconnector.modprobes.ModProbes;

/**
 * {@link ModProbes} loaded as a translated mod's classes: from a module of their own whose provenance file names the version the mod is hosted as, which is
 * what {@code LegacyCallers} reads.
 */
public final class ModJars {
    private final ClassLoader loader;

    private ModJars(ClassLoader loader) {
        this.loader = loader;
    }

    public static ModJars hostedAs(Path dir, String legacyVersion) throws IOException, ReflectiveOperationException {
        return hostedAs(dir, legacyVersion, legacyVersion);
    }

    /** A jar written for {@code sourceVersion} and hosted as {@code legacyVersion}. */
    public static ModJars hostedAs(Path dir, String legacyVersion, String sourceVersion) throws IOException, ReflectiveOperationException {
        String name = "modprobes" + sourceVersion.replace(".", "");
        Path jar = dir.resolve(name + ".jar");
        ClassLoader parent = ModProbes.class.getClassLoader();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Class<?> c : ModProbes.class.getDeclaredClasses()) {
                String entry = c.getName().replace('.', '/') + ".class";
                out.putNextEntry(new ZipEntry(entry));
                try (InputStream in = parent.getResourceAsStream(entry)) {
                    out.write(in.readAllBytes());
                }
            }
            out.putNextEntry(new ZipEntry("META-INF/legacyconnector/provenance.json"));
            String source = sourceVersion.equals(legacyVersion) ? "" : ", \"sourceVersion\": \"" + sourceVersion + "\"";
            out.write(("{\"legacyVersion\": \"" + legacyVersion + "\"" + source + "}").getBytes(StandardCharsets.UTF_8));
        }
        var configuration = ModuleLayer.boot().configuration().resolve(ModuleFinder.of(jar), ModuleFinder.of(), List.of(name));
        var layer = ModuleLayer.defineModulesWithOneLoader(configuration, List.of(ModuleLayer.boot()), parent);
        return new ModJars(layer.layer().findLoader(name));
    }

    /** The mod's copy of a probe class, as the game class {@code as}: its own type is the test's copy. */
    public <S> Class<? extends S> get(Class<? extends S> probe, Class<S> as) throws ClassNotFoundException {
        return loader.loadClass(probe.getName()).asSubclass(as);
    }
}
