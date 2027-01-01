package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.call;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.migrate;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.modClass;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.names;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Calls of 1.16.5 mods whose old meaning a helper keeps: boxes as given, loot contents without a type, a criterion's condition, a screen for another. */
class OldShapes1165RowsTest {
    private static final String LAYER = "org/kylebeep/legacyconnector/", BOX = "net/minecraft/world/level/levelgen/structure/BoundingBox";
    private static final String CONTENTS = "net/minecraft/world/level/storage/loot/functions/SetContainerContents";

    private static List<String> moved(int opcode, String owner, String name, String desc, String receiver) {
        ClassNode node = modClass("mod/Any", "java/lang/Object");
        MethodNode m = call(opcode, owner, name, desc, receiver);
        node.methods.add(m);
        migrate(node);
        return names(m);
    }

    @Test
    void boxesStayAsTheModGivesThem() {
        String misc = LAYER + "v1_16_5/migrate/Misc1165.";
        assertEquals(List.of(misc + "boxAsGiven"), moved(Opcodes.INVOKESPECIAL, BOX, "<init>", "(IIIIII)V", null));
        assertEquals(List.of(misc + "moved"), moved(Opcodes.INVOKEVIRTUAL, BOX, "moved", "(III)L" + BOX + ";", BOX));
        assertEquals(List.of(misc + "orientBox"), moved(Opcodes.INVOKESTATIC, BOX, "orientBox", "(IIIIIIIIILnet/minecraft/core/Direction;)L" + BOX + ";", null));
    }

    @Test
    void contentsWithoutATypeReachTheHelper() {
        String helper = LAYER + "v1_20_1/migrate/LootCompat.setContents";
        assertEquals(List.of(helper), moved(Opcodes.INVOKESTATIC, CONTENTS, "setContents", "()L" + CONTENTS + "$Builder;", null));
        assertEquals(List.of(helper), moved(Opcodes.INVOKESPECIAL, CONTENTS + "$Builder", "<init>", "()V", null));
    }

    @Test
    void aCriterionsConditionIsAskedThroughTheHelper() {
        assertEquals(List.of(LAYER + "v1_20_1/migrate/Round6Compat.criterionInstance"), moved(Opcodes.INVOKEVIRTUAL, "net/minecraft/advancements/Criterion", "getTrigger",
                "()Lnet/minecraft/advancements/CriterionTriggerInstance;", "net/minecraft/advancements/Criterion"));
    }

    /** The event call as it stands in a mod's jar, through the whole chain: the event's own renames come before the rows of calls. */
    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_16_5", "V1_15_2", "V1_14_4"})
    void aScreenForAnotherIsNoticed(LegacyVersion source, @TempDir Path dir) throws Exception {
        String event = "net/minecraftforge/client/event/GuiOpenEvent", screen = "net/minecraft/client/gui/screen/Screen";
        ClassNode mod = modClass("x/Pictures", "java/lang/Object");
        mod.version = Opcodes.V1_8;
        MethodNode open = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "open", "(L" + event + ";L" + screen + ";)V", null, null);
        open.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        open.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        open.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, event, "setGui", "(L" + screen + ";)V", false));
        open.instructions.add(new InsnNode(Opcodes.RETURN));
        open.maxStack = open.maxLocals = 2;
        mod.methods.add(open);
        ClassWriter bytes = new ClassWriter(0);
        mod.accept(bytes);
        Path input = dir.resolve("in.jar"), output = dir.resolve("out.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry("x/Pictures.class"));
            out.write(bytes.toByteArray());
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        legacy.sourceVersion = source;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        t.transform(legacy, output, Map.of());
        ClassNode after = new ClassNode();
        try (var jar = new JarFile(output.toFile()); var in = jar.getInputStream(jar.getEntry("x/Pictures.class"))) {
            new ClassReader(in.readAllBytes()).accept(after, 0);
        }
        assertEquals(List.of(LAYER + "v1_16_5/client/Screens1165.setOpened"), names(after.methods.stream().filter(m -> m.name.equals("open")).findFirst().orElseThrow()));
    }
}
