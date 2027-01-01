import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.*;
import org.spongepowered.asm.mixin.transformer.ext.*;
import org.spongepowered.asm.service.*;

/**
 * Applies the mixins of a set of jars to the classes they target, with the game's own Mixin and without the game. Driven by tools/dev/mixin_apply.py
 * (docs/wiki/Development.md, "Applying mixins without the game").
 * args: <report> <NeoForge merged jar> <layer class and resource folders, or -> <work folder> <list of jars, one per line>
 * Report lines: "APPLIED <class>", then one "  <handler> <calls>" line per handler a mixin brought; "FAIL <class>", then the chain of causes.
 * With the layer its own mixins are in the set and its real step before the mixins of a class (LegacyMixinPlugin's extension) runs. Config plugins are
 * left out: they ask the running loader, so a mixin that is only for a pack without some mod is applied too.
 */
public class MixinApply {
    private static final Pattern PLUGIN = Pattern.compile("\"plugin\"\\s*:\\s*\"[^\"]*\"\\s*,|,\\s*\"plugin\"\\s*:\\s*\"[^\"]*\"");
    private static final Pattern HANDLER = Pattern.compile("([A-Za-z]+)\\$[a-z]{3}[0-9a-f]{3}\\$(.+?)(?:\\$mixinextras\\$bridge\\$\\d+)?");
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    static URLClassLoader files;
    static IMixinTransformerFactory factory;
    static final Map<String, byte[]> configs = new HashMap<>();
    static final Set<String> configOrder = new LinkedHashSet<>();
    static final Set<String> targets = new TreeSet<>();

    public static void main(String[] args) throws Exception {
        boolean layer = !args[2].equals("-");
        List<Path> roots = new ArrayList<>();
        if (layer) for (String folder : args[2].split(java.io.File.pathSeparator)) roots.add(Path.of(folder));
        int layerRoots = roots.size();
        for (String jar : Files.readAllLines(Path.of(args[4]))) if (!jar.isBlank()) add(Path.of(jar.strip()), Path.of(args[3]), roots, 0);
        roots.add(Path.of(args[1]));
        List<URL> urls = new ArrayList<>();
        for (Path p : roots) urls.add(p.toUri().toURL());
        files = new URLClassLoader(urls.toArray(new URL[0]), MixinApply.class.getClassLoader());
        Thread.currentThread().setContextClassLoader(files); // the layer's step finds the jars and their translation notes through it

        if (layer) { // one mod over several folders
            Map<String, byte[]> own = new HashMap<>();
            for (Path root : roots.subList(0, layerRoots)) readFolder(root, own);
            scan(own);
        }
        for (Path p : roots.subList(layerRoots, roots.size() - 1)) scan(readJar(p));

        MixinBootstrap.init();
        for (String config : configOrder) {
            try {
                Mixins.addConfiguration(config);
            } catch (Throwable t) {
                System.out.println("config " + config + " left out: " + t);
            }
        }
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        for (String p : new String[] {"INIT", "DEFAULT"}) phase.invoke(null, MixinEnvironment.Phase.forName(p));
        MixinEnvironment env = MixinEnvironment.getDefaultEnvironment();
        env.setSide(MixinEnvironment.Side.CLIENT);
        IMixinTransformer transformer = factory.createTransformer();
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        if (layer) {
            var step = Class.forName("org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin$Extension").getDeclaredConstructor();
            step.setAccessible(true);
            ((Extensions) transformer.getExtensions()).add((IExtension) step.newInstance());
        }

        int applied = 0, failed = 0;
        try (PrintWriter out = new PrintWriter(args[0], StandardCharsets.UTF_8)) {
            for (String target : targets) {
                byte[] bytes = bytes(target);
                if (bytes == null) continue; // a mod that is not in the set
                String name = target.replace('/', '.');
                try {
                    byte[] result = transformer.transformClass(env, name, bytes);
                    applied++;
                    out.println("APPLIED " + name);
                    handlers(result).forEach((handler, calls) -> out.println("  " + handler + " " + calls));
                } catch (Throwable t) {
                    failed++;
                    out.println("FAIL " + name);
                    for (Throwable c = t; c != null; c = c.getCause()) out.println("  " + c.getClass().getSimpleName() + ": " + String.valueOf(c.getMessage()).lines().findFirst().orElse(""));
                }
            }
        }
        System.out.println("classes " + (applied + failed) + ", applied " + applied + ", failed " + failed + ", configs " + configOrder.size());
        System.exit(0);
    }

    /** A jar and the jars inside it, which are written to the work folder. */
    private static void add(Path jar, Path work, List<Path> out, int depth) throws IOException {
        out.add(jar);
        if (depth == 3) return;
        try (ZipFile z = new ZipFile(jar.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) {
                if (!e.getName().endsWith(".jar") || e.getName().toLowerCase(Locale.ROOT).contains("mixinextras")) continue; // the class path has it
                Path nested = work.resolve(out.size() + "-" + e.getName().replaceAll(".*/", ""));
                try (InputStream in = z.getInputStream(e)) {
                    Files.write(nested, in.readAllBytes());
                }
                try {
                    add(nested, work, out, depth + 1);
                } catch (ZipException notAJar) {
                    out.remove(nested);
                }
            }
        }
    }

    private static boolean wanted(String name) {
        return name.endsWith(".class") || name.endsWith(".json") && name.indexOf('/') < 0 || name.equals("META-INF/neoforge.mods.toml") || name.equals("META-INF/MANIFEST.MF");
    }

    private static Map<String, byte[]> readJar(Path jar) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipFile z = new ZipFile(jar.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) {
                if (!wanted(e.getName())) continue;
                try (InputStream in = z.getInputStream(e)) {
                    out.put(e.getName(), in.readAllBytes());
                }
            }
        }
        return out;
    }

    private static void readFolder(Path root, Map<String, byte[]> out) throws IOException {
        try (Stream<Path> all = Files.walk(root)) {
            for (Path p : (Iterable<Path>) all.filter(Files::isRegularFile)::iterator) {
                String name = root.relativize(p).toString().replace('\\', '/');
                if (wanted(name)) out.putIfAbsent(name, Files.readAllBytes(p));
            }
        }
    }

    /** Notes the mixin configs a mod declares and the classes its mixins target. */
    private static void scan(Map<String, byte[]> mod) {
        String declared = text(mod, "META-INF/neoforge.mods.toml") + text(mod, "META-INF/MANIFEST.MF").replaceAll("\\R ", "");
        List<String> packages = new ArrayList<>();
        for (String name : new TreeSet<>(mod.keySet())) {
            if (!name.endsWith(".json") || !declared.contains(name)) continue;
            String config = text(mod, name);
            Matcher p = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]*)\"").matcher(config);
            if (!p.find()) continue;
            packages.add(p.group(1).replace('.', '/') + "/");
            configs.putIfAbsent(name, PLUGIN.matcher(config).replaceAll("").getBytes(StandardCharsets.UTF_8));
            configOrder.add(name);
        }
        for (var e : mod.entrySet()) {
            if (!e.getKey().endsWith(".class") || packages.stream().noneMatch(e.getKey()::startsWith)) continue;
            ClassNode n = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(n, ClassReader.SKIP_CODE);
            } catch (RuntimeException unreadable) {
                continue;
            }
            if (n.invisibleAnnotations == null) continue;
            for (AnnotationNode a : n.invisibleAnnotations) {
                if (!a.desc.equals(MIXIN) || a.values == null) continue;
                for (Object value : a.values) {
                    if (!(value instanceof List<?> list)) continue;
                    for (Object target : list) targets.add(target instanceof Type t ? t.getInternalName() : target.toString().replace('.', '/'));
                }
            }
        }
    }

    private static String text(Map<String, byte[]> mod, String name) {
        return new String(mod.getOrDefault(name, new byte[0]), StandardCharsets.UTF_8);
    }

    /** The handlers mixins added to a class, by their name without the part that differs between runs, and how often the class calls each. */
    private static Map<String, Integer> handlers(byte[] result) {
        ClassNode n = new ClassNode();
        new ClassReader(result).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        Map<String, Integer> out = new TreeMap<>();
        for (MethodNode m : n.methods) {
            Matcher h = HANDLER.matcher(m.name);
            if (h.matches()) out.putIfAbsent(h.group(1) + "$" + h.group(2), 0);
        }
        for (MethodNode m : n.methods) {
            for (AbstractInsnNode i : m.instructions) {
                String called = i instanceof MethodInsnNode c && c.owner.equals(n.name) ? c.name : null;
                if (i instanceof InvokeDynamicInsnNode d) for (Object arg : d.bsmArgs) if (arg instanceof Handle handle && handle.getOwner().equals(n.name)) called = handle.getName();
                Matcher h = called == null ? null : HANDLER.matcher(called);
                if (h != null && h.matches()) out.merge(h.group(1) + "$" + h.group(2), 1, Integer::sum);
            }
        }
        return out;
    }

    private static byte[] bytes(String internalName) {
        try (InputStream in = files.getResourceAsStream(internalName + ".class")) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    /** Mixin's view of the "game": the classes and resources of the set. */
    public static class Service extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider, IClassTracker {
        @Override public String getName() { return "MixinApply"; }
        @Override public boolean isValid() { return true; }
        @Override public IClassProvider getClassProvider() { return this; }
        @Override public IClassBytecodeProvider getBytecodeProvider() { return this; }
        @Override public ITransformerProvider getTransformerProvider() { return null; }
        @Override public IClassTracker getClassTracker() { return this; }
        @Override public IMixinAuditTrail getAuditTrail() { return null; }
        @Override public Collection<String> getPlatformAgents() { return List.of("org.spongepowered.asm.launch.platform.MixinPlatformAgentDefault"); }
        @Override public IContainerHandle getPrimaryContainer() { return new ContainerHandleVirtual("mixin-apply"); }
        @Override public MixinEnvironment.CompatibilityLevel getMinCompatibilityLevel() { return MixinEnvironment.CompatibilityLevel.JAVA_8; }
        @Override public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel() { return MixinEnvironment.CompatibilityLevel.JAVA_21; }
        @Override public URL[] getClassPath() { return new URL[0]; }
        @Override public void registerInvalidClass(String name) {}
        @Override public boolean isClassLoaded(String name) { return false; }
        @Override public String getClassRestrictions(String name) { return ""; }

        @Override
        public void offer(IMixinInternal internal) {
            if (internal instanceof IMixinTransformerFactory f) factory = f;
            super.offer(internal);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            byte[] config = configs.get(name);
            return config != null ? new java.io.ByteArrayInputStream(config) : files.getResourceAsStream(name);
        }

        @Override public Class<?> findClass(String name) throws ClassNotFoundException { return Class.forName(name); }
        @Override public Class<?> findClass(String name, boolean init) throws ClassNotFoundException { return Class.forName(name, init, MixinApply.class.getClassLoader()); }
        @Override public Class<?> findAgentClass(String name, boolean init) throws ClassNotFoundException { return findClass(name, init); }
        @Override public ClassNode getClassNode(String name) throws ClassNotFoundException { return getClassNode(name, true, 0); }
        @Override public ClassNode getClassNode(String name, boolean transform) throws ClassNotFoundException { return getClassNode(name, transform, 0); }

        @Override
        public ClassNode getClassNode(String name, boolean transform, int flags) throws ClassNotFoundException {
            byte[] b = bytes(name.replace('.', '/'));
            if (b == null) throw new ClassNotFoundException(name);
            ClassNode n = new ClassNode();
            new ClassReader(b).accept(n, flags);
            return n;
        }
    }

    public static class Properties implements IGlobalPropertyService {
        private record Key(String name) implements IPropertyKey {}

        private final Map<String, Object> values = new HashMap<>();

        @Override public IPropertyKey resolveKey(String name) { return new Key(name); }
        @SuppressWarnings("unchecked") @Override public <T> T getProperty(IPropertyKey key) { return (T) values.get(((Key) key).name()); }
        @Override public void setProperty(IPropertyKey key, Object value) { values.put(((Key) key).name(), value); }
        @SuppressWarnings("unchecked") @Override public <T> T getProperty(IPropertyKey key, T other) { return (T) values.getOrDefault(((Key) key).name(), other); }
        @Override public String getPropertyString(IPropertyKey key, String other) { return String.valueOf(getProperty(key, (Object) other)); }
    }
}
