package org.kylebeep.legacyconnector.loader.fabric;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * The code of the installed Minecraft 1.21.1 (as data, no class is loaded): Mojang's own classes and those NeoForge patched. Sinytra Connector compares the
 * same two when it adapts a mixin. Without the files nothing is known, and nothing is concluded.
 */
public final class GameCode implements AutoCloseable {
    public static final GameCode NONE = new GameCode(null, null);
    /** Connector's own setting: it reads the installed libraries only in a production launch. */
    private static final String CONNECTOR_CLEAN = "connector.clean.path";
    private final Path clean, patched;
    private Path universal;
    private ZipFile cleanZip, patchedZip, universalZip;
    private final Map<String, ClassNode> cleanClasses = new HashMap<>(), hostClasses = new HashMap<>();

    /** @param patched a jar with the classes NeoForge changed (it may hold all of them); a class it lacks is Mojang's */
    public GameCode(Path clean, Path patched) {
        this.clean = clean;
        this.patched = patched;
    }

    /** The jars of a production launch, where NeoForge's installer put them, or of a development launch; {@link #NONE} when they are not there. */
    public static GameCode installed() {
        try {
            String libraries = System.getProperty("libraryDirectory");
            if (libraries == null) {
                return development(System.getProperty(CONNECTOR_CLEAN), ClassLoader.getSystemResource("net/minecraft/server/MinecraftServer.class"));
            }
            Class<?> fml = Class.forName("net.neoforged.fml.loading.FMLLoader");
            String side = "CLIENT".equals(String.valueOf(fml.getMethod("getDist").invoke(null))) ? "client" : "server";
            Object info = fml.getMethod("versionInfo").invoke(null);
            String mc = (String) info.getClass().getMethod("mcAndNeoFormVersion").invoke(info);
            String neo = (String) info.getClass().getMethod("neoForgeVersion").invoke(info);
            Path clean = Path.of(libraries, "net", "minecraft", side, mc, side + "-" + mc + "-srg.jar");
            Path patched = Path.of(libraries, "net", "neoforged", "neoforge", neo, "neoforge-" + neo + "-" + side + ".jar");
            if (!Files.isRegularFile(clean) || !Files.isRegularFile(patched)) return NONE;
            GameCode code = new GameCode(clean, patched);
            Path universal = patched.resolveSibling("neoforge-" + neo + "-universal.jar");
            if (Files.isRegularFile(universal)) code.universal = universal;
            return code;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return NONE;
        }
    }

    /**
     * @param clean  Mojang's classes, the file Sinytra Connector is told to use in a development launch
     * @param patched where the class path has a class of Minecraft
     */
    static GameCode development(String clean, URL patched) {
        if (clean == null || clean.isBlank() || patched == null || !"jar".equals(patched.getProtocol())) return NONE;
        try {
            Path mojang = Path.of(clean), host = Path.of(((JarURLConnection) patched.openConnection()).getJarFileURL().toURI());
            return Files.isRegularFile(mojang) && Files.isRegularFile(host) ? new GameCode(mojang, host) : NONE;
        } catch (IOException | URISyntaxException | RuntimeException e) {
            return NONE;
        }
    }

    boolean known() {
        return clean != null && patched != null;
    }

    /** What a cached translation depends on: the versions and the side, which the file names hold. */
    String id() {
        return known() ? clean.getFileName() + "|" + patched.getFileName() : "-";
    }

    /** Mojang's class, null when there is none. */
    synchronized ClassNode clean(String name) {
        return cleanClasses.computeIfAbsent(name, n -> read(cleanZip(), n));
    }

    /** The class the game runs: NeoForge's patched one, else Mojang's. */
    public synchronized ClassNode host(String name) {
        ClassNode known = hostClasses.computeIfAbsent(name, n -> {
            ClassNode patchedClass = read(patchedZip(), n);
            // NeoForge's own classes (its hooks) are in another jar of the installation than the patched game
            return patchedClass != null || universal == null || !n.startsWith("net/neoforged/") ? patchedClass : read(universalZip(), n);
        });
        return known != null ? known : clean(name);
    }

    private ZipFile cleanZip() {
        return cleanZip != null ? cleanZip : (cleanZip = open(clean));
    }

    private ZipFile patchedZip() {
        return patchedZip != null ? patchedZip : (patchedZip = open(patched));
    }

    private ZipFile universalZip() {
        return universalZip != null ? universalZip : (universalZip = open(universal));
    }

    private static ZipFile open(Path jar) {
        try {
            return new ZipFile(jar.toFile());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static ClassNode read(ZipFile zip, String name) {
        ZipEntry e = zip.getEntry(name + ".class");
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, ClassReader.SKIP_FRAMES);
            return n;
        } catch (IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    @Override
    public void close() throws IOException {
        if (cleanZip != null) cleanZip.close();
        if (patchedZip != null) patchedZip.close();
        if (universalZip != null) universalZip.close();
        cleanZip = patchedZip = universalZip = null;
    }
}
