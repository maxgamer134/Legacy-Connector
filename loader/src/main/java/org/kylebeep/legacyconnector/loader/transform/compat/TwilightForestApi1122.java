package org.kylebeep.legacyconnector.loader.transform.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * MOD-SPECIFIC (Twilight Forest 1.12.2 as the API library of the native Twilight Forest 1.21.1; keyed by class names, easy to remove).
 * Add-ons (Electroblob's Wizardry's Twilight Forest Spell Pack) reach the mod through its proxy, its particle types and its dimension
 * config, which the original mod set up at startup; the library does not start, so the native mod answers instead
 * (runtime {@code compat/twilightforest/TwilightForestNative1122}):
 * <ul>
 *   <li>{@code TwilightForestMod.proxy} is a common proxy (it was the {@code @SidedProxy}, left null).</li>
 *   <li>{@code TFCommonProxy.spawnParticle} spawns the native mod's particle of the same name ({@code LARGE_FLAME} is
 *       {@code twilightforest:large_flame}) on the client.</li>
 *   <li>{@code TFConfig.dimension.dimensionID} is the 1.12 id of the native Twilight Forest dimension, not the old default 7;
 *       the runtime gets the config object to set it again in each world.</li>
 *   <li>{@code TFPacketHandler.CHANNEL} registers the mod's messages when it is made.</li>
 * </ul>
 */
public final class TwilightForestApi1122 {
    private static final String HOOK = "org/kylebeep/legacyconnector/compat/twilightforest/TwilightForestNative1122";

    private TwilightForestApi1122() {}

    public static void isolate(String nativeId, ClassNode node) {
        if (!"twilightforest".equals(nativeId)) return;
        switch (node.name) {
            case "twilightforest/TwilightForestMod" -> proxy(node);
            case "twilightforest/TFCommonProxy" -> particles(node);
            case "twilightforest/TFConfig$Dimension" -> dimension(node);
            case "twilightforest/network/TFPacketHandler" -> messages(node);
            default -> {
            }
        }
    }

    /** {@code proxy = new TFCommonProxy()} at the end of the static initializer. */
    private static void proxy(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<clinit>")) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.RETURN) continue;
                InsnList set = new InsnList();
                set.add(new TypeInsnNode(Opcodes.NEW, "twilightforest/TFCommonProxy"));
                set.add(new InsnNode(Opcodes.DUP));
                set.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "twilightforest/TFCommonProxy", "<init>", "()V", false));
                set.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "proxy", "Ltwilightforest/TFCommonProxy;"));
                m.instructions.insertBefore(insn, set);
            }
            m.maxStack = Math.max(m.maxStack, 2);
        }
    }

    /** {@code spawnParticle(type, x, y, z, vx, vy, vz)} hands its arguments to the runtime hook. */
    private static void particles(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("spawnParticle") || !m.desc.equals("(Ltwilightforest/client/particle/TFParticleType;DDDDDD)V")) continue;
            InsnList body = new InsnList();
            body.add(new VarInsnNode(Opcodes.ALOAD, 1));
            for (int i = 0; i < 6; i++) body.add(new VarInsnNode(Opcodes.DLOAD, 2 + 2 * i));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "particle", "(Ljava/lang/Object;DDDDDD)V", false));
            body.add(new InsnNode(Opcodes.RETURN));
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            if (m.localVariables != null) m.localVariables.clear();
            m.instructions.add(body);
            m.maxStack = Math.max(m.maxStack, 13);
            m.maxLocals = Math.max(m.maxLocals, 14);
        }
    }

    /** The channel registers its messages when it is made ({@code init()} ran in the mod's preInit): add-ons send them (the annihilate effect). */
    private static void messages(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<clinit>")) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.RETURN) m.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, "init", "()V", false));
            }
        }
    }

    /** The default dimension id (7) becomes the native dimension's 1.12 id, and the hook gets the object: the id differs from world to world. */
    private static void dimension(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof FieldInsnNode put) || put.getOpcode() != Opcodes.PUTFIELD || !put.name.equals("dimensionID")) continue;
                AbstractInsnNode value = insn.getPrevious();
                while (value != null && value.getOpcode() < 0) value = value.getPrevious();
                if (value == null || value.getOpcode() != Opcodes.BIPUSH && value.getOpcode() != Opcodes.SIPUSH
                        && !(value.getOpcode() >= Opcodes.ICONST_M1 && value.getOpcode() <= Opcodes.ICONST_5)) continue;
                m.instructions.set(value, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "dimensionId", "()I", false));
                InsnList keep = new InsnList();
                keep.add(new VarInsnNode(Opcodes.ALOAD, 0));
                keep.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "config", "(Ljava/lang/Object;)V", false));
                m.instructions.insert(insn, keep);
            }
        }
    }
}
