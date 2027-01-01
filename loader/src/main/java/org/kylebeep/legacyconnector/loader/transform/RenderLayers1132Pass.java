package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Forward stage Y0 (1.13.2 to 1.14.4): the game's render layers. 1.13.2 gave each the renderer class it was written for ({@code new LayerSaddle(RenderPig)},
 * {@code new LayerStrayClothing(RenderLivingBase)}), 1.14 takes the interface {@code RenderLayerParent} that every such renderer implements: the constructor's
 * parameter is widened, and the rows of the later versions find the call. The arrow layer still takes the renderer. The armor layer made its two models in
 * {@code initArmor()}, which a mod's layer overrides: it is the layer's class with that method. Runs after the class renames; names are the host's.
 */
final class RenderLayers1132Pass {
    private static final String RENDERER = "net/minecraft/client/renderer/entity/", LAYERS = RENDERER + "layers/", OURS = "org/kylebeep/legacyconnector/";
    static final String LIVING = RENDERER + "LivingEntityRenderer", PARENT = RENDERER + "RenderLayerParent", LAYER = LAYERS + "RenderLayer";
    static final String ARMOR = LAYERS + "HumanoidArmorLayer", ARMOR_1132 = OURS + "v1_13_2/client/ArmorLayer1132";

    private RenderLayers1132Pass() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        if (ARMOR.equals(node.superName)) {
            node.superName = ARMOR_1132;
            node.signature = null; // only reflection reads it
            n++;
        }
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in.getOpcode() == Opcodes.NEW && ((TypeInsnNode) in).desc.equals(ARMOR)) {
                    ((TypeInsnNode) in).desc = ARMOR_1132;
                    n++;
                } else if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL) {
                    if (call.owner.equals(ARMOR) && (call.name.equals("<init>") || node.superName.equals(ARMOR_1132))) {
                        call.owner = ARMOR_1132;
                        n++;
                    } else if (call.name.equals("<init>") && takesItsRenderer(call, h)) {
                        call.desc = "(L" + PARENT + ";)V";
                        n++;
                    }
                }
            }
        }
        return n;
    }

    private static boolean takesItsRenderer(MethodInsnNode call, Mc1201Hierarchy h) {
        if (call.owner.equals(LAYERS + "ArrowLayer")) return false;
        if (!call.owner.startsWith(LAYERS) && !(call.owner.startsWith(OURS) && h.isSubclassOf(call.owner, LAYER))) return false;
        Type[] args = Type.getArgumentTypes(call.desc);
        if (args.length != 1 || args[0].getSort() != Type.OBJECT) return false;
        String renderer = args[0].getInternalName();
        return renderer.equals(LIVING) || h.isSubclassOf(renderer, LIVING);
    }
}
