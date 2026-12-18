package org.kylepitcock.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.core.TranslatedJars;
import org.kylepitcock.legacyconnector.core.flags.Flags;
import org.kylepitcock.legacyconnector.loader.RenamedFiles;
import org.kylepitcock.legacyconnector.loader.transform.JavaCompatRedirects;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Library A (a legacy library, Patchouli 1.16 walking every mod's books) opens mod B's file by path ({@code ModFile.getFilePath()}) while the
 * class-only cache is on: B's file is the translation, which holds only B's classes, and A must still find B's unchanged data files there.
 */
class ModJarFilesTest {
    private static final String BOOK = "data/modb/patchouli_books/guide/book.json";
    private static final String ENTRY = "data/modb/patchouli_books/guide/en_us/entries/basics.json";
    private static final String RENAMED = "assets/modb/textures/item/gem.png";
    private static final String RENAMED_FROM = "assets/ModB/textures/items/Gem.png";
    private static final String CLASS = "modb/ModB.class";

    @AfterEach
    void reset() {
        Flags.OVERLAY_ORIGINALS.clear();
        TranslatedJars.forget();
        RenamedFiles.closeAll();
    }

    /** B installed by the user, and B's class-only translation listing the unchanged files (one renamed); returns the translation. */
    private static Path modB(Path dir) throws IOException {
        Path original = dir.resolve("mods/modb.jar");
        zip(original, Map.of(BOOK, bytes("{\"name\":\"guide\"}"), ENTRY, bytes("{\"pages\":[]}"), RENAMED_FROM, bytes("gem png"), CLASS, bytes("legacy class"),
                "data/modb/not_listed.json", bytes("{}")));
        Path translated = dir.resolve(".legacyconnector/cache/modb.jar");
        StringBuilder index = new StringBuilder("legacyconnector-original-files\t2\n");
        for (String[] f : List.of(new String[] {BOOK, BOOK}, new String[] {ENTRY, ENTRY}, new String[] {RENAMED, RENAMED_FROM})) {
            byte[] content = f[1].equals(BOOK) ? bytes("{\"name\":\"guide\"}") : f[1].equals(ENTRY) ? bytes("{\"pages\":[]}") : bytes("gem png");
            CRC32 crc = new CRC32();
            crc.update(content);
            index.append(Long.toHexString(crc.getValue())).append('\t').append(content.length).append('\t').append(f[0]);
            if (!f[0].equals(f[1])) index.append('\t').append(f[1]);
            index.append('\n');
        }
        zip(translated, Map.of(CLASS, bytes("translated class"), TranslatedJars.INDEX, bytes(index.toString())));
        Flags.OVERLAY_ORIGINALS.set(translated.toAbsolutePath().normalize() + "\t" + original.toAbsolutePath().normalize() + "\n");
        TranslatedJars.forget();
        return translated;
    }

    /**
     * Library A as legacy code writes it: {@code FileSystems.newFileSystem(path, null)}, {@code newFileSystem(uri, env)}, {@code new ZipFile(file)},
     * {@code new JarFile(file)}; run through the loader's redirects as a legacy jar is.
     */
    private static Class<?> libraryA() throws Exception {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "liba/BookScanner";
        node.superName = "java/lang/Object";
        MethodNode fs = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "open", "(Ljava/nio/file/Path;)Ljava/nio/file/FileSystem;", null, null);
        fs.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fs.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        fs.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/nio/file/FileSystems", "newFileSystem",
                "(Ljava/nio/file/Path;Ljava/lang/ClassLoader;)Ljava/nio/file/FileSystem;", false));
        fs.instructions.add(new InsnNode(Opcodes.ARETURN));
        MethodNode uri = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "open", "(Ljava/net/URI;Ljava/util/Map;)Ljava/nio/file/FileSystem;", null, null);
        uri.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        uri.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        uri.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/nio/file/FileSystems", "newFileSystem",
                "(Ljava/net/URI;Ljava/util/Map;)Ljava/nio/file/FileSystem;", false));
        uri.instructions.add(new InsnNode(Opcodes.ARETURN));
        node.methods.add(fs);
        node.methods.add(uri);
        node.methods.add(construct("zip", "java/util/zip/ZipFile"));
        node.methods.add(construct("jar", "java/util/jar/JarFile"));

        assertEquals(4, JavaCompatRedirects.apply(node), "every opener is redirected");
        for (MethodNode m : node.methods) {
            for (var in : m.instructions) {
                assertFalse(in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW, "no NEW is left in " + m.name);
                if (in instanceof MethodInsnNode call) assertEquals("org/kylepitcock/legacyconnector/compat/jdk/ModJarFiles", call.owner);
            }
        }
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(cw);
        byte[] bytes = cw.toByteArray();
        return new ClassLoader(ModJarFilesTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("liba.BookScanner", bytes, 0, bytes.length);
            }
        }.define();
    }

    private static MethodNode construct(String name, String type) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "(Ljava/io/File;)L" + type + ";", null, null);
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, type));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", "(Ljava/io/File;)V", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return m;
    }

    @Test
    void libraryAWalkingModBsFileFindsItsUnchangedDataFiles(@TempDir Path dir) throws Exception {
        Path b = modB(dir);
        Class<?> a = libraryA();
        Method open = a.getMethod("open", Path.class);
        try (FileSystem fs = (FileSystem) open.invoke(null, b)) {
            // as Patchouli 1.16 walks it: an absolute folder, whose files it names by path.toString() (the zip filesystem's absolute paths)
            Path books = fs.getPath("/data/modb/patchouli_books");
            assertTrue(Files.isDirectory(books), "the books folder is there");
            Set<String> found = new TreeSet<>();
            try (Stream<Path> walk = Files.walk(books)) {
                walk.filter(Files::isRegularFile).forEach(p -> found.add(p.toString()));
            }
            assertEquals(Set.of("/" + BOOK, "/" + ENTRY), found);
            try (Stream<Path> walk = Files.walk(fs.getPath("data/modb"))) {
                assertTrue(walk.anyMatch(p -> p.toString().equals(BOOK)), "a relative folder lists relative paths, as the zip filesystem does");
            }
            assertArrayEquals(bytes("{\"pages\":[]}"), Files.readAllBytes(fs.getPath(ENTRY)));
            assertArrayEquals(bytes("translated class"), Files.readAllBytes(fs.getPath(CLASS)), "classes come from the translation");
            assertArrayEquals(bytes("gem png"), Files.readAllBytes(fs.getPath(RENAMED)), "a renamed file under its new name");
            assertFalse(Files.exists(fs.getPath("data/modb/not_listed.json")), "what the index does not list stays hidden");
            assertFalse(Files.exists(fs.getPath(RENAMED_FROM)));
        }
        URI jarUri = URI.create("jar:" + b.toUri());
        try (FileSystem fs = (FileSystem) a.getMethod("open", URI.class, Map.class).invoke(null, jarUri, Map.of())) {
            assertTrue(Files.exists(fs.getPath(BOOK)), "jar: URI form");
        }
        try (ZipFile zip = (ZipFile) a.getMethod("zip", File.class).invoke(null, b.toFile())) {
            assertArrayEquals(bytes("{\"name\":\"guide\"}"), read(zip, zip.getEntry(BOOK)));
            assertTrue(zip.stream().anyMatch(e -> e.getName().equals(ENTRY)));
        }
        try (JarFile jar = (JarFile) a.getMethod("jar", File.class).invoke(null, b.toFile())) {
            assertNotNull(jar.getJarEntry(ENTRY), "getJarEntry on a file of the original");
            assertArrayEquals(bytes("{\"pages\":[]}"), read(jar, jar.getJarEntry(ENTRY)));
            assertArrayEquals(bytes("gem png"), read(jar, jar.getEntry(RENAMED)));
            assertNull(jar.getEntry("data/modb/not_listed.json"));
            assertTrue(Collections.list(jar.entries()).stream().anyMatch(e -> e.getName().equals(BOOK)));
        }
    }

    @Test
    void anyOtherFileOpensAsBefore(@TempDir Path dir) throws Exception {
        modB(dir);
        Path plain = dir.resolve("mods/plain.jar");
        zip(plain, Map.of(BOOK, bytes("plain")));
        Class<?> a = libraryA();
        try (FileSystem fs = (FileSystem) a.getMethod("open", Path.class).invoke(null, plain)) {
            assertEquals("jar", fs.provider().getScheme(), "the JDK's zip filesystem");
            assertArrayEquals(bytes("plain"), Files.readAllBytes(fs.getPath(BOOK)));
        }
        try (ZipFile zip = (ZipFile) a.getMethod("zip", File.class).invoke(null, plain.toFile())) {
            assertEquals(ZipFile.class, zip.getClass());
        }
        try (JarFile jar = (JarFile) a.getMethod("jar", File.class).invoke(null, plain.toFile())) {
            assertEquals(JarFile.class, jar.getClass());
        }
    }

    @Test
    void jarUrisNameTheirFile() {
        Path p = Path.of("some dir", "mod b.jar").toAbsolutePath();
        assertEquals(p, ModJarFiles.jarOf(URI.create("jar:" + p.toUri())));
        assertEquals(p, ModJarFiles.jarOf(URI.create("jar:" + p.toUri() + "!/data")));
        assertNull(ModJarFiles.jarOf(p.toUri()));
    }

    private static byte[] read(ZipFile zip, ZipEntry e) throws IOException {
        assertNotNull(e);
        try (InputStream in = zip.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static void zip(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream os = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(os)) {
            for (var e : new LinkedHashMap<>(entries).entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
    }
}
