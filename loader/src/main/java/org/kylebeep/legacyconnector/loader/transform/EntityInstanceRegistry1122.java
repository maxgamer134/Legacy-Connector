package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Preserve the actual entity in the common getEntry(entity.getClass()) and EntityList.getKey(entity.getClass()) registry idioms. */
final class EntityInstanceRegistry1122 {
    private static final String OLD_NAMES = "org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194";

    private EntityInstanceRegistry1122() {}

    static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_12_2) return 0;
        String prefix = version.linkPrefix();
        String registry = prefix + "net/minecraftforge/fml/common/registry/EntityRegistry";
        String entry = "L" + prefix + "net/minecraftforge/fml/common/registry/EntityEntry;";
        String list = prefix + "net/minecraft/entity/EntityList";
        String name = "L" + prefix + "net/minecraft/util/ResourceLocation;";
        int changed = 0;
        for (var method : node.methods) {
            for (AbstractInsnNode n : method.instructions.toArray()) {
                if (!(n instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL
                        || !call.owner.equals("java/lang/Object") || !call.name.equals("getClass")
                        || !call.desc.equals("()Ljava/lang/Class;")) continue;
                // Require adjacent instructions: a branch or frame boundary between them could use the Class value.
                if (!(n.getNext() instanceof MethodInsnNode lookup) || lookup.getOpcode() != Opcodes.INVOKESTATIC) continue;
                if (lookup.owner.equals(registry) && lookup.name.equals("getEntry") && lookup.desc.equals("(Ljava/lang/Class;)" + entry)) {
                    lookup.name = "mcc$getEntryForInstance";
                    lookup.desc = "(Ljava/lang/Object;)" + entry;
                } else if (lookup.owner.equals(list) && lookup.name.equals("getKey") && lookup.desc.equals("(Ljava/lang/Class;)" + name)) {
                    lookup.name = "mcc$getKeyForInstance";
                    lookup.desc = "(Ljava/lang/Object;)" + name;
                } else if (lookup.owner.equals(OLD_NAMES) && lookup.name.equals("getEntityStringFromClass")) { // what 1.8 to 1.10 asked EntityList
                    lookup.name = "mcc$getEntityStringForInstance";
                    lookup.desc = "(Ljava/lang/Object;)Ljava/lang/String;";
                } else {
                    continue;
                }
                method.instructions.remove(call);
                changed++;
            }
        }
        return changed;
    }
}
