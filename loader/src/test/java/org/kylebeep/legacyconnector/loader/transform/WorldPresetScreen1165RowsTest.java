package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.16's create-world screen world type part: WorldPreset and WorldGenSettingsComponent stand-ins and their field rows (stage A1). */
class WorldPresetScreen1165RowsTest {
    private static final String O = "net/minecraft/client/gui/screens/worldselection/";
    private static final String WP = "org/kylebeep/legacyconnector/v1_16_5/client/WorldPreset1165";
    private static final String WC = "org/kylebeep/legacyconnector/v1_16_5/client/WorldGenSettingsComponent1165";

    @Test
    void theClassesAreRenamedToTheStandIns() {
        for (String version : List.of("1.16.5", "1.17.1", "1.18.1", "1.18.2")) {
            Mc1201Tables t = Mc1201Tables.forSource(version);
            assertEquals(WP, t.classes.get(O + "WorldPreset"), version);
            assertEquals(WC, t.classes.get(O + "WorldGenSettingsComponent"), version);
            String registries = "net/minecraft/core/RegistryAccess" + (version.equals("1.18.2") ? "$Frozen" : "");
            assertNotNull(t.calls.get(WC + ".$get$registryHolder()L" + registries + ";"), version);
        }
        // 1.19 gave the screen part other fields
        assertNull(Mc1201Tables.forSource("1.19.2").classes.get(O + "WorldGenSettingsComponent"));
    }

    /** What {@code Minecraft.screen} is while a new world's screen opens; from 1.19 on the game's own message stood there too. */
    @Test
    void theOpenScreenIsReadThroughTheLayerUpTo1182() {
        String row = "net/minecraft/client/Minecraft.$get$screen()Lnet/minecraft/client/gui/screens/Screen;";
        for (String version : List.of("1.16.5", "1.17.1", "1.18.1", "1.18.2")) assertNotNull(Mc1201Tables.forSource(version).calls.get(row), version);
        for (String version : List.of("1.19.2", "1.20.1")) assertNull(Mc1201Tables.forSource(version).calls.get(row), version);
    }

    /** {@code screen.worldGenSettingsComponent.preset = screen.worldGenSettingsComponent.preset} (names as the class remapper leaves them). */
    @Test
    void theComponentFieldsAreReadAndWrittenThroughTheStandIn() {
        for (String version : List.of("1.16.5", "1.17.1", "1.18.1", "1.18.2")) readAndWritten(version);
    }

    private static void readAndWritten(String version) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/client/GuiHandler";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "opened", "(L" + O + "CreateWorldScreen;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, O + "CreateWorldScreen", "worldGenSettingsComponent", "L" + WC + ";"));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, O + "CreateWorldScreen", "worldGenSettingsComponent", "L" + WC + ";"));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, WC, "preset", "Ljava/util/Optional;"));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, WC, "preset", "Ljava/util/Optional;"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 1;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(version));
        List<String> calls = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i)
                .map(c -> c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name).toList();
        assertEquals(List.of("WorldGenSettingsComponent1165.of", "WorldGenSettingsComponent1165.of", "WorldGenSettingsComponent1165.preset",
                "WorldGenSettingsComponent1165.setPreset"), calls);
        assertEquals(0, Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof FieldInsnNode).count(), "no field access is left");
    }
}
