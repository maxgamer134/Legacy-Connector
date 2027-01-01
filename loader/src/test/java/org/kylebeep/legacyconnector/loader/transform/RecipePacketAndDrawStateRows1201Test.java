package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Calls of a 1.20.1 mod that 1.21.1 links to something else, or to nothing: the recipe packet, the places in a mesh's buffer, Mekanism's energy units. */
class RecipePacketAndDrawStateRows1201Test implements Opcodes {
    private static List<String> migrated(AbstractInsnNode... code) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/lang/Object;)V", null, null);
        for (AbstractInsnNode in : code) m.instructions.add(in);
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 4;
        m.maxLocals = 1;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
        return out;
    }

    private static List<String> call(String owner, String name, String desc) {
        return migrated(new VarInsnNode(ALOAD, 0), new TypeInsnNode(CHECKCAST, owner), new MethodInsnNode(INVOKEVIRTUAL, owner, name, desc, false), new InsnNode(POP));
    }

    @Test
    void thePacketOfRecipesIsBuiltAndReadThroughTheHolders() {
        String packet = "net/minecraft/network/protocol/game/ClientboundUpdateRecipesPacket";
        assertEquals(List.of("RecipeCompat.updateRecipes"), migrated(new TypeInsnNode(NEW, packet), new InsnNode(DUP), new VarInsnNode(ALOAD, 0),
                new TypeInsnNode(CHECKCAST, "java/util/Collection"), new MethodInsnNode(INVOKESPECIAL, packet, "<init>", "(Ljava/util/Collection;)V", false), new InsnNode(POP)));
        assertEquals(List.of("RecipeCompat.updatedRecipes"), call(packet, "getRecipes", "()Ljava/util/List;"));
    }

    @Test
    void thePlacesInAMeshsBufferAreCountedFromItsDrawState() {
        // under the name mc-classes.tsv gives BufferBuilder$DrawState before the calls are looked at
        for (String name : List.of("vertexBufferSize", "vertexBufferStart", "vertexBufferEnd", "indexBufferStart", "indexBufferEnd", "bufferSize")) {
            assertEquals(List.of("DrawState1201." + name), call("com/mojang/blaze3d/vertex/MeshData$DrawState", name, "()I"));
        }
        assertEquals(List.of("DrawState1201.indexOnly"), call("com/mojang/blaze3d/vertex/MeshData$DrawState", "indexOnly", "()Z"));
    }

    @Test
    void mekanismsUnitsAndRotaryRecipesAreAskedUnderTheirNewNames() {
        String unit = "()Lmekanism/api/energy/IEnergyConversion;", old = "mekanism/api/energy/EnergyConversionHelper", rotary = "mekanism/api/recipes/RotaryRecipe";
        assertEquals(List.of("EnergyCompat.feConversion"), migrated(new MethodInsnNode(INVOKESTATIC, old, "feConversion", unit, false), new InsnNode(POP)));
        assertEquals(List.of("EnergyCompat.jouleConversion"), migrated(new MethodInsnNode(INVOKESTATIC, old, "jouleConversion", unit, false), new InsnNode(POP)));
        assertEquals(List.of("RotaryRecipe.hasChemicalToFluid"), call(rotary, "hasGasToFluid", "()Z"));
        assertEquals(List.of("RotaryRecipe.hasFluidToChemical"), call(rotary, "hasFluidToGas", "()Z"));
    }
}
