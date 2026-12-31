package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.tools.ToolProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

/**
 * The molang variables of GeckoLib 4 for Forge 1.20.1 on GeckoLib 4 for 1.21.1. The old library had two classes, {@code LazyVariable} extending mclib's
 * {@code Variable}, and {@code MolangParser.register} takes the parent: a mod that registers a {@code LazyVariable} in its constructor was refused by the
 * JVM's verifier when the two were mapped to unrelated classes, and nothing of the mod was registered (#901). A class compiled against the old API is
 * translated here and run on the new one; both are written down below with the members GeckoLib 4.8.6 and 4.9.6 have.
 */
class GeckoMolangVariables1201Test {
    private static final String LAYER = "org.kylebeep.legacyconnector.v1_20_1.migrate.";
    private static final String NEW_VARIABLE = "software.bernie.geckolib.loading.math.value.Variable";

    private static final Map<String, String> OLD_API = Map.of(
            "com.eliotlash.mclib.math.IValue", "public interface IValue { double get(); }",
            "com.eliotlash.mclib.math.Variable", """
                    public class Variable implements IValue {
                        public Variable(String name, double value) {}
                        public void set(double value) {}
                        public double get() { return 0; }
                        public String getName() { return null; }
                    }""",
            "software.bernie.geckolib.core.molang.LazyVariable", """
                    public class LazyVariable extends com.eliotlash.mclib.math.Variable {
                        public LazyVariable(String name, double value) { super(name, value); }
                        public LazyVariable(String name, java.util.function.DoubleSupplier value) { super(name, 0); }
                        public void set(double value) {}
                        public void set(java.util.function.DoubleSupplier value) {}
                        public double get() { return 0; }
                        public static LazyVariable from(com.eliotlash.mclib.math.Variable variable) { return null; }
                    }""",
            "software.bernie.geckolib.core.molang.MolangParser", """
                    public class MolangParser {
                        public static final MolangParser INSTANCE = null;
                        public void register(com.eliotlash.mclib.math.Variable variable) {}
                        public void setValue(String name, java.util.function.DoubleSupplier value) {}
                        public LazyVariable getVariable(String name) { return null; }
                    }""");

    private static final Map<String, String> NEW_API = Map.of(
            "software.bernie.geckolib.loading.math.MathValue", """
                    public interface MathValue extends java.util.function.DoubleSupplier {
                        double get();
                        default double getAsDouble() { return get(); }
                    }""",
            NEW_VARIABLE, """
                    import java.util.concurrent.atomic.AtomicReference;
                    import java.util.function.DoubleSupplier;
                    public record Variable(String name, AtomicReference<DoubleSupplier> value) implements software.bernie.geckolib.loading.math.MathValue {
                        public Variable(String name, double value) { this(name, () -> value); }
                        public Variable(String name, DoubleSupplier value) { this(name, new AtomicReference<>(value)); }
                        public double get() { return value.get().getAsDouble(); }
                        public void set(double value) { set(() -> value); }
                        public void set(DoubleSupplier value) { this.value.set(value); }
                    }""",
            "software.bernie.geckolib.loading.math.MathParser", """
                    import software.bernie.geckolib.loading.math.value.Variable;
                    public class MathParser {
                        private static final java.util.Map<String, Variable> VARIABLES = new java.util.concurrent.ConcurrentHashMap<>();
                        public static void registerVariable(Variable variable) { VARIABLES.put(variable.name(), variable); }
                        public static Variable getVariableFor(String name) { return VARIABLES.computeIfAbsent(name, key -> new Variable(key, 0)); }
                        public static void setVariable(String name, java.util.function.DoubleSupplier value) { getVariableFor(name).set(value); }
                    }""");

    private static final Map<String, String> MOD = Map.of("mod.Beasts", """
            import com.eliotlash.mclib.math.IValue;
            import com.eliotlash.mclib.math.Variable;
            import software.bernie.geckolib.core.molang.LazyVariable;
            import software.bernie.geckolib.core.molang.MolangParser;
            public class Beasts {
                public static Object lazy(String name) {
                    LazyVariable variable = new LazyVariable(name, 3);
                    MolangParser.INSTANCE.register(variable);
                    return variable;
                }
                public static Object plain(String name) {
                    Variable variable = new Variable(name, 4);
                    MolangParser.INSTANCE.register(variable);
                    return variable;
                }
                public static Object choice(boolean first, String name) {
                    Variable variable = first ? new LazyVariable(name, 5) : new Variable(name, 6);
                    MolangParser.INSTANCE.register(variable);
                    return variable;
                }
                public static Object reference(String name) {
                    java.util.function.Consumer<Variable> register = MolangParser.INSTANCE::register;
                    LazyVariable variable = new LazyVariable(name, () -> 7);
                    register.accept(variable);
                    return variable;
                }
                public static Object found(String name) { return MolangParser.INSTANCE.getVariable(name); }
                public static void value(String name, double value) { MolangParser.INSTANCE.setValue(name, () -> value); }
                public static String name(Object variable) { return ((Variable) variable).getName(); }
                public static double read(Object value) { return ((IValue) value).get(); }
                public static void set(Object variable, double value) { ((Variable) variable).set(value); }
                public static Object copy(Object variable) { return LazyVariable.from((Variable) variable); }
            }""");

    @TempDir Path temp;

    private Path compile(String folder, Map<String, String> sources, Path... needs) throws IOException {
        Path out = Files.createDirectories(temp.resolve(folder));
        List<String> args = new ArrayList<>(List.of("-proc:none", "--release", "17", "-d", out.toString()));
        if (needs.length > 0) args.addAll(List.of("-cp", needs[0].toString()));
        for (Map.Entry<String, String> source : sources.entrySet()) {
            int dot = source.getKey().lastIndexOf('.');
            Path file = temp.resolve(folder + "-source").resolve(source.getKey().replace('.', '/') + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "package " + source.getKey().substring(0, dot) + ";\n" + source.getValue());
            args.add(file.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)), folder);
        return out;
    }

    /** The mod's class as the 1.20.1 pipeline renames and migrates it. */
    private static byte[] translate(byte[] mod) {
        ClassNode node = new ClassNode();
        new ClassReader(mod).accept(new ClassRemapper(node, new SimpleRemapper(Mc1201Tables.get().classes)), 0);
        Mc1201Hierarchy hierarchy = new Mc1201Hierarchy();
        hierarchy.add(node);
        Mc1201Migration.apply(node, hierarchy);
        ClassWriter written = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(written);
        return written.toByteArray();
    }

    /** The translated mod with the new library; the layer's GeckoLib helpers are loaded beside it, as they look the library up by name. */
    private Class<?> beasts(boolean server) throws Exception {
        Path library = compile("new", NEW_API);
        Path mod = compile("mod", MOD, compile("old", OLD_API));
        byte[] translated = translate(Files.readAllBytes(mod.resolve("mod/Beasts.class")));
        ClassLoader game = getClass().getClassLoader();
        return new ClassLoader(game) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> known = findLoadedClass(name);
                    if (known != null) return known;
                    byte[] bytes = bytes(name);
                    return bytes == null ? super.loadClass(name, resolve) : defineClass(name, bytes, 0, bytes.length);
                }
            }

            private byte[] bytes(String name) throws ClassNotFoundException {
                if (name.equals("mod.Beasts")) return translated;
                if (server && name.endsWith(".MathParser")) throw new NoClassDefFoundError("net/minecraft/client/multiplayer/ClientLevel");
                String file = name.replace('.', '/') + ".class";
                try {
                    if (name.startsWith("software.bernie.geckolib.")) return Files.readAllBytes(library.resolve(file));
                    if (!name.startsWith(LAYER + "Gecko")) return null;
                    try (InputStream in = game.getResourceAsStream(file)) {
                        return in.readAllBytes();
                    }
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }.loadClass("mod.Beasts");
    }

    private static Object call(Class<?> mod, String name, Object... args) throws Throwable {
        for (var method : mod.getMethods()) {
            if (!method.getName().equals(name)) continue;
            try {
                return method.invoke(null, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
        throw new AssertionError(name);
    }

    @Test
    void everyKindOfVariableAModRegistersIsTheOneTheLibraryReads() throws Throwable {
        registerAndRead(beasts(false));
    }

    /** 4.9's variable table names client classes; 4.8's named none, and mods register their variables from the constructor on both sides. */
    @Test
    void aDedicatedServerKeepsTheVariablesWithoutTheLibrarysTable() throws Throwable {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        Object before = dist.get(null);
        dist.set(null, Dist.DEDICATED_SERVER);
        try {
            registerAndRead(beasts(true));
        } finally {
            dist.set(null, before);
        }
    }

    private static void registerAndRead(Class<?> mod) throws Throwable {
        Object[][] made = {{call(mod, "lazy", "query.a"), "query.a", 3.0}, {call(mod, "plain", "query.b"), "query.b", 4.0},
                {call(mod, "choice", true, "query.c"), "query.c", 5.0}, {call(mod, "choice", false, "query.d"), "query.d", 6.0},
                {call(mod, "reference", "query.e"), "query.e", 7.0}};
        for (Object[] variable : made) {
            assertEquals(NEW_VARIABLE, variable[0].getClass().getName());
            assertSame(variable[0], call(mod, "found", variable[1]), "GeckoLib's own table holds the mod's variable");
            assertEquals(variable[1], call(mod, "name", variable[0]));
            assertEquals(variable[2], call(mod, "read", variable[0]));
            call(mod, "set", variable[0], 8.0);
            assertEquals(8.0, call(mod, "read", call(mod, "found", variable[1])), "set by the mod, read by the library");
            call(mod, "value", variable[1], 9.0);
            assertEquals(9.0, call(mod, "read", variable[0]), "set through the parser, read by the mod");
        }
    }

    /** {@code LazyVariable.from} took name and value of the moment: the copy goes its own way. */
    @Test
    void aCopiedVariableKeepsNameAndValue() throws Throwable {
        Class<?> mod = beasts(false);
        Object first = call(mod, "lazy", "query.a");
        Object copy = call(mod, "copy", first);
        call(mod, "set", first, 1.0);
        assertEquals("query.a", call(mod, "name", copy));
        assertEquals(3.0, call(mod, "read", copy));
    }
}
