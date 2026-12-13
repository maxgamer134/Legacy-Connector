package org.kylepitcock.legacyconnector.loader.transform.compat;

import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MOD-SPECIFIC (Thaumcraft 4's {@code thaumcraft/common/tiles/TileFluxScrubber}; keyed by class name, easy to remove). With Thaumcraft 6
 * running, TC4's flux is TC6's aura flux (compat/thaumcraft/Tc4FluxInTc6), so the scrubber, which cleaned flux gas and goo blocks, also
 * cleans the aura: {@code checkFlux()} first asks the hook to drain one unit of the chunk's aura flux, rewarded like a cleaned block.
 */
public final class FluxScrubberLink {
    public static final String NOTE = "The Flux Scrubber also cleans Thaumcraft 6's aura flux";
    private static final String HOOK = "org/kylepitcock/legacyconnector/compat/thaumcraft/Tc4FluxInTc6";
    private static final String OWNER = "thaumcraft/common/tiles/TileFluxScrubber";

    private FluxScrubberLink() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version.family() != LegacyVersion.V1_7_10 || !node.name.endsWith(OWNER)) return 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("checkFlux") || !m.desc.equals("()V")) continue;
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "scrub", "(Ljava/lang/Object;)V", false));
            m.instructions.insert(head);
            m.maxStack = Math.max(m.maxStack, 1);
            return 1;
        }
        return 0;
    }
}
