package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A static field of a mod with the name and type of one the game had in a class above: the JVM takes the nearest, and the tables must not know better. */
class OwnStaticFields1201Test implements Opcodes {
    private static final String WIDGET = "net/minecraft/client/gui/components/AbstractWidget", LOCATION = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String HELPER = "Round12ClientCompat.widgetsLocation";

    private static ClassNode cls(String name, String parent, String field, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = parent;
        if (field != null) n.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, field, desc, null, null));
        return n;
    }

    private static MethodNode reads(ClassNode in, String owner, String field, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "f", "()V", null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, owner, field, desc));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 1;
        in.methods.add(m);
        return m;
    }

    private static List<String> reaches(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof FieldInsnNode f) out.add(f.owner + "." + f.name);
            if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        }
        return out;
    }

    private static List<String> read(String through, ClassNode... classes) {
        ClassNode reader = cls("test/Reader", "java/lang/Object", null, null);
        MethodNode m = reads(reader, through, "WIDGETS_LOCATION", LOCATION);
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(reader);
        for (ClassNode c : classes) h.add(c);
        Mc1201Migration.apply(reader, h);
        return reaches(m);
    }

    @Test
    void aModsOwnFieldHidesTheGames() {
        ClassNode own = cls("test/Own", WIDGET, "WIDGETS_LOCATION", LOCATION), below = cls("test/Below", "test/Own", null, null);
        assertEquals(List.of("test/Own.WIDGETS_LOCATION"), read("test/Own", own, below));
        assertEquals(List.of("test/Below.WIDGETS_LOCATION"), read("test/Below", own, below));
        ClassNode constants = cls("test/Constants", "java/lang/Object", "WIDGETS_LOCATION", LOCATION), through = cls("test/Through", WIDGET, null, null);
        constants.access |= ACC_INTERFACE | ACC_ABSTRACT;
        through.interfaces.add("test/Constants");
        assertEquals(List.of("test/Through.WIDGETS_LOCATION"), read("test/Through", constants, through), "an interface comes before the parent");
    }

    @Test
    void theGamesFieldStillComesFromTheHelper() {
        assertEquals(List.of(HELPER), read(WIDGET));
        assertEquals(List.of(HELPER), read("test/None", cls("test/None", WIDGET, null, null)));
        assertEquals(List.of(HELPER), read("test/Other", cls("test/Other", WIDGET, "WIDGETS_LOCATION", "Ljava/lang/String;")), "another type is another field");
    }

    /** The old layers: a log block of a mod with names of its own. */
    @Test
    void theOlderTablesLeaveAModsFieldAloneToo() {
        String log = "legacyconnector/v1_7_10/net/minecraft/block/BlockLog", names = "[Ljava/lang/String;";
        ClassNode own = cls("test/Log", log, "woodType", names), plain = cls("test/PlainLog", log, null, null);
        assertEquals(List.of("test/Log.woodType"), readInOld(own, names));
        assertEquals(List.of("legacyconnector/v1_7_10/net/minecraft/block/BlockOldLog.field_150168_M"), readInOld(plain, names));
    }

    private static List<String> readInOld(ClassNode c, String desc) {
        MethodNode m = reads(c, c.name, "woodType", desc);
        ForwardCalls.apply(c, new Hierarchy(ShimIndex.empty(), null, Map.of(c.name, ClassInfo.of(c)), LegacyVersion.V1_5_2), LegacyVersion.V1_5_2);
        return reaches(m);
    }
}
