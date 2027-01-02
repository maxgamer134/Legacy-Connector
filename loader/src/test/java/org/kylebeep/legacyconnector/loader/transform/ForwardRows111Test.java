package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.objectweb.asm.Opcodes.*;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.ForwardMembers;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Rows of the 1.9.4 to 1.11.2 tables apply to the versions whose game had the shape, and to no newer one. */
class ForwardRows111Test {
    private static final String P = "net/minecraft/";
    private static final String SHIM = "legacyconnector/v1_12_2/net/minecraft/";

    private static String[] read(LegacyVersion v, String member) {
        return ForwardMembers.forVersion(v).fieldCallRules().get(P + member);
    }

    @Test
    void fieldsOf1112() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2, LegacyVersion.V1_11_2}) {
            assertNotNull(read(v, "item/crafting/CraftingManager.recipes"), v.id());
            assertNotNull(read(v, "client/gui/GuiMainMenu.panoramaTimer"), v.id());
            assertNotNull(ForwardMembers.forVersion(v).fieldSetRules().get(P + "client/gui/GuiMainMenu.panoramaTimer"), v.id());
        }
        assertNull(read(LegacyVersion.V1_12_2, "client/gui/GuiMainMenu.panoramaTimer"));
    }

    @Test
    void theTileEntityMapEndsWith1102() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            assertNotNull(read(v, "tileentity/TileEntity.classToNameMap"), v.id());
        }
        assertNull(read(LegacyVersion.V1_11_2, "tileentity/TileEntity.classToNameMap"));
    }

    private static String target(LegacyVersion v, int opcode, String owner, String name, String desc) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/User";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "()V", null, null);
        MethodInsnNode call = new MethodInsnNode(opcode, SHIM + owner, name, desc, false);
        m.instructions.add(call);
        c.methods.add(m);
        ForwardRedirects.apply(c, v);
        for (var i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode now) return now.owner.substring(now.owner.lastIndexOf('/') + 1) + "." + now.name;
        return null;
    }

    @Test
    void outlinesWithWholeNumberColoursEndWith194() {
        String box = "(L" + SHIM + "util/math/AxisAlignedBB;IIII)V";
        assertEquals("Client189.drawOutlinedBoundingBox", target(LegacyVersion.V1_8_9, INVOKESTATIC, "client/renderer/RenderGlobal", "drawOutlinedBoundingBox", box));
        assertEquals("Client189.drawOutlinedBoundingBox", target(LegacyVersion.V1_9_4, INVOKESTATIC, "client/renderer/RenderGlobal", "drawOutlinedBoundingBox", box));
        assertEquals("RenderGlobal.drawOutlinedBoundingBox", target(LegacyVersion.V1_10_2, INVOKESTATIC, "client/renderer/RenderGlobal", "drawOutlinedBoundingBox", box));
    }

    @Test
    void theSideByThreadNameEndsWith1102() {
        String desc = "()Llegacyconnector/v1_12_2/net/minecraftforge/fml/relauncher/Side;";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            assertEquals("Redirects194.getEffectiveSide", sideCall(v, desc), v.id());
        }
        assertEquals("FMLCommonHandler.getEffectiveSide", sideCall(LegacyVersion.V1_11_2, desc));
        assertEquals("FMLCommonHandler.getEffectiveSide", sideCall(LegacyVersion.V1_12_2, desc));
    }

    private static String sideCall(LegacyVersion v, String desc) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/User";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "()V", null, null);
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "legacyconnector/v1_12_2/net/minecraftforge/fml/common/FMLCommonHandler", "getEffectiveSide", desc, false));
        c.methods.add(m);
        ForwardRedirects.apply(c, v);
        var now = (MethodInsnNode) m.instructions.getFirst();
        return now.owner.substring(now.owner.lastIndexOf('/') + 1) + "." + now.name;
    }

    @Test
    void theChestOfAHorseEndsWith1102() {
        String horse = "entity/passive/EntityHorse";
        assertEquals("Redirects1102.isChested", target(LegacyVersion.V1_10_2, INVOKEVIRTUAL, horse, "isChested", "()Z"));
        assertEquals("Redirects1102.setChested", target(LegacyVersion.V1_8_9, INVOKEVIRTUAL, horse, "setChested", "(Z)V"));
        assertEquals("EntityHorse.isChested", target(LegacyVersion.V1_11_2, INVOKEVIRTUAL, horse, "isChested", "()Z"));
    }
}
