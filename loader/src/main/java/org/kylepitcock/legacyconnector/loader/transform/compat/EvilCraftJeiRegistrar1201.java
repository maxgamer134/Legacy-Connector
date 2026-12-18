package org.kylepitcock.legacyconnector.loader.transform.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * EvilCraft (1.20.1) compat, isolated: spirit furnace recipes the server sends at login may reach the client before JEI has started, when
 * {@code JEIEvilCraftConfig.SPIRIT_FURNACE_RECIPES_REGISTRAR} is still null (NullPointerException, recipes lost). The client handler's read of the field
 * gets a registrar that keeps the list ({@code EvilCraftJeiRegistrar.orPending}), and JEI's store of the field hands the kept lists over
 * ({@code registered}), inside JEI's recipe registration. Runtime side: {@code v1_20_1/compat/EvilCraftJeiRegistrar}.
 */
public final class EvilCraftJeiRegistrar1201 {
    static final String CONFIG = "org/cyclops/evilcraftcompat/modcompat/jei/JEIEvilCraftConfig";
    static final String LOADER = "org/cyclops/evilcraftcompat/modcompat/jei/JeiCompatLoader";
    static final String FIELD = "SPIRIT_FURNACE_RECIPES_REGISTRAR";
    static final String RUNTIME = "org/kylepitcock/legacyconnector/v1_20_1/compat/EvilCraftJeiRegistrar";
    static final String CONSUMER = "(Ljava/util/function/Consumer;)Ljava/util/function/Consumer;";

    private EvilCraftJeiRegistrar1201() {}

    /** The number of field reads and stores routed through the runtime side. */
    public static int apply(ClassNode node) {
        boolean config = node.name.equals(CONFIG);
        if (!config && !node.name.equals(LOADER)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof FieldInsnNode f) || !f.owner.equals(CONFIG) || !f.name.equals(FIELD)) continue;
                if (f.getOpcode() == Opcodes.GETSTATIC && !config) {
                    m.instructions.insert(f, new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "orPending", CONSUMER, false));
                    n++;
                } else if (f.getOpcode() == Opcodes.PUTSTATIC && config) {
                    m.instructions.insertBefore(f, new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "registered", CONSUMER, false));
                    n++;
                }
            }
        }
        return n;
    }
}
