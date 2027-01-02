package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A mod subclass of a NeoForge class that saves to NBT also implements Forge 1.20.1's {@code INBTSerializable} (casts to it work). */
class LegacySerializable1201Test {
    private static final String LEGACY = "legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTSerializable";

    private static ClassNode node(String name, String superName, int access) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = access;
        n.name = name;
        n.superName = superName;
        return n;
    }

    @Test
    void subclassOfItemStackHandlerGetsTheForgeInterface() {
        ClassNode handler = node("mod/Table$1", "net/neoforged/neoforge/items/ItemStackHandler", Opcodes.ACC_PUBLIC);
        ClassNode plain = node("mod/Table", "java/lang/Object", Opcodes.ACC_PUBLIC);
        ClassNode iface = node("mod/Api", "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : List.of(handler, plain, iface)) h.add(n);
        assertEquals(1, Forge1201Transformer.addLegacySerializable(List.of(handler, plain, iface), h));
        assertTrue(handler.interfaces.contains(LEGACY));
        assertFalse(plain.interfaces.contains(LEGACY));
        assertFalse(iface.interfaces.contains(LEGACY));
        assertEquals(0, Forge1201Transformer.addLegacySerializable(List.of(handler), h), "added once");
    }

    /** A library's interface that extended Forge's in 1.20.1 and extends NeoForge's now: the mod's methods without a provider are the ones it saves with. */
    @Test
    void implementerOfANativeLibrarysSerializableTypeGetsItToo(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        java.nio.file.Path jar = dir.resolve("lib.jar");
        try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            for (String[] c : new String[][] {{"lib/CastData", "net/neoforged/neoforge/common/util/INBTSerializable"}, {"lib/Plain", "java/lang/Runnable"}}) {
                var w = new org.objectweb.asm.ClassWriter(0);
                w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, c[0], null, "java/lang/Object", new String[] {c[1]});
                w.visitEnd();
                z.putNextEntry(new java.util.zip.ZipEntry(c[0] + ".class"));
                z.write(w.toByteArray());
            }
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
        try {
            ClassNode data = node("mod/SpellData", "java/lang/Object", Opcodes.ACC_PUBLIC), other = node("mod/Other", "java/lang/Object", Opcodes.ACC_PUBLIC);
            data.interfaces.add("lib/CastData");
            other.interfaces.add("lib/Plain");
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(data);
            h.add(other);
            assertEquals(1, Forge1201Transformer.addLegacySerializable(List.of(data, other), h));
            assertTrue(data.interfaces.contains(LEGACY));
        } finally {
            NativeClasses1201.setJars(List.of());
        }
    }

    /** A mixin's superclass is only its target's: adding the interface would put it on every entity, a second default beside NeoForge's. */
    @Test
    void aMixinThatNamesItsTargetsSuperclassGetsNothing() {
        ClassNode mixin = node("mod/mixin/LivingEntityMixin", "net/minecraft/world/entity/Entity", Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT);
        var annotation = new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        annotation.values = List.of("value", List.of(org.objectweb.asm.Type.getObjectType("net/minecraft/world/entity/LivingEntity")));
        mixin.invisibleAnnotations = new java.util.ArrayList<>(List.of(annotation));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(mixin);
        assertEquals(0, Forge1201Transformer.addLegacySerializable(List.of(mixin), h));
        assertTrue(mixin.interfaces.isEmpty());
    }
}
