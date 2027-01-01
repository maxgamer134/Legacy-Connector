package org.kylebeep.legacyconnector.loader.transform.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** The legacy API's root class is also its mod's bootstrap. Addons read its logger, random and pulse manager. */
public final class TinkersApiBootstrap1122 {
    /** Runtime class that keeps the {@code registerOredictMeltingCasting} calls for the native export. */
    static final String RECORDER = "org/kylebeep/legacyconnector/compat/tinkers/OredictCasting1122";

    private TinkersApiBootstrap1122() {}

    public static void isolate(String nativeId, ClassNode node) {
        if (!nativeId.equals("modernfoundry") && !nativeId.equals("tconstruct") && !nativeId.equals("tinkersclassic")) return;
        if (node.name.equals("slimeknights/tconstruct/library/MaterialIntegration")) {
            for (MethodNode method : node.methods) {
                if (!method.name.equals("preInit") || !method.desc.equals("()V")) continue;
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (!(insn instanceof MethodInsnNode call) || !call.owner.equals("slimeknights/mantle/pulsar/control/PulseManager")
                            || !call.name.equals("isPulseLoaded") || !call.desc.equals("(Ljava/lang/String;)Z")) continue;
                    AbstractInsnNode pulse = previous(call), manager = previous(pulse);
                    if (!(pulse instanceof LdcInsnNode name) || !"TinkerSmeltery".equals(name.cst)
                            || !(manager instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.GETSTATIC
                            || !field.owner.equals("slimeknights/tconstruct/TConstruct") || !field.name.equals("pulseManager")) continue;
                    // The native mod always provides the smeltery. The original API otherwise strips the addon's fluid.
                    method.instructions.remove(manager);
                    method.instructions.remove(pulse);
                    method.instructions.set(call, new InsnNode(Opcodes.ICONST_1));
                }
            }
            return;
        }
        if (node.name.equals("slimeknights/tconstruct/smeltery/TinkerSmeltery")) {
            // The smeltery module never runs next to the native mod, so its cast item stacks (castIngot, castNugget, ...) stay null. Addons'
            // MaterialIntegration.integrate calls this method for every ore dictionary fluid and RecipeMatch.ofNBT(null) threw in init (TAIGA, #496).
            // The call is recorded instead: the native export writes melting and casting of the ore dictionary shapes for the fluid. The melting half needs no
            // casts and stays the original's: add-ons ask TinkerRegistry.getMelting for the fluid and amount of a metal's items (Ender IO's casting).
            for (MethodNode method : node.methods) {
                if (method.name.equals("registerToolpartMeltingCasting") && method.desc.equals("(Lslimeknights/tconstruct/library/materials/Material;)V")) {
                    // with Tinkers 1.7.10 the tool parts of this API are stand-ins: the material is cast into 1.7.10's own parts instead
                    LabelNode original = new LabelNode();
                    InsnList start = new InsnList();
                    start.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RECORDER, "ownParts", "()Z", false));
                    start.add(new JumpInsnNode(Opcodes.IFEQ, original));
                    start.add(new InsnNode(Opcodes.RETURN));
                    start.add(original);
                    start.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                    method.instructions.insert(start);
                    method.maxStack = Math.max(method.maxStack, 1);
                    continue;
                }
                if (!method.name.equals("registerOredictMeltingCasting") || !method.desc.equals("(Lnet/minecraftforge/fluids/Fluid;Ljava/lang/String;)V")) continue;
                AbstractInsnNode melted = null;
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && call.name.equals("addKnownOreFluid")) melted = insn;
                }
                if (melted == null) {
                    method.instructions.clear();
                } else {
                    while (method.instructions.getLast() != melted) method.instructions.remove(method.instructions.getLast());
                    LabelNode original = new LabelNode();
                    InsnList start = new InsnList();
                    start.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    start.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    start.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RECORDER, "begin", "(Ljava/lang/Object;Ljava/lang/String;)Z", false));
                    start.add(new JumpInsnNode(Opcodes.IFNE, original));
                    start.add(new InsnNode(Opcodes.RETURN));
                    start.add(original);
                    start.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                    method.instructions.insert(start);
                }
                method.tryCatchBlocks.clear();
                if (method.localVariables != null) method.localVariables.clear();
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
                method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RECORDER, "record", "(Ljava/lang/Object;Ljava/lang/String;)V", false));
                method.instructions.add(new InsnNode(Opcodes.RETURN));
                method.maxStack = Math.max(method.maxStack, 2);
            }
            return;
        }
        if (!node.name.equals("slimeknights/tconstruct/TConstruct")) return;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("<clinit>")) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.owner.equals("slimeknights/tconstruct/library/book/TinkerBook") && call.name.equals("init") && call.desc.equals("()V")) {
                    method.instructions.remove(call);
                    continue;
                }
                if (!call.owner.equals("slimeknights/mantle/pulsar/control/PulseManager")
                        || !call.name.equals("registerPulse") || !call.desc.equals("(Ljava/lang/Object;)V")) continue;
                AbstractInsnNode ctor = previous(call), dup = previous(ctor), allocation = previous(dup), field = previous(allocation);
                if (!(ctor instanceof MethodInsnNode init) || !init.name.equals("<init>") || !init.desc.equals("()V")
                        || dup == null || dup.getOpcode() != Opcodes.DUP || !(allocation instanceof TypeInsnNode type) || type.getOpcode() != Opcodes.NEW
                        || !type.desc.equals(init.owner) || !(field instanceof FieldInsnNode manager) || manager.getOpcode() != Opcodes.GETSTATIC
                        || !manager.owner.equals(node.name) || !manager.name.equals("pulseManager")) continue;
                // Remove the content-module constructor as well. Merely skipping registerPulse initializes its items.
                for (AbstractInsnNode part : new AbstractInsnNode[]{field, allocation, dup, ctor, call}) method.instructions.remove(part);
            }
        }
    }

    private static AbstractInsnNode previous(AbstractInsnNode node) {
        if (node == null) return null;
        do { node = node.getPrevious(); } while (node != null && node.getOpcode() < 0);
        return node;
    }
}
