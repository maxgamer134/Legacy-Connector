package org.kylebeep.legacyconnector.originalcheck.modern;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformerFactory;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IGlobalPropertyService;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.IPropertyKey;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.service.MixinServiceAbstract;

/** Mixin for {@link Mixed}: classes and class files come from its class path. */
public final class MixinStart extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
    /** The function {@link Mixed} gives each class to. */
    public static BiFunction<String, byte[], byte[]> start(String configs) throws Exception {
        System.setProperty("mixin.service", MixinStart.class.getName());
        System.setProperty("mixin.bootstrapService", Bootstrap.class.getName());
        // the layer's plugin asks for both while it decides which mixins apply
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        // as in a player's game: in a development start some of today's classes throw where they only complain otherwise
        var production = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("production");
        production.setAccessible(true);
        production.set(null, true);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.SERVER);
        for (String config : configs.split(",")) Mixins.addConfiguration(config);
        IMixinTransformer transformer = ((MixinStart) MixinService.getService()).getInternal(IMixinTransformerFactory.class).createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        Map<String, java.util.Set<String>> opened = opened();
        return (name, code) -> {
            var open = code == null ? null : opened.get(name);
            if (open != null) code = open(code, open);
            synchronized (transformer) {
                if (code != null) return transformer.transformClassBytes(name, name, code);
                byte[] extra = com.llamalad7.mixinextras.utils.ClassGenUtils.getDefinitions().get(name);
                return extra != null ? extra : name.startsWith("org.spongepowered.asm.synthetic.") ? transformer.generateClass(MixinEnvironment.getDefaultEnvironment(), name) : null;
            }
        };
    }

    /** The access transformer the layer wrote into the translated jar, the first on the class path: class to its members, "" for the class itself. */
    private static Map<String, java.util.Set<String>> opened() throws java.io.IOException {
        Map<String, java.util.Set<String>> out = new java.util.HashMap<>();
        try (InputStream in = MixinStart.class.getClassLoader().getResourceAsStream("META-INF/accesstransformer.cfg")) {
            if (in == null) return out;
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().toList()) {
                String[] p = line.replaceFirst("#.*", "").trim().split("\\s+");
                if (p.length > 1) out.computeIfAbsent(p[1], k -> new java.util.HashSet<>()).add(p.length > 2 ? p[2] : "");
            }
        }
        System.out.println("opened: members of " + out.size() + " classes");
        return out;
    }

    private static byte[] open(byte[] code, java.util.Set<String> members) {
        var read = new org.objectweb.asm.ClassReader(code);
        var write = new org.objectweb.asm.ClassWriter(0);
        read.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9, write) {
            private int open(int access, String member) {
                return members.contains(member) ? access & ~7 & ~org.objectweb.asm.Opcodes.ACC_FINAL | org.objectweb.asm.Opcodes.ACC_PUBLIC : access;
            }

            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] faces) {
                super.visit(version, open(access, ""), name, signature, superName, faces);
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                return super.visitField(open(access, name), name, desc, signature, value);
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] thrown) {
                return super.visitMethod(open(access, name + desc), name, desc, signature, thrown);
            }
        }, 0);
        return write.toByteArray();
    }

    /** Mixin asks for one by its name. */
    public static final class Bootstrap implements org.spongepowered.asm.service.IMixinServiceBootstrap {
        @Override
        public String getName() {
            return "OriginalCheck";
        }

        @Override
        public String getServiceClassName() {
            return MixinStart.class.getName();
        }

        @Override
        public void bootstrap() {}
    }

    @Override
    public String getName() {
        return "OriginalCheck";
    }

    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public void prepare() {}

    @Override
    public IClassProvider getClassProvider() {
        return this;
    }

    @Override
    public IClassBytecodeProvider getBytecodeProvider() {
        return this;
    }

    @Override
    public ITransformerProvider getTransformerProvider() {
        return null;
    }

    @Override
    public IClassTracker getClassTracker() {
        return null;
    }

    @Override
    public IMixinAuditTrail getAuditTrail() {
        return null;
    }

    @Override
    public Collection<String> getPlatformAgents() {
        return List.of();
    }

    @Override
    public IContainerHandle getPrimaryContainer() {
        return new ContainerHandleVirtual("original-check");
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return MixinStart.class.getClassLoader().getResourceAsStream(name);
    }

    @Override
    @Deprecated
    public URL[] getClassPath() {
        return new URL[0];
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return findClass(name, true);
    }

    @Override
    public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
        return Class.forName(name, initialize, MixinStart.class.getClassLoader());
    }

    @Override
    public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
        return findClass(name, initialize);
    }

    @Override
    public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
        return getClassNode(name, true, 0);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
        return getClassNode(name, runTransformers, 0);
    }

    // not an @Override: only later Mixin builds have the variant with reader flags
    public ClassNode getClassNode(String name, boolean runTransformers, int readerFlags) throws ClassNotFoundException, IOException {
        try (InputStream in = getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (in == null) throw new ClassNotFoundException(name);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, readerFlags);
            return node;
        }
    }

    /** Mixin's global properties, a map. */
    public static final class Properties implements IGlobalPropertyService {
        private record Key(String name) implements IPropertyKey {}

        private final Map<IPropertyKey, Object> values = new HashMap<>();

        @Override
        public IPropertyKey resolveKey(String name) {
            return new Key(name);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getProperty(IPropertyKey key) {
            return (T) values.get(key);
        }

        @Override
        public void setProperty(IPropertyKey key, Object value) {
            values.put(key, value);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getProperty(IPropertyKey key, T fallback) {
            return (T) values.getOrDefault(key, fallback);
        }

        @Override
        public String getPropertyString(IPropertyKey key, String fallback) {
            Object value = values.get(key);
            return value == null ? fallback : value.toString();
        }
    }
}
