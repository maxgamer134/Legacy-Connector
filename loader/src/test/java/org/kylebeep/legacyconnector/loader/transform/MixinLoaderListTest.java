package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

/** {@link MixinQueue}: the configs a mod's MixinBooter loaders and {@code Mixins.addConfiguration} calls queue with the installed mods (#942). */
class MixinLoaderListTest {
    private static final Map<String, String> LIBRARY = Map.of(
            "zone.rong.mixinbooter.Context", "package zone.rong.mixinbooter; public final class Context { public String mixinConfig() { return null; }"
                    + " public boolean isModPresent(String id) { return false; } }",
            "zone.rong.mixinbooter.ILateMixinLoader", """
                package zone.rong.mixinbooter; public interface ILateMixinLoader { java.util.List<String> getMixinConfigs();
                  default boolean shouldMixinConfigQueue(Context c) { return shouldMixinConfigQueue(c.mixinConfig()); }
                  default boolean shouldMixinConfigQueue(String c) { return true; } }""",
            "net.minecraftforge.fml.common.Loader", """
                package net.minecraftforge.fml.common; public class Loader {
                  public static boolean isModLoaded(String id) { throw new IllegalStateException("no mod list here"); }
                  public static Loader instance() { return new Loader(); }
                  public java.util.Map<String, Object> getIndexedModList() { throw new IllegalStateException("no mod list here"); } }""",
            "org.spongepowered.asm.mixin.Mixins", "package org.spongepowered.asm.mixin; public class Mixins { public static void addConfiguration(String c) {} }",
            "org.spongepowered.asm.mixin.injection.InjectionPoint",
                    "package org.spongepowered.asm.mixin.injection; public abstract class InjectionPoint { public static void register(Class<?> c, String n) {} }");

    private static final Map<String, String> MOD = Map.of(
            "mod.Point", "package mod; public class Point extends org.spongepowered.asm.mixin.injection.InjectionPoint {}",
            // a late loader that leaves configs out of its list
            "mod.Late", """
                package mod; import java.util.*; import net.minecraftforge.fml.common.Loader;
                public class Late implements zone.rong.mixinbooter.ILateMixinLoader {
                  public List<String> getMixinConfigs() {
                    org.spongepowered.asm.mixin.injection.InjectionPoint.register(Point.class, "mod");
                    List<String> out = new ArrayList<>();
                    out.add("mixins.always.json");
                    if (Loader.isModLoaded("present")) out.add("mixins.present.json");
                    if (Loader.isModLoaded("absent")) out.add("mixins.absent.json");
                    return out; } }""",
            // one that lists all and says which to queue, asking through a method handle
            "mod.Asking", """
                package mod; import java.util.*; import java.util.function.Predicate; import net.minecraftforge.fml.common.Loader;
                public class Asking implements zone.rong.mixinbooter.ILateMixinLoader {
                  public List<String> getMixinConfigs() { return List.of("mixins.asked.present.json", "mixins.asked.absent.json", "mixins.context.absent.json"); }
                  public boolean shouldMixinConfigQueue(zone.rong.mixinbooter.Context c) {
                    if (c.mixinConfig().startsWith("mixins.context.")) return c.isModPresent("absent");
                    return shouldMixinConfigQueue(c.mixinConfig()); }
                  public boolean shouldMixinConfigQueue(String config) {
                    Predicate<String> loaded = Loader::isModLoaded;
                    return loaded.test(config.split("[.]")[2]); } }""",
            // one whose answer depends on what cannot be told here: nothing it names is left out
            "mod.Unsure", """
                package mod; import java.util.*; import net.minecraftforge.fml.common.Loader;
                public class Unsure implements zone.rong.mixinbooter.ILateMixinLoader {
                  public List<String> getMixinConfigs() {
                    return Loader.instance().getIndexedModList().get("present") != null ? List.of("mixins.unsure.json") : List.of(); } }""",
            "mod.Boot", """
                package mod; import net.minecraftforge.fml.common.Loader; import org.spongepowered.asm.mixin.Mixins;
                public class Boot { public void construct() {
                  Mixins.addConfiguration("mixins.boot.json");
                  if (Loader.isModLoaded("absent")) Mixins.addConfiguration("mixins.boot.absent.json");
                  if (!Loader.isModLoaded("absent")) Mixins.addConfiguration("mixins.boot.without.json");
                  if (Loader.isModLoaded("present")) Mixins.addConfiguration("mixins.boot.present.json");
                  if (System.nanoTime() > 0) Mixins.addConfiguration("mixins.boot.other.json");
                } }""");

    @Test
    void configsTheModDoesNotQueueAreOff() {
        Map<String, byte[]> all = compile(), mod = new HashMap<>(), library = new HashMap<>();
        all.forEach((name, bytes) -> (name.startsWith("mod/") ? mod : library).put(name, bytes));
        for (String config : List.of("always", "present", "absent", "asked.present", "asked.absent", "context.absent", "unsure", "boot", "boot.absent",
                "boot.without", "boot.present", "boot.other", "unnamed")) {
            mod.put("mixins." + config + ".json", "{}".getBytes(StandardCharsets.UTF_8));
        }
        ClassLoader coremods = new ClassLoader(MixinLoaderListTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                String file = name.replace('.', '/') + ".class";
                byte[] b = library.containsKey(file) ? library.get(file) : mod.get(file);
                if (b == null) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    return c != null ? c : defineClass(name, b, 0, b.length);
                }
            }
        };
        MixinQueue.Decisions d = new MixinQueue(coremods, (name, bytes) -> bytes).decide(mod, LegacyModSet.of("present"::equals, List.of(), "1.12.2"));
        assertEquals(Set.of("mixins.absent.json", "mixins.asked.absent.json", "mixins.context.absent.json", "mixins.boot.absent.json"), d.off(), d.notes().toString());
        assertTrue(d.notes().stream().anyMatch(n -> n.contains("mod.Unsure")), d.notes().toString());
    }

    private static Map<String, byte[]> compile() {
        Map<String, String> sources = new HashMap<>(LIBRARY);
        sources.putAll(MOD);
        Map<String, byte[]> out = new HashMap<>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        var files = new javax.tools.ForwardingJavaFileManager<>(compiler.getStandardFileManager(null, null, null)) {
            @Override
            public JavaFileObject getJavaFileForOutput(Location l, String name, JavaFileObject.Kind kind, javax.tools.FileObject sibling) {
                return new SimpleJavaFileObject(URI.create("mem:///" + name.replace('.', '/') + ".class"), kind) {
                    @Override
                    public java.io.OutputStream openOutputStream() {
                        return new ByteArrayOutputStream() {
                            @Override
                            public void close() {
                                out.put(name.replace('.', '/') + ".class", toByteArray());
                            }
                        };
                    }
                };
            }
        };
        List<JavaFileObject> units = sources.entrySet().stream().map(e -> (JavaFileObject) new SimpleJavaFileObject(
                URI.create("mem:///" + e.getKey().replace('.', '/') + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignore) {
                return e.getValue();
            }
        }).collect(Collectors.toList());
        var errors = new java.io.StringWriter();
        assertTrue(compiler.getTask(errors, files, null, List.of("-proc:none"), null, units).call(), errors.toString());
        return out;
    }
}
