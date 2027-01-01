package lccheck;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.sinytra.adapter.util.provider.ClassLookup;
import org.sinytra.adapter.util.provider.ZipClassLookup;
import org.sinytra.connector.transformer.TransformerEnvironment;
import org.sinytra.connector.transformer.jar.FabricJarReader;
import org.sinytra.connector.transformer.jar.FabricModFileMetadata;
import org.sinytra.connector.transformer.jar.JarTransformInstance;
import org.sinytra.connector.transformer.transform.TransformProgressMeter;
import reloc.net.minecraftforge.fart.api.ClassProvider;

/**
 * {@code ConnectorCheck <clean game jar> <file with one runtime jar per line> <CLIENT|SERVER> <work folder> <file with one translated jar per line>}
 * runs Sinytra Connector's own transformer (its adapter with it) over every translated jar, then lets the JVM's verifier read every class that came out.
 * One line per finding: {@code FAIL<tab>jar<tab>stage<tab>class or -<tab>what}; {@code stage} is {@code transform}, {@code read}, {@code verify} ({@code verify-mixin}: of a mixin class by itself, not counted), {@code apply} (a mixin of a required config),
 * {@code apply-optional} or {@code apply-verify} (a game class with the mixins in it); a
 * class the translation itself had already broken is {@code read-input} / {@code verify-input}.
 */
public final class ConnectorCheck {
    public static void main(String[] args) throws Exception {
        Path clean = Path.of(args[0]);
        List<Path> runtime = lines(args[1]);
        EnvType side = EnvType.valueOf(args[2]);
        Path work = Path.of(args[3]);
        List<Path> jars = new ArrayList<>(lines(args[4]));
        nested(jars, work.resolve("nested"));
        Files.createDirectories(work.resolve("out"));

        List<URL> all = new ArrayList<>();
        for (Path p : runtime) all.add(p.toUri().toURL());
        all.add(clean.toUri().toURL());
        URLClassLoader game = new URLClassLoader(all.toArray(new URL[0]), ClassLoader.getPlatformClassLoader());
        List<URL> mods = new ArrayList<>(all);
        for (Path p : jars) mods.add(p.toUri().toURL());
        MixinStandIn.classes = new URLClassLoader(mods.toArray(new URL[0]), ConnectorCheck.class.getClassLoader());
        // the adapter asks Mixin about classes (their hierarchy, their locals): in the game Mixin is up before Connector runs
        org.spongepowered.asm.launch.MixinBootstrap.init();

        Environment env = new Environment(clean, runtime, side, work);
        List<Path> libs = new ArrayList<>(jars);
        ClassProvider provider = env.getRuntimeClassProvider(libs);
        int failures = 0, transformed = 0, classes = 0;
        int index = 0;
        List<Path> written = new ArrayList<>();
        for (Path jar : jars) {
            String name = jar.getFileName().toString();
            Path out = work.resolve("out").resolve(index++ + "-" + name);
            try {
                FabricModFileMetadata metadata = FabricJarReader.readModMetadata(jar.toFile(), env);
                if (metadata == null) continue;
                // a fresh one per jar, so that one mod's failure leaves nothing behind for the next
                new JarTransformInstance(env, provider, libs).transformJar(jar.toFile(), out, metadata);
                transformed++;
            } catch (Throwable t) {
                failures++;
                System.out.println("FAIL\t" + name + "\ttransform\t-\t" + what(t));
            }
            if (!Files.isRegularFile(out)) continue;
            written.add(out);
            Map<String, byte[]> before = classesOf(jar), after = classesOf(out);
            try (Verifier in = new Verifier(game, before); Verifier result = new Verifier(game, after)) {
                for (var e : after.entrySet()) {
                    classes++;
                    String cls = e.getKey();
                    String problem = result.problem(cls);
                    if (problem == null) continue;
                    String earlier = before.containsKey(cls) ? in.problem(cls) : null;
                    String stage = problem.startsWith("java.lang.VerifyError") || problem.startsWith("java.lang.ClassFormatError") ? "verify" : "read";
                    // a mixin class is never loaded itself, and its code may use "this" as its target: what counts is the game class it is merged into
                    // (apply-verify)
                    if (stage.equals("verify") && mixin(e.getValue())) stage = "verify-mixin";
                    else failures++;
                    System.out.println("FAIL\t" + name + "\t" + stage + (earlier != null ? "-input" : "") + "\t" + cls.replace('/', '.') + "\t" + problem);
                }
            }
        }
        // the last step: Mixin keeps state, so it comes after everything that asks it about classes
        try {
            var environment = side == EnvType.CLIENT ? org.spongepowered.asm.mixin.MixinEnvironment.Side.CLIENT : org.spongepowered.asm.mixin.MixinEnvironment.Side.SERVER;
            List<URL> with = new ArrayList<>(all);
            for (Path p : written) with.add(p.toUri().toURL());
            for (String[] f : MixinApply.run(written, with, environment, work)) {
                System.out.println("FAIL\t" + f[0] + "\t" + f[1] + "\t" + f[2] + "\t" + f[3]);
                if (!f[1].equals("apply-optional")) failures++;
            }
        } catch (Throwable t) {
            failures++;
            System.out.println("FAIL\t-\tapply\t-\t" + what(t));
        }
        System.out.println("connector check: " + jars.size() + " jars, " + transformed + " transformed, " + classes + " classes, " + failures + " failures");
        System.out.flush();
        Runtime.getRuntime().halt(failures == 0 ? 0 : 1);
    }

    private static List<Path> lines(String file) throws IOException {
        return Files.readAllLines(Path.of(file)).stream().filter(l -> !l.isBlank()).map(Path::of).toList();
    }

    /** Fabric carries libraries inside a mod's jar; Connector transforms them as mods of their own. */
    private static void nested(List<Path> jars, Path into) throws IOException {
        Files.createDirectories(into);
        Map<String, Path> seen = new LinkedHashMap<>();
        for (int i = 0; i < jars.size(); i++) {
            try (ZipFile zip = new ZipFile(jars.get(i).toFile())) {
                for (var it = zip.entries(); it.hasMoreElements(); ) {
                    ZipEntry e = it.nextElement();
                    String n = e.getName();
                    if (!n.startsWith("META-INF/jar") || !n.endsWith(".jar")) continue;
                    String file = n.substring(n.lastIndexOf('/') + 1);
                    if (seen.containsKey(file)) continue;
                    Path out = into.resolve(file);
                    try (InputStream in = zip.getInputStream(e)) {
                        Files.copy(in, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    seen.put(file, out);
                    jars.add(out);
                }
            }
        }
    }

    private static Map<String, byte[]> classesOf(Path jar) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                String n = e.getName();
                if (!n.endsWith(".class") || n.startsWith("META-INF/") || n.endsWith("module-info.class") || n.endsWith("package-info.class")) continue;
                out.put(n.substring(0, n.length() - 6), zip.readAllBytes());
            }
        }
        return out;
    }

    /** The JVM's own verifier over the classes of one jar: linking a class reads its stack map frames, mixin classes included, without running anything. */
    private static final class Verifier extends URLClassLoader {
        private final Map<String, byte[]> own;

        Verifier(ClassLoader game, Map<String, byte[]> own) {
            super(new URL[0], game);
            this.own = own;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] b = own.get(name.replace('.', '/'));
            return b == null ? super.findClass(name) : defineClass(name, b, 0, b.length);
        }

        String problem(String cls) {
            return ConnectorCheck.problem(this, own.get(cls), cls);
        }
    }

        /** What is wrong with the class, or null. A missing type is not: another mod or the loader may have it. */
        static String problem(ClassLoader loader, byte[] bytes, String cls) {
            try {
                new ClassReader(bytes).accept(new ClassNode(), ClassReader.EXPAND_FRAMES);
            } catch (RuntimeException e) {
                return "the class cannot be read: " + e;
            }
            try {
                loader.loadClass(cls.replace('/', '.')).getDeclaredMethods();
            } catch (VerifyError | ClassFormatError e) {
                String m = String.valueOf(e.getMessage()).replaceAll("\\s+", " ");
                return e.getClass().getName() + ": " + m.substring(0, Math.min(m.length(), 900));
            } catch (Throwable ignored) {
                return null;
            }
            return null;
        }

    private static boolean mixin(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
        return node.invisibleAnnotations != null && node.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;"));
    }

    private static String what(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        root.printStackTrace(new PrintStream(bytes, true, StandardCharsets.UTF_8));
        String[] trace = bytes.toString(StandardCharsets.UTF_8).split("\\R");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Math.min(trace.length, 8); i++) s.append(trace[i].strip()).append(" | ");
        return s.toString();
    }

    /** What Connector's own environment answers in the game, from files. */
    private record Environment(Path clean, List<Path> runtime, EnvType side, Path work) implements TransformerEnvironment {
        @Override
        public Path getAuditReportPath() {
            return work.resolve("audit.txt");
        }

        @Override
        public Path getGeneratedJarPath() {
            return work.resolve("generated.jar");
        }

        @Override
        public ClassLookup getCleanClassLookup() {
            try {
                return new ZipClassLookup(new ZipFile(clean.toFile()));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }

        @Override
        public ClassProvider getRuntimeClassProvider(List<Path> libs) {
            List<Path> all = new ArrayList<>(runtime);
            all.addAll(libs);
            return ClassProvider.fromPaths(all.toArray(new Path[0]));
        }

        @Override
        public LoaderModMetadata wrapModMetadata(LoaderModMetadata metadata) {
            return metadata;
        }

        @Override
        public TransformProgressMeter createProgressMeter(String label, int steps) {
            return new TransformProgressMeter() {
                @Override
                public void increment() {}

                @Override
                public void complete() {}
            };
        }

        @Override
        public Path createCachedJarPath(String name) {
            return work.resolve("out").resolve(name);
        }

        @Override
        public EnvType getEnvType() {
            return side;
        }

        @Override
        public VersionOverrides getVersionOverrides() {
            return new VersionOverrides();
        }

        @Override
        public Supplier<DependencyOverrides> getDependencyOverrides() {
            return () -> new DependencyOverrides(work);
        }

        @Override
        public void setGlobalBytecodeLoader(cpw.mods.modlauncher.serviceapi.ILaunchPluginService.ITransformerLoader loader) {}

        @Override
        public RuntimeException onTransformationError(String message, Throwable cause) {
            return new RuntimeException(message, cause);
        }

        @Override
        public int getFabricMixinCompatibility(LoaderModMetadata metadata) {
            return 14000; // Fabric Mixin 0.14: what a mod that states no loader version gets
        }

        @Override
        public String getJarCacheVersion() {
            return "check";
        }
    }
}
