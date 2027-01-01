package org.kylebeep.legacyconnector.compat.mekanism;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import mekanism.api.MekanismAPI;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.server.Bootstrap;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.transform.Forge1201Transformer;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Classes of a mod written with the names in its jar, translated as a jar is, and loaded beside the 1.21.1 build of the library or without any. */
final class OldMod implements Opcodes {
    private OldMod() {}

    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!MekanismAPI.CHEMICAL_REGISTRY.containsKey(MekanismAPI.EMPTY_CHEMICAL_NAME)) {
            Registry.register(MekanismAPI.CHEMICAL_REGISTRY, MekanismAPI.EMPTY_CHEMICAL_NAME, MekanismAPI.EMPTY_CHEMICAL);
        }
    }

    /** The layer's own Forge classes, as the game's translation knows them; without them their calls count as missing. */
    private static ShimIndex index() throws IOException {
        try (InputStream in = Objects.requireNonNull(OldMod.class.getClassLoader().getResourceAsStream(ShimIndex.RESOURCE), ShimIndex.RESOURCE)) {
            return ShimIndex.read(in);
        }
    }

    /** The classes of a jar after its translation, by name. */
    static Map<String, byte[]> translate(Path dir, LegacyVersion source, Map<String, byte[]> classes) throws Exception {
        Path in = dir.resolve(source + "-in.jar"), out = dir.resolve(source + "-out.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(in))) {
            for (var e : classes.entrySet()) {
                jar.putNextEntry(new JarEntry(e.getKey() + ".class"));
                jar.write(e.getValue());
            }
        }
        LegacyJar legacy = new LegacyJar(in);
        legacy.version = LegacyVersion.V1_20_1;
        if (source != LegacyVersion.V1_20_1) legacy.sourceVersion = source;
        new Forge1201Transformer(index()).transform(legacy, out);
        Map<String, byte[]> translated = new HashMap<>();
        try (var jar = new JarFile(out.toFile())) {
            for (String name : classes.keySet()) {
                try (var c = jar.getInputStream(jar.getJarEntry(name + ".class"))) {
                    translated.put(name.replace('/', '.'), c.readAllBytes());
                }
            }
        }
        return translated;
    }

    /** One old call or field: {@code owner.name desc}, as a static method {@code as} that takes the receiver first. */
    record Use(String as, int opcode, String owner, String name, String desc) {}

    static byte[] uses(String name, Use... uses) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, "java/lang/Object", null);
        for (Use u : uses) {
            boolean field = u.opcode == GETSTATIC, made = u.opcode == INVOKESPECIAL, receiver = !field && !made && u.opcode != INVOKESTATIC;
            Type[] args = field ? new Type[0] : Type.getArgumentTypes(u.desc);
            Type result = field ? Type.getType(u.desc) : made ? Type.getObjectType(u.owner) : Type.getReturnType(u.desc);
            String params = (receiver ? "L" + u.owner + ";" : "") + String.join("", Arrays.stream(args).map(Type::getDescriptor).toList());
            var m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, u.as, "(" + params + ")" + result.getDescriptor(), null, null);
            if (made) {
                m.visitTypeInsn(NEW, u.owner);
                m.visitInsn(DUP);
            }
            int slot = 0;
            if (receiver) m.visitVarInsn(ALOAD, slot++);
            for (Type a : args) {
                m.visitVarInsn(a.getOpcode(ILOAD), slot);
                slot += a.getSize();
            }
            if (field) m.visitFieldInsn(GETSTATIC, u.owner, u.name, u.desc);
            else m.visitMethodInsn(u.opcode, u.owner, u.name, u.desc, u.opcode == INVOKEINTERFACE);
            m.visitInsn(result.getOpcode(IRETURN));
            m.visitMaxs(0, 0);
        }
        return w.toByteArray();
    }

    /** Runs one of {@link #uses}. */
    @SuppressWarnings("unchecked")
    static <T> T run(Class<?> uses, String as, Object... args) throws Exception {
        for (var m : uses.getMethods()) if (m.getName().equals(as)) return (T) m.invoke(null, args);
        throw new NoSuchMethodException(as);
    }

    /** The mod's classes; without the library also the layer's own classes over it, so that they miss what they extend. */
    static final class Loader extends ClassLoader {
        private static final String LAYER = "org.kylebeep.legacyconnector.compat.mekanism.";
        private final Map<String, byte[]> classes;
        private final boolean library;

        Loader(Map<String, byte[]> classes, boolean library) {
            super(OldMod.class.getClassLoader());
            this.classes = classes;
            this.library = library;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> known = findLoadedClass(name);
                if (known != null) return known;
                byte[] code = classes.get(name);
                if (code == null && !library) {
                    if (name.startsWith("mekanism.")) throw new ClassNotFoundException(name);
                    if (name.startsWith(LAYER)) {
                        try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (in == null) throw new ClassNotFoundException(name);
                            code = in.readAllBytes();
                        } catch (IOException e) {
                            throw new ClassNotFoundException(name, e);
                        }
                    }
                }
                return code == null ? super.loadClass(name, resolve) : defineClass(name, code, 0, code.length);
            }
        }

        @Override
        public InputStream getResourceAsStream(String file) {
            byte[] code = file.endsWith(".class") ? classes.get(file.substring(0, file.length() - 6).replace('/', '.')) : null;
            return code != null ? new ByteArrayInputStream(code) : super.getResourceAsStream(file);
        }
    }
}
