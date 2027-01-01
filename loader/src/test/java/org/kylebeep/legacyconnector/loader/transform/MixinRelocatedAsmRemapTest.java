package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;

/** Mixin before 0.8 carried ASM under its own package; every mod class that uses it is pointed at the real one. */
class MixinRelocatedAsmRemapTest {
    @Test
    void mixinsAsmCopyIsTheRealAsm() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_7_10, LegacyVersion.V1_12_2}) {
            LegacyRemapper r = new LegacyRemapper(v, McpMappings.forVersion(v), null, null);
            assertEquals("org/objectweb/asm/tree/ClassNode", r.map("org/spongepowered/asm/lib/tree/ClassNode"), v.id());
            assertEquals("org/spongepowered/asm/mixin/Mixins", r.map("org/spongepowered/asm/mixin/Mixins"), v.id());
        }
    }

    /** The mixin loaders' copies of Guava and Gson: the plain library, unless a jar of the set has the copy itself. */
    @Test
    void mixinsGoogleCopiesAreTheRealLibraries() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_7_10, LegacyVersion.V1_12_2}) {
            LegacyRemapper r = new LegacyRemapper(v, McpMappings.forVersion(v), null, null);
            assertEquals("com/google/common/base/CaseFormat", r.map("org/spongepowered/libraries/com/google/common/base/CaseFormat"), v.id());
            assertEquals("com/google/gson/JsonObject", r.map("org/spongepowered/include/com/google/gson/JsonObject"), v.id());
            String own = "org/spongepowered/include/com/google/common/collect/Lists";
            r.localClasses(java.util.List.of(own));
            assertEquals(own, r.map(own), v.id());
            assertEquals("com/google/gson/JsonObject", r.map("org/spongepowered/include/com/google/gson/JsonObject"), v.id());
        }
    }

    /** The same for a class the coremod pass runs. */
    @Test
    void aCoremodsClassUsesTheRealLibraries() {
        var w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V1_8, 1, "made/up/Plugin", null, "java/lang/Object", null);
        w.visitField(1, "a", "Lorg/spongepowered/libraries/com/google/common/base/CaseFormat;", null, null);
        w.visitField(1, "b", "Lorg/spongepowered/asm/lib/ClassWriter;", null, null);
        var node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(LegacyCoreModTransformers.mixinRelocatedAsm(w.toByteArray())).accept(node, 0);
        assertEquals("Lcom/google/common/base/CaseFormat;", node.fields.get(0).desc);
        assertEquals("Lorg/objectweb/asm/ClassWriter;", node.fields.get(1).desc);
    }
}
