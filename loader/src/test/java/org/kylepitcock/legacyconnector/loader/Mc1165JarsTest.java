package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylepitcock.legacyconnector.loader.transform.ForwardStage;

/** Recognition of Forge 1.16.5 jars ({@link Mc1165Jars}): source version 1.16.5, hosted as 1.20.1 after forward stages A1, A2, B and C. */
class Mc1165JarsTest {
    @TempDir
    Path dir;

    @AfterEach
    void clearSwitch() {
        System.clearProperty(LoaderFlags.MC1165.property());
    }

    private static String toml(String loaderVersion, String forgeRange, String mcRange) {
        StringBuilder sb = new StringBuilder();
        sb.append("modLoader=\"javafml\"\n");
        if (loaderVersion != null) sb.append("loaderVersion=\"").append(loaderVersion).append("\"\n");
        sb.append("license=\"MIT\"\n[[mods]]\nmodId=\"examplemod\"\nversion=\"1.0\"\ndisplayName=\"Example\"\n");
        if (forgeRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"forge\"\nmandatory=true\nversionRange=\"").append(forgeRange).append("\"\n");
        if (mcRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"").append(mcRange).append("\"\n");
        return sb.toString();
    }

    private Path jar(String name, String toml, String classRef) throws IOException {
        Path p = dir.resolve(name);
        Files.createDirectories(p.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(toml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("example/Example.class"));
            out.write(exampleClass(classRef == null ? "net/minecraft/item/Item" : classRef, null));
            out.closeEntry();
        }
        return p;
    }

    /** A class that references {@code classRef} (a class entry: {@code new}) and holds {@code string} only as a string constant, if given. */
    private static byte[] exampleClass(String classRef, String string) {
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(0);
        cw.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, "example/Example", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor mv = cw.visitMethod(org.objectweb.asm.Opcodes.ACC_STATIC, "make", "()Ljava/lang/Object;", null, null);
        mv.visitCode();
        if (string != null) {
            mv.visitLdcInsn(string);
            mv.visitInsn(org.objectweb.asm.Opcodes.POP);
        }
        mv.visitTypeInsn(org.objectweb.asm.Opcodes.NEW, classRef);
        mv.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
        mv.visitMaxs(1, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static LegacyJar inspect(Path p) throws IOException {
        try (ZipFile zip = new ZipFile(p.toFile())) {
            return LegacyJarInspector.inspectForge1201(zip, p);
        }
    }

    @Test
    void minecraftRangeOf1165IsA1165Jar() throws IOException {
        LegacyJar j = inspect(jar("a.jar", toml("[36,)", "[36,)", "[1.16.5,1.17)"), null));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
        assertEquals(LegacyVersion.V1_16_5, j.sourceVersion);
        assertTrue(j.versionEvidence.startsWith("Minecraft 1.16.5, mods.toml depends on minecraft [1.16.5,1.17)"), j.versionEvidence);
    }

    @Test
    void forge36WithoutMinecraftRangeIsA1165Jar() throws IOException {
        LegacyJar j = inspect(jar("b.jar", toml("[36,)", null, null), null));
        assertEquals(LegacyVersion.V1_16_5, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("Forge 36"), j.versionEvidence);
    }

    @Test
    void mcpClassNamesSpeakWhenNothingIsDeclared() throws IOException {
        LegacyJar j = inspect(jar("c.jar", toml("[1,)", null, null), "net/minecraft/util/math/vector/Vector3d"));
        assertEquals(LegacyVersion.V1_16_5, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("Minecraft 1.16 MCP names"), j.versionEvidence);
    }

    @Test
    void laterForgeOrMojangNamesAreNot1165() throws IOException {
        assertNotEquals(LegacyVersion.V1_16_5, inspect(jar("d.jar", toml("[37,)", null, null), "net/minecraft/world/level/Level")).sourceVersion);
        assertNotEquals(LegacyVersion.V1_16_5, inspect(jar("e.jar", toml("[36,)", null, null), "net/minecraft/world/level/Level")).sourceVersion);
        assertNotEquals(LegacyVersion.V1_16_5, inspect(jar("f.jar", toml("[47,)", null, "[1.20.1,1.21)"), null)).sourceVersion);
    }

    @Test
    void mojangNamesInStringsAreNoEvidenceOfLaterVersions() throws IOException {
        // a 1.16 mixin names its target in a string, some in Mojang's names (Architectury): only real class references count
        Path p = dir.resolve("h.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(toml("[28,)", "[35.1.0,)", "[1.16.4,)").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("example/Example.class"));
            out.write(exampleClass("net/minecraft/item/Item", "Lnet/minecraft/world/level/Level;getBlockState"));
            out.closeEntry();
        }
        assertEquals(LegacyVersion.V1_16_5, inspect(p).sourceVersion);
    }

    @Test
    void mcpNamesWithLaxMetadataAre1165() throws IOException {
        // Forge 28 and no minecraft range (a 1.16 jar that never raised its bounds): MCP names say 1.16 or earlier, never the assumed 1.20.1
        assertEquals(LegacyVersion.V1_16_5, inspect(jar("lax.jar", toml("[28,)", null, null), "net/minecraft/entity/player/PlayerEntity")).sourceVersion);
        // an open range that also contains later versions
        assertEquals(LegacyVersion.V1_16_5, inspect(jar("open.jar", toml("[31,)", "[31,)", "[1.16.1,)"), "net/minecraft/item/ItemStack")).sourceVersion);
        // an explicit 1.15 range stays refused
        assertNotEquals(LegacyVersion.V1_16_5, sourceOf(inspect(jar("old.jar", toml("[31,)", "[31,)", "[1.15.2]"), "net/minecraft/item/ItemStack"))));
    }

    @Test
    void colorResolverIsNoMojangName() {
        // 1.16 MCP has net/minecraft/world/level/ColorResolver: the one MCP class in a Mojang-named package
        assertEquals(null, Mc1165Jars.mojangIn("net/minecraft/world/level/ColorResolver\n(Lnet/minecraft/world/level/ColorResolver;)I\n"));
        assertEquals("net/minecraft/world/level/", Mc1165Jars.mojangIn("net/minecraft/world/level/ColorResolver\nnet/minecraft/world/level/Level\n"));
    }

    @Test
    void aModsOwnExtensionPackageNamedAfterVanillaIsNoMojangName() {
        // Manifold-style extension classes of a 1.16 mod: mod/extensions/net/minecraft/<vanilla class>/<Ext>
        assertEquals(null, Mc1165Jars.mojangIn("moe/mod/extensions/net/minecraft/network/chat/Component/TranslatableExt\n"
                + "(Lmoe/mod/extensions/net/minecraft/world/entity/Entity/PropertyExt;)V\n"));
        assertEquals("net/minecraft/world/entity/", Mc1165Jars.mojangIn("(Lnet/minecraft/world/entity/Entity;)V\n"));
        assertEquals("net/minecraft/world/entity/", Mc1165Jars.mojangIn("[Lnet/minecraft/world/entity/Entity;\n"));
        assertEquals("net/minecraft/world/item/", Mc1165Jars.mojangIn("net/minecraft/world/item/Item\n"));
    }

    private static LegacyVersion sourceOf(LegacyJar jar) {
        return jar == null ? null : jar.sourceVersion;
    }

    @Test
    void switchOff() throws IOException {
        System.setProperty(LoaderFlags.MC1165.property(), "false");
        try {
            // off: the jar is left alone (its range excludes 1.20.1, so the inspector refuses it) or at least not marked 1.16.5
            LegacyJar j = inspect(jar("g.jar", toml("[36,)", "[36,)", "[1.16.5,1.17)"), null));
            assertTrue(j == null || j.sourceVersion != LegacyVersion.V1_16_5);
        } finally {
            System.clearProperty(LoaderFlags.MC1165.property());
        }
    }

    @Test
    void chainRunsEveryForwardStage() {
        assertEquals(List.of(ForwardStage.A1_1165, ForwardStage.A2_1171, ForwardStage.B_1182, ForwardStage.C_1192, ForwardStage.D_1201),
                ForwardStage.chainFrom("1.16.5"));
    }
}
