package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.call;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.migrate;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.modClass;
import static org.kylebeep.legacyconnector.loader.transform.Screens1165RowsTest.names;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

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

    @Test
    void aScreenForAnotherIsNoticed() {
        assertEquals(List.of(LAYER + "v1_16_5/client/Screens1165.setOpened"), moved(Opcodes.INVOKEVIRTUAL, "net/neoforged/neoforge/client/event/ScreenEvent$Opening",
                "setScreen", "(Lnet/minecraft/client/gui/screens/Screen;)V", "net/neoforged/neoforge/client/event/ScreenEvent$Opening"));
    }
}
