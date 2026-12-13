package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MOD-SPECIFIC FIXES: Thaumcraft NEI Plugin (1.7.10). Its recipe handlers list an arcane, crucible or infusion recipe only once the player has
 * the recipe's research. NEI asked them on every lookup; EMI and JEI build their recipe list once, when the player joins, so a recipe stayed
 * hidden after its research was done (and recipe viewers list every recipe anyway). The research check answers "complete".
 */
final class ThaumcraftNeiPluginFixes {
    private static final String P = "com/djgiannuzz/thaumcraftneiplugin/nei/recipehandler/";
    private static final String[] HANDLERS = {"ArcaneShapedRecipeHandler", "ArcaneShapelessRecipeHandler", "CrucibleRecipeHandler", "InfusionRecipeHandler"};

    private ThaumcraftNeiPluginFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        for (String handler : HANDLERS) {
            all.add(PortFix.of(P + handler, "Recipe viewers list " + handler + "'s recipes whatever research the player has (EMI/JEI build the list once)", (c, a) -> {
                int changed = 0;
                for (MethodNode m : c.methods) {
                    for (AbstractInsnNode i : m.instructions.toArray()) {
                        if (!(i instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals("thaumcraft/api/ThaumcraftApiHelper")
                                || !call.name.equals("isResearchComplete") || !call.desc.equals("(Ljava/lang/String;Ljava/lang/String;)Z")) continue;
                        m.instructions.insertBefore(call, new InsnNode(Opcodes.POP2));
                        m.instructions.set(call, new InsnNode(Opcodes.ICONST_1));
                        changed++;
                    }
                }
                return changed > 0;
            }));
        }
        return all;
    }
}
