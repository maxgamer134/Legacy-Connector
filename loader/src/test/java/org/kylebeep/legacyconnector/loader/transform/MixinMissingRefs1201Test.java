package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** C2: a mixin member that mentions a class missing at run time is removed (with its users), the rest of the mixin stays. */
class MixinMissingRefs1201Test implements Opcodes {
    private static final String GONE = "lib/api/v2/Gone";

    private static ClassNode mixin() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/mixin/WorkbenchMixin";
        n.superName = "java/lang/Object";
        n.invisibleAnnotations = new java.util.ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;")));
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        return n;
    }

    private static MethodNode method(ClassNode n, String name, String desc, org.objectweb.asm.tree.AbstractInsnNode... code) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        for (var i : code) m.instructions.add(i);
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        return m;
    }

    private static boolean has(ClassNode n, String name) {
        return n.methods.stream().anyMatch(m -> m.name.equals(name));
    }

    @Test
    void handlerWithMissingParameterTypeAndItsCallerGoWhileTheRestStays() {
        ClassNode n = mixin();
        method(n, "ok", "()V");
        method(n, "bad", "(L" + GONE + ";)V");
        method(n, "usesBad", "()V", new MethodInsnNode(INVOKEVIRTUAL, n.name, "bad", "(L" + GONE + ";)V", false));
        method(n, "newsGone", "()V", new TypeInsnNode(NEW, GONE));
        n.fields.add(new FieldNode(ACC_PRIVATE, "ref", "L" + GONE + ";", null, null));
        Mixin1201.Stats st = new Mixin1201.Stats();
        int removed = MixinMissingRefs1201.apply(List.of(n), GONE::equals, st);
        assertEquals(4, removed);
        assertTrue(has(n, "ok"));
        assertFalse(has(n, "bad"));
        assertFalse(has(n, "usesBad"));
        assertFalse(has(n, "newsGone"));
        assertTrue(n.fields.isEmpty());
        assertTrue(st.droppedClasses.isEmpty());
        assertEquals(4, st.refDropped.size());
    }

    @Test
    void missingSuperclassDropsTheClassAndItsMarker() {
        ClassNode n = mixin();
        n.superName = GONE;
        Mixin1201.Stats st = new Mixin1201.Stats();
        MixinMissingRefs1201.apply(List.of(n), GONE::equals, st);
        assertTrue(st.droppedClasses.contains(n.name));
        assertFalse(Mixin1201.isMixin(n));
    }

    @Test
    void annotationClassValueCounts() {
        ClassNode n = mixin();
        MethodNode m = method(n, "annotated", "()V");
        AnnotationNode a = new AnnotationNode("Lmod/Marker;");
        a.values = new java.util.ArrayList<>(List.of("value", org.objectweb.asm.Type.getObjectType(GONE)));
        m.invisibleAnnotations = List.of(a);
        assertEquals(1, MixinMissingRefs1201.apply(List.of(n), GONE::equals, new Mixin1201.Stats()));
        assertFalse(has(n, "annotated"));
    }

    @Test
    void nothingMissingChangesNothing() {
        ClassNode n = mixin();
        method(n, "ok", "(Ljava/lang/String;)V");
        assertEquals(0, MixinMissingRefs1201.apply(List.of(n), x -> false, new Mixin1201.Stats()));
        assertTrue(has(n, "ok"));
    }

    @Test
    void unjudgedClassesAreNotMissing() {
        // no native jar covers the package: nothing is known, so nothing is claimed
        assertFalse(MixinMissingRefs1201.provenMissing("some/unknown/pkg/Thing", k -> false));
        assertFalse(MixinMissingRefs1201.provenMissing("net/minecraft/world/Gone", k -> false));
    }

    /**
     * A native library that keeps its packages two deep (AE2: appeng/core/AppEng) owns its root: a class under it the jar lacks (the old
     * appeng/capabilities/Capabilities a 1.19.2 fix mod's mixin handler names) is proven missing. A shallow class under a domain root is never judged.
     */
    @Test
    void shallowPackagesOfANativeLibraryAreJudgedByItsRoot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path jar = dir.resolve("native.jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            for (String n : List.of("appeng/core/AppEng.class", "org/json/JSONObject.class")) {
                out.putNextEntry(new java.util.zip.ZipEntry(n));
                out.write(new byte[] {0});
                out.closeEntry();
            }
        }
        try {
            NativeClasses1201.setJars(List.of(jar));
            assertEquals(Boolean.TRUE, NativeClasses1201.presence("appeng/core/AppEng"));
            assertEquals(Boolean.FALSE, NativeClasses1201.presence("appeng/capabilities/Capabilities"));
            assertTrue(MixinMissingRefs1201.provenMissing("appeng/capabilities/Capabilities", k -> false));
            assertFalse(MixinMissingRefs1201.provenMissing("appeng/capabilities/Capabilities", k -> true), "a class of the set itself is known");
            assertEquals(null, NativeClasses1201.presence("org/other/Thing"), "org is a domain root");
            assertEquals(null, NativeClasses1201.presence("someother/pkg/Thing"));
            assertEquals(Boolean.FALSE, NativeClasses1201.presence("appeng/helpers/iface/PatternProviderLogic"), "a package the library dropped under its root");
            assertEquals(null, NativeClasses1201.presence("org/json/deep/Thing"), "org is a domain root at any depth");
        } finally {
            NativeClasses1201.setJars(List.of());
        }
    }

    /**
     * Steam 'n' Rails 1.7.4 beside Create 6: its mixin of the vanilla ItemModelShaper calls the old Flywheel's PartialModel, which no jar has (Create 6 ships
     * Flywheel under another package). Nobody covered the package, so the hook stayed, Mixin refused the class and the game stopped at the start.
     */
    @Test
    void aClassNoJarOfTheGameHoldsIsMissingWhenTheWholeSetIsKnown(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path jar = dir.resolve("native.jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            out.putNextEntry(new java.util.zip.ZipEntry("dev/engine_room/flywheel/api/Flywheel.class"));
            out.write(new byte[] {0});
            out.closeEntry();
        }
        String gone = "com/jozufozu/flywheel/core/PartialModel";
        try {
            assertFalse(MixinMissingRefs1201.absent(gone, k -> false), "no native jar is known: nothing is claimed");
            NativeClasses1201.setJars(List.of(jar));
            for (String library : NativeClasses1201.GAME_LIBRARIES) NativeClasses1201.PLATFORM.put(library, false);
            assertFalse(MixinMissingRefs1201.absent(gone, k -> false), "the game's libraries are not visible here: nothing is claimed");
            for (String library : NativeClasses1201.GAME_LIBRARIES) NativeClasses1201.PLATFORM.put(library, true);
            assertTrue(MixinMissingRefs1201.absent(gone, k -> false));
            assertFalse(MixinMissingRefs1201.provenMissing(gone, k -> false), "no installed library covers its package");
            assertFalse(MixinMissingRefs1201.absent(gone, gone::equals), "a legacy jar of the set holds it");
            for (String supplied : List.of("org/joml/Matrix4f", "it/unimi/dsi/fastutil/objects/Object2IntMap", "org/objectweb/asm/Type", "com/mojang/brigadier/Gone",
                    "com/llamalad7/mixinextras/sugar/Local", "org/kylebeep/legacyconnector/v1_20_1/migrate/Generated", "net/minecraftforge/common/Gone", "NoPackage"))
                assertFalse(MixinMissingRefs1201.absent(supplied, k -> false), supplied);
            // Kotlin for Forge is no mod itself but a jar of jars, the Kotlin library among them (a hook of Valkyrien Skies uses kotlin.Unit)
            var inner = new java.io.ByteArrayOutputStream();
            try (var z = new java.util.zip.ZipOutputStream(inner)) {
                z.putNextEntry(new java.util.zip.ZipEntry("kotlin/Unit.class"));
                z.closeEntry();
            }
            java.nio.file.Path plain = jar.resolveSibling("plain.jar");
            try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(plain))) {
                z.putNextEntry(new java.util.zip.ZipEntry("META-INF/jarjar/kotlin-stdlib.jar"));
                z.write(inner.toByteArray());
                z.closeEntry();
            }
            assertTrue(MixinMissingRefs1201.absent("kotlin/Unit", k -> false));
            assertEquals("true", NativeClasses1201.answer("native-nowhere", "kotlin/Unit"));
            NativeClasses1201.setPlainJars(List.of(plain));
            assertFalse(MixinMissingRefs1201.absent("kotlin/Unit", k -> false));
            assertEquals("false", NativeClasses1201.answer("native-nowhere", "kotlin/Unit"));
            assertTrue(MixinMissingRefs1201.absent(gone, k -> false));
        } finally {
            NativeClasses1201.PLATFORM.keySet().removeAll(NativeClasses1201.GAME_LIBRARIES);
            NativeClasses1201.setJars(List.of());
            NativeClasses1201.setPlainJars(List.of());
        }
    }

    /** What Mixin refuses is a call or field access on the class; an {@code instanceof} of an optional mod's class behind a check stays. */
    @Test
    void anAbsentClassCountsOnlyAsTheOwnerOfAMember() {
        ClassNode n = mixin();
        MethodNode calls = new MethodNode(ACC_PRIVATE, "calls", "()V", null, null);
        calls.visitMethodInsn(INVOKESTATIC, GONE, "run", "()V", false);
        calls.visitInsn(RETURN);
        MethodNode asks = new MethodNode(ACC_PRIVATE, "asks", "(Ljava/lang/Object;)Z", null, null);
        asks.visitVarInsn(ALOAD, 1);
        asks.visitTypeInsn(INSTANCEOF, GONE);
        asks.visitInsn(IRETURN);
        n.methods.add(calls);
        n.methods.add(asks);
        assertEquals(1, MixinMissingRefs1201.apply(List.of(n), x -> false, GONE::equals, new Mixin1201.Stats()));
        assertFalse(has(n, "calls"));
        assertTrue(has(n, "asks"));
    }

    /** A mixin whose every target is proven missing leaves its config as a plain class (another mixin naming it made Mixin look the target up). */
    @Test
    void mixinWhoseTargetsAreAllMissingIsDropped() {
        ClassNode n = mixin();
        n.invisibleAnnotations.get(0).values = new java.util.ArrayList<>(List.of("value", List.of(org.objectweb.asm.Type.getObjectType(GONE))));
        Mixin1201.Stats st = new Mixin1201.Stats();
        MixinMissingRefs1201.apply(List.of(n), GONE::equals, st);
        assertTrue(st.droppedClasses.contains(n.name));
        assertFalse(Mixin1201.isMixin(n), "a plain class from here on");

        ClassNode kept = mixin();
        kept.name = "mod/mixin/OtherMixin";
        kept.invisibleAnnotations.get(0).values = new java.util.ArrayList<>(List.of("value", List.of(org.objectweb.asm.Type.getObjectType(GONE),
                org.objectweb.asm.Type.getObjectType("lib/api/v2/Here"))));
        Mixin1201.Stats st2 = new Mixin1201.Stats();
        MixinMissingRefs1201.apply(List.of(kept), GONE::equals, st2);
        assertFalse(st2.droppedClasses.contains(kept.name), "one target is still there");
    }

    /** Mixin looks up the classes of a field's type, a signature and the supertypes: one no jar holds fails the target class there too (#942). */
    @Test
    void anAbsentClassInTheMixinsShapeCounts() {
        ClassNode n = mixin();
        method(n, "signature", "(L" + GONE + ";)V");
        method(n, "ok", "()V");
        n.fields.add(new FieldNode(ACC_PRIVATE, "held", "L" + GONE + ";", null, null));
        assertEquals(2, MixinMissingRefs1201.apply(List.of(n), x -> false, GONE::equals, new Mixin1201.Stats()));
        assertTrue(has(n, "ok"));
        assertFalse(has(n, "signature"));
        assertTrue(n.fields.isEmpty());

        ClassNode child = mixin();
        child.interfaces = new java.util.ArrayList<>(List.of(GONE));
        Mixin1201.Stats st = new Mixin1201.Stats();
        MixinMissingRefs1201.apply(List.of(child), x -> false, GONE::equals, st);
        assertTrue(st.droppedClasses.contains(child.name));
    }
}
