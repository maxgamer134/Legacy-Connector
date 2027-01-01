package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.EmbeddedJar;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;

/** A coremod whose plugin adds a second plugin of its jar with FML's private {@code CoreModManager.loadCoreMod}: that one's transformer is applied too. */
class PluginLoadsPluginTest {
    // the loaded transformers keep their jars open, and Windows deletes no open file
    @TempDir(cleanup = CleanupMode.NEVER)
    Path temp;

    private static final String TRANSFORMER = """
            package twoplugins;
            import org.objectweb.asm.*;
            import org.objectweb.asm.tree.*;
            public class ATransformer implements net.minecraft.launchwrapper.IClassTransformer {
                public byte[] transform(String name, String transformed, byte[] bytes) {
                    if (bytes == null || !name.endsWith(".Tile")) return bytes;
                    ClassNode c = new ClassNode();
                    new ClassReader(bytes).accept(c, 0);
                    c.interfaces.add("java/lang/Runnable");
                    ClassWriter w = new ClassWriter(0);
                    c.accept(w);
                    return w.toByteArray();
                }
            }
            """;

    private static String plugin(String fml, String head, String name, String body, String transformers) {
        return """
                package twoplugins;
                import %1$s.IFMLLoadingPlugin;
                %2$s
                public class %3$s implements IFMLLoadingPlugin {
                    %4$s
                    public String[] getASMTransformerClass() { return new String[] {%5$s}; }
                    public String getModContainerClass() { return null; }
                    public String getSetupClass() { return null; }
                    public void injectData(java.util.Map<String, Object> data) {}
                    public String getAccessTransformerClass() { return null; }
                }
                """.formatted(fml, head, name, body, transformers);
    }

    /** The interfaces of a class of the mod after its transformers; the second plugin asks for the Minecraft version {@code wanted}. */
    private String[] interfacesOfTile(LegacyVersion version, String fml, String wanted) throws Exception {
        Path at = Files.createTempDirectory(temp, "mod-"), api = at.resolve("api.jar"), classes = Files.createDirectories(at.resolve("classes"));
        EmbeddedJar.find("/META-INF/legacyconnector/coremod-api/" + version.id()).extract(api);
        String first = plugin(fml, "", "First", """
                static {
                        try {
                            var m = Class.forName("%s.CoreModManager").getDeclaredMethod("loadCoreMod", net.minecraft.launchwrapper.LaunchClassLoader.class, String.class, java.io.File.class);
                            m.setAccessible(true);
                            // not Method.invoke: the loader sends that through the runtime, which this test has none of
                            java.lang.invoke.MethodHandles.lookup().unreflect(m).invokeWithArguments(net.minecraft.launchwrapper.Launch.classLoader, "twoplugins.Second", null);
                        } catch (Throwable e) {
                            throw new RuntimeException(e);
                        }
                    }
                """.formatted(fml), "");
        String second = plugin(fml, "@IFMLLoadingPlugin.MCVersion(\"" + wanted + "\")", "Second", "", "\"twoplugins.ATransformer\"");
        List<String> args = new ArrayList<>(List.of("-proc:none", "-nowarn", "-cp", api + File.pathSeparator + System.getProperty("java.class.path"), "-d", classes.toString()));
        for (String[] f : new String[][] {{"First", first}, {"Second", second}, {"ATransformer", TRANSFORMER}, {"Tile", "package twoplugins; public class Tile {}"}}) {
            args.add(Files.writeString(at.resolve(f[0] + ".java"), f[1]).toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)));
        Path file = at.resolve("twoplugins.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file)); var files = Files.list(classes.resolve("twoplugins"))) {
            for (Path f : files.toList()) {
                out.putNextEntry(new JarEntry("twoplugins/" + f.getFileName()));
                out.write(Files.readAllBytes(f));
            }
        }
        LegacyJar jar = new LegacyJar(file);
        jar.version = version;
        jar.coreModClass = "twoplugins.First";
        var loaded = LegacyCoreModTransformers.load(List.of(jar), Files.createTempDirectory(at, "cache-"), at, "SERVER", null, version);
        return new ClassReader(loaded.apply("twoplugins.Tile", Files.readAllBytes(classes.resolve("twoplugins/Tile.class")))).getInterfaces();
    }

    @Test
    void thePluginAPluginAddsIsUsed() throws Exception {
        assertArrayEquals(new String[] {"java/lang/Runnable"}, interfacesOfTile(LegacyVersion.V1_7_10, "cpw.mods.fml.relauncher", "1.7.10"));
        assertArrayEquals(new String[] {"java/lang/Runnable"}, interfacesOfTile(LegacyVersion.V1_12_2, "net.minecraftforge.fml.relauncher", "1.12.2"));
    }

    @Test
    void oneForAnotherMinecraftIsLeftOut() throws Exception {
        assertArrayEquals(new String[0], interfacesOfTile(LegacyVersion.V1_7_10, "cpw.mods.fml.relauncher", "1.6.4"));
    }
}
