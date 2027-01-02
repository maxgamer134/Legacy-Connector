package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A class whose unknown supertypes are all Mojang's libraries inherits no game class. */
class LibraryHierarchy1201Test {
    @Test
    void aRecordImplementingACodecIsNoPositionSourceType() {
        ClassNode codec = new ClassNode();
        codec.version = Opcodes.V21;
        codec.name = "test/XorCodec";
        codec.superName = "java/lang/Record";
        codec.interfaces.add("com/mojang/serialization/Codec");
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(codec);
        assertFalse(h.mayInherit(codec.name, "net/minecraft/world/level/gameevent/PositionSourceType"));
        assertFalse(h.reachesUnknown(codec.name));
    }
}
