package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.EmbeddedJar;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;

/** Code of a 1.7.10 jar that runs before the translation without a coremod plugin: its late mixin loader's list and its manifest's tweaker. */
class LateMixinLists1710Test {
    // the loaded classes keep their jars open, and Windows deletes no open file
    @TempDir(cleanup = CleanupMode.NEVER)
    Path temp;

    private static final String API = "com/gtnewhorizon/gtnhmixins/";
    /** The library's own types, as far as mods compile against them; they are not in the mods' jars. */
    private static final Map<String, String> LIBRARY = Map.of(
            API + "ILateMixinLoader", "package com.gtnewhorizon.gtnhmixins; public interface ILateMixinLoader { String getMixinConfig(); java.util.List<String> getMixins(java.util.Set<String> mods); }",
            API + "IEarlyMixinLoader", "package com.gtnewhorizon.gtnhmixins; public interface IEarlyMixinLoader { String getMixinConfig(); java.util.List<String> getMixins(java.util.Set<String> coremods); }",
            API + "LateMixin", "package com.gtnewhorizon.gtnhmixins; @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface LateMixin {}",
            API + "builders/IBaseTransformer", "package com.gtnewhorizon.gtnhmixins.builders; public interface IBaseTransformer { enum Phase { EARLY, LATE } enum Side { COMMON, CLIENT, SERVER } }",
            API + "builders/ITargetMod", "package com.gtnewhorizon.gtnhmixins.builders; public interface ITargetMod { TargetModBuilder getBuilder(); }",
            API + "builders/TargetModBuilder", "package com.gtnewhorizon.gtnhmixins.builders; public class TargetModBuilder implements ITargetMod {"
                    + " public TargetModBuilder setModId(String s) { return this; } public TargetModBuilder getBuilder() { return this; } }",
            API + "builders/AbstractBuilder", "package com.gtnewhorizon.gtnhmixins.builders; public abstract class AbstractBuilder {}",
            API + "builders/MixinBuilder", "package com.gtnewhorizon.gtnhmixins.builders; public class MixinBuilder extends AbstractBuilder { public MixinBuilder() {}"
                    + " public MixinBuilder addCommonMixins(String... s) { return this; } public MixinBuilder addClientMixins(String... s) { return this; }"
                    + " public MixinBuilder setApplyIf(java.util.function.Supplier<Boolean> s) { return this; } public MixinBuilder addRequiredMod(ITargetMod m) { return this; }"
                    + " public MixinBuilder addExcludedMod(ITargetMod m) { return this; } public MixinBuilder setPhase(IBaseTransformer.Phase p) { return this; } }",
            API + "builders/IMixins", "package com.gtnewhorizon.gtnhmixins.builders; public interface IMixins extends IBaseTransformer { MixinBuilder getBuilder();"
                    + " static <E extends Enum<E> & IMixins> java.util.List<String> getLateMixins(Class<E> c, java.util.Set<String> mods) { return null; } }");

    private static final String LOADER = """
            package lists;
            import com.gtnewhorizon.gtnhmixins.*; import com.gtnewhorizon.gtnhmixins.builders.*; import java.util.*;
            @LateMixin public class Loader implements ILateMixinLoader {
              enum Mods implements ITargetMod { OTHER("othermod"), ABSENT("absent"); final TargetModBuilder b; Mods(String id) { b = new TargetModBuilder().setModId(id); }
                public TargetModBuilder getBuilder() { return b; } }
              enum All implements IMixins {
                ONE(new MixinBuilder().addCommonMixins("other.One").addRequiredMod(Mods.OTHER).setPhase(IBaseTransformer.Phase.LATE)),
                TWO(new MixinBuilder().addCommonMixins("absent.Two").addRequiredMod(Mods.ABSENT).setPhase(IBaseTransformer.Phase.LATE)),
                NOT(new MixinBuilder().addCommonMixins("other.Without").addExcludedMod(Mods.OTHER).setPhase(IBaseTransformer.Phase.LATE)),
                OFF(new MixinBuilder().addCommonMixins("other.Off").setApplyIf(() -> cpw.mods.fml.common.Loader.isModLoaded("absent")).setPhase(IBaseTransformer.Phase.LATE)),
                CLIENT(new MixinBuilder().addClientMixins("other.Screen").setPhase(IBaseTransformer.Phase.LATE)),
                EARLY(new MixinBuilder().addCommonMixins("Early").setPhase(IBaseTransformer.Phase.EARLY));
                final MixinBuilder b; All(MixinBuilder b) { this.b = b; } public MixinBuilder getBuilder() { return b; } }
              public String getMixinConfig() { return "mixins.lists.late.json"; }
              public List<String> getMixins(Set<String> mods) { return IMixins.getLateMixins(All.class, mods); }
            }
            """;

    private LegacyJar jar(String name, Map<String, String> sources, String config) throws Exception {
        Path api = temp.resolve("api.jar");
        if (!Files.exists(api)) EmbeddedJar.find("/META-INF/legacyconnector/coremod-api/1.7.10").extract(api);
        Path src = Files.createDirectories(temp.resolve("src-" + name)), classes = Files.createDirectories(temp.resolve("classes-" + name));
        List<String> args = new ArrayList<>(List.of("-proc:none", "-nowarn", "-cp", api + File.pathSeparator + System.getProperty("java.class.path"), "-d", classes.toString()));
        Map<String, String> all = new java.util.TreeMap<>(LIBRARY);
        all.putAll(sources);
        all.put("cpw/mods/fml/common/Loader", "package cpw.mods.fml.common; public class Loader { public static boolean isModLoaded(String id) { throw new IllegalStateException(); } }");
        for (var e : all.entrySet()) {
            Path f = src.resolve(e.getKey() + ".java");
            Files.createDirectories(f.getParent());
            args.add(Files.writeString(f, e.getValue()).toString());
        }
        var errors = new java.io.ByteArrayOutputStream();
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, errors, args.toArray(String[]::new)), errors::toString);
        Path jar = temp.resolve(name + ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar)); var walk = Files.walk(classes)) {
            if (config != null) {
                out.putNextEntry(new JarEntry(config));
                out.write("{\"package\":\"lists.mixins\"}".getBytes(StandardCharsets.UTF_8));
            }
            for (Path f : walk.filter(Files::isRegularFile).toList()) {
                String entry = classes.relativize(f).toString().replace('\\', '/');
                if (entry.startsWith("com/") || entry.startsWith("cpw/")) continue;
                out.putNextEntry(new JarEntry(entry));
                out.write(Files.readAllBytes(f));
            }
        }
        LegacyJar j = new LegacyJar(jar);
        j.version = LegacyVersion.V1_7_10;
        return j;
    }

    private LegacyCoreModTransformers load(LegacyJar jar) throws Exception {
        return LegacyCoreModTransformers.load(List.of(jar), Files.createTempDirectory(temp, "cache-"), temp, "SERVER", null, jar.version);
    }

    private static LegacyModSet mods() {
        LegacyModDecl other = new LegacyModDecl();
        other.legacyId = "othermod";
        return LegacyModSet.of("othermod"::equals, List.of(other), "1.7.10");
    }

    @Test
    void theModsListForThisModSetIsAsked() throws Exception {
        LegacyJar j = jar("lists", Map.of("lists/Loader", LOADER), "mixins.lists.late.json");
        assertTrue(LateMixinLists1710.asks(j.path));
        var lists = load(j).lateMixins();
        var server = lists.decide(j.path, null, List.of(), mods(), "SERVER");
        assertEquals(List.of(), server.notes());
        assertEquals(Map.of("mixins.lists.late.json", Set.of("other.One")), server.listed());
        assertEquals(Set.of("other.One", "other.Screen"), lists.decide(j.path, null, List.of(), mods(), "CLIENT").listed().get("mixins.lists.late.json"));
        assertEquals(Set.of("other.Without"), lists.decide(j.path, null, List.of(), LegacyModSet.of(id -> false, List.of(), "1.7.10"), "SERVER").listed().get("mixins.lists.late.json"));
    }

    /** FML's own containers are in the set the library hands over; Minecraft is not. */
    @Test
    void theGamesOwnContainersAreInTheSet() throws Exception {
        String asks = LOADER.replace("return IMixins.getLateMixins(All.class, mods);",
                "List<String> l = new ArrayList<>(new TreeSet<>(mods)); for (String s : new String[] {\"Forge\", \"forge\", \"Minecraft\", \"othermod\"}) l.add(s + mods.contains(s)); return l;");
        LegacyJar j = jar("builtin", Map.of("lists/Loader", asks), "mixins.lists.late.json");
        assertEquals(Set.of("FML", "Forge", "mcp", "othermod", "Forgetrue", "forgefalse", "Minecraftfalse", "othermodtrue"),
                load(j).lateMixins().decide(j.path, null, List.of(), mods(), "SERVER").listed().get("mixins.lists.late.json"));
    }

    @Test
    void aLoaderThatFailsIsNamed() throws Exception {
        LegacyJar j = jar("fails", Map.of("lists/Loader", LOADER.replace("return IMixins.getLateMixins(All.class, mods);", "throw new IllegalStateException(\"no\");")), "mixins.lists.late.json");
        var d = load(j).lateMixins().decide(j.path, null, List.of(), mods(), "SERVER");
        assertEquals(Map.of(), d.listed());
        assertEquals(1, d.notes().size());
        assertTrue(d.notes().get(0).contains("lists.Loader") && d.notes().get(0).contains("IllegalStateException: no"), d.notes().get(0));
    }

    /** The early list is made from the other coremods. */
    @Test
    void theCoremodsEarlyListIsAsked() throws Exception {
        String core = "package lists; import java.util.*; public class Core implements com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader { public String getMixinConfig() { return \"mixins.lists.early.json\"; }"
                + " public List<String> getMixins(Set<String> c) { return c.contains(\"another.Core\") ? List.of(\"MixinCow\") : List.of(); } }";
        LegacyJar j = jar("early", Map.of("lists/Loader", LOADER, "lists/Core", core), "mixins.lists.early.json");
        var d = load(j).lateMixins().decide(j.path, "lists.Core", List.of("lists.Core", "another.Core"), mods(), "SERVER");
        assertEquals(List.of(), d.notes());
        assertEquals(Set.of("MixinCow"), d.listed().get("mixins.lists.early.json"));
        assertEquals(Set.of("other.One"), d.listed().get("mixins.lists.late.json"));
    }

    /** The mod's settings decide in that code: another value translates the jar again, a comment does not. */
    @Test
    void theModsConfigFileIsPartOfTheKey() throws Exception {
        LegacyJar j = jar("keyed", Map.of("lists/Loader", LOADER, "lists/Settings", "package lists; class Settings { String file() { return \"lists.cfg\"; } }"), "mixins.lists.late.json");
        Path cfg = Files.createDirectories(temp.resolve("config")).resolve("lists.cfg");
        try {
            String on = key(j, cfg, "# text\nB:cow=true\n");
            assertEquals(on, key(j, cfg, "# another text\nB:cow=true\n"));
            assertFalse(on.equals(key(j, cfg, "# text\nB:cow=false\n")));
        } finally {
            MixinToggleConfigs.configure(null);
        }
    }

    private String key(LegacyJar j, Path cfg, String text) throws Exception {
        Files.writeString(cfg, text);
        MixinToggleConfigs.configure(temp);
        var md = java.security.MessageDigest.getInstance("SHA-256");
        MixinToggleConfigs.updateDigest(md, j.path);
        return java.util.HexFormat.of().formatHex(md.digest());
    }

    @Test
    void theManifestsTweakerRegistersItsTransformer() throws Exception {
        String tweaker = """
                package tweak; import java.io.File; import java.util.List; import net.minecraft.launchwrapper.*;
                public class Tweaker implements ITweaker {
                  public void acceptOptions(List<String> a, File g, File s, String p) {} public String getLaunchTarget() { return ""; } public String[] getLaunchArguments() { return new String[0]; }
                  public void injectIntoClassLoader(LaunchClassLoader l) { l.registerTransformer("tweak.Runs"); } }
                """;
        String transformer = """
                package tweak; import org.objectweb.asm.*; import org.objectweb.asm.tree.*;
                public class Runs implements net.minecraft.launchwrapper.IClassTransformer {
                  public byte[] transform(String name, String transformed, byte[] bytes) {
                    if (bytes == null || !name.endsWith(".Tile")) return bytes;
                    ClassNode c = new ClassNode(); new ClassReader(bytes).accept(c, 0); c.interfaces.add("java/lang/Runnable");
                    ClassWriter w = new ClassWriter(0); c.accept(w); return w.toByteArray(); } }
                """;
        LegacyJar j = jar("tweak", Map.of("tweak/Tweaker", tweaker, "tweak/Runs", transformer, "tweak/Tile", "package tweak; public class Tile {}"), null);
        j.tweakClass = "tweak.Tweaker";
        assertTrue(j.changesClasses());
        LegacyCoreModTransformers t = load(j);
        assertFalse(t.isEmpty());
        byte[] tile = Files.readAllBytes(temp.resolve("classes-tweak/tweak/Tile.class"));
        assertArrayEquals(new String[] {"java/lang/Runnable"}, new ClassReader(t.apply("tweak.Tile", tile)).getInterfaces());
    }

    @Test
    void theLayersOwnWorkIsNoTweakerOfTheMod() {
        LegacyJar j = new LegacyJar(Path.of("a.jar"));
        j.version = LegacyVersion.V1_7_10;
        for (String theirs : new String[] {null, " ", "org.spongepowered.asm.launch.MixinTweaker", "cpw.mods.fml.common.launcher.FMLTweaker"}) {
            j.tweakClass = theirs;
            assertEquals(null, j.ownTweaker());
            assertFalse(j.changesClasses());
        }
        j.tweakClass = " tweak.Tweaker ";
        assertEquals("tweak.Tweaker", j.ownTweaker());
        j.version = LegacyVersion.V1_12_2;
        assertEquals(null, j.ownTweaker());
    }
}
