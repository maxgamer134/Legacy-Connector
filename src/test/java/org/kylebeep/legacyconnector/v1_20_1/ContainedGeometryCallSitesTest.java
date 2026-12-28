package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Every place where the game calls a mod's custom geometry or geometry loader ({@code IGeometryLoader.read}, {@code IUnbakedGeometry.resolveParents},
 * {@code IUnbakedGeometry.bake}) must be one the containment mixins wrap ({@code GeometryLoaderContainMixin}, {@code GeometryParentsContainMixin},
 * {@code GeometryBakeContainMixin}, {@code GeometryHelperBakeContainMixin}); otherwise a mod's linkage error there still fails the whole resource reload.
 * ATM8 client run 15 met one that was missed ({@code UnbakedGeometryHelper.bake}). A NeoForge update that adds or moves a call fails here.
 */
class ContainedGeometryCallSitesTest {
    private static final String GEO = "net/neoforged/neoforge/client/model/geometry/";
    private static final Map<String, String> CALLS = Map.of(
            GEO + "IGeometryLoader.read", "read",
            GEO + "IUnbakedGeometry.resolveParents", "resolveParents",
            GEO + "IUnbakedGeometry.bake", "bake");
    /** caller class.method -> the call it makes, as the mixins wrap them. */
    private static final Set<String> CONTAINED = Set.of(
            "net/neoforged/neoforge/client/model/ExtendedBlockModelDeserializer.deserializeGeometry read",
            "net/minecraft/client/renderer/block/model/BlockModel.resolveParents resolveParents",
            GEO + "BlockGeometryBakingContext.bake bake",
            GEO + "UnbakedGeometryHelper.bake bake");

    @Test
    void everyGameCallOfAModGeometryIsContained() throws Exception {
        URI where = IUnbakedGeometry.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        Set<String> found = new TreeSet<>();
        Path root = Path.of(where);
        FileSystem zip = null;
        try {
            if (Files.isRegularFile(root)) {
                zip = FileSystems.newFileSystem(root);
                root = zip.getPath("/");
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path p : (Iterable<Path>) files::iterator) {
                    String name = p.toString().replace('\\', '/');
                    if (!name.endsWith(".class") || !(name.contains("net/minecraft/") || name.contains("net/neoforged/"))) continue;
                    try (InputStream in = Files.newInputStream(p)) {
                        scan(in.readAllBytes(), found);
                    }
                }
            }
        } finally {
            if (zip != null) zip.close();
        }
        assertEquals(new TreeSet<>(CONTAINED), found, "calls of a mod's geometry or loader outside the containment mixins");
    }

    private static void scan(byte[] bytes, Set<String> found) {
        ClassReader r = new ClassReader(bytes);
        String owner = r.getClassName();
        r.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
                        String call = CALLS.get(o + "." + n);
                        if (call != null && (op == Opcodes.INVOKEINTERFACE || op == Opcodes.INVOKEVIRTUAL)) found.add(owner + "." + name + " " + call);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }
}
