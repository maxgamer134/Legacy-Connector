package org.kylepitcock.legacyconnector.loader.transform.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Adapts StorageBox 3.2.5's invalid channel id, duplicate registration helpers, and pre-1.20.5 packet sends. */
public final class StorageBox1201 implements Opcodes {
    private static final String MAIN = "net/minecraft/storagebox/mod_StorageBox";
    private static final String PROXY = "net/minecraft/storagebox/ProxyClient";
    private static final String RAW = "legacyconnector/v1_20_1/net/minecraftforge/network/RawChannels";
    private static final String PAYLOAD = "net/minecraft/network/protocol/common/custom/CustomPacketPayload";
    private static final String ID = "storagebox:mod_storagebox";
    private static final String HELPER = "RegisterEvent$RegisterHelper;";

    private StorageBox1201() {}

    /** Applies only to the two classes and method shapes in the supplied 1.20.1 StorageBox build. */
    public static int apply(ClassNode node) {
        if (MAIN.equals(node.name)) return applyMain(node);
        if (PROXY.equals(node.name)) return applyProxy(node);
        return 0;
    }

    private static int applyMain(ClassNode node) {
        int changes = 0;
        int namespacedIds = 0;
        MethodNode constructor = find(node, "<init>", "()V");
        if (constructor == null) return 0;
        for (AbstractInsnNode instruction : constructor.instructions.toArray()) {
            if (instruction instanceof LdcInsnNode constant && "mod_storagebox".equals(constant.cst)) {
                constant.cst = ID;
                changes++;
                namespacedIds++;
            }
        }
        if (namespacedIds != 1) throw unsupported(node, "expected one invalid channel id in constructor");


        for (String helper : new String[] {"registerItems", "registerContainerType", "registerRecipes"}) {
            MethodNode method = null;
            for (MethodNode candidate : node.methods) {
                if (helper.equals(candidate.name) && candidate.desc.contains(HELPER) && candidate.desc.endsWith(")V")) {
                    if (method != null) throw unsupported(node, "ambiguous " + helper + " helper");
                    method = candidate;
                }
            }
            if (method == null || (method.access & ACC_STATIC) == 0) throw unsupported(node, "missing static " + helper + " helper");
            changes += guardSuccessfulRegistration(node, method);
        }
        return changes;
    }

    private static int guardSuccessfulRegistration(ClassNode node, MethodNode method) {
        String fieldName = "storageboxfix$" + method.name;
        String desc = "Z";
        if (hasField(node, fieldName, desc)) throw unsupported(node, "registration guard already exists: " + fieldName);
        node.fields.add(new FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, fieldName, desc, null, null));
        method.access |= ACC_SYNCHRONIZED;
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (instruction.getOpcode() == RETURN) {
                method.instructions.insertBefore(instruction, new InsnNode(ICONST_1));
                method.instructions.insertBefore(instruction, new FieldInsnNode(PUTSTATIC, MAIN, fieldName, desc));
            }
        }
        InsnList check = new InsnList();
        LabelNode run = new LabelNode();
        check.add(new FieldInsnNode(GETSTATIC, MAIN, fieldName, desc));
        check.add(new JumpInsnNode(IFEQ, run));
        check.add(new InsnNode(RETURN));
        check.add(run);
        method.instructions.insert(check);
        return 1;
    }

    private static int applyProxy(ClassNode node) {
        MethodNode method = find(node, "inputKeyEvent", "()V");
        if (method == null) throw unsupported(node, "missing inputKeyEvent()V");
        int count = 0;
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (instruction instanceof MethodInsnNode call && "toPacketBuffer".equals(call.name)) {
                replacePacketSend(node, method.instructions, call);
                count++;
            }
        }
        if (count != 2) throw unsupported(node, "expected two toPacketBuffer calls in inputKeyEvent, found " + count);
        return count;
    }

    private static void replacePacketSend(ClassNode owner, InsnList code, MethodInsnNode bufferCall) {
        AbstractInsnNode data = bufferCall.getPrevious();
        if (data instanceof MethodInsnNode write && "write".equals(write.name)) data = data.getPrevious();
        if (data == null || data.getOpcode() != ALOAD) throw unsupported(owner, "unexpected packet byte[] expression");

        AbstractInsnNode connection = data.getPrevious();
        while (!(connection instanceof MethodInsnNode call && "getConnection".equals(call.name))) {
            if (connection == null || connection instanceof JumpInsnNode) throw unsupported(owner, "missing uninterrupted client connection expression");
            connection = connection.getPrevious();
        }
        AbstractInsnNode start = connection.getPrevious();
        AbstractInsnNode end = bufferCall.getNext();
        while (!(end instanceof MethodInsnNode send && "send".equals(send.name))) {
            if (end == null || end.getOpcode() == RETURN || end instanceof JumpInsnNode) throw unsupported(owner, "missing uninterrupted packet send");
            end = end.getNext();
        }

        removeUntil(code, start, data);
        InsnList payload = new InsnList();
        payload.add(new LdcInsnNode(ID));
        payload.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/resources/ResourceLocation", "parse", "(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;", false));
        code.insertBefore(data, payload);
        code.insertBefore(bufferCall, new MethodInsnNode(INVOKESTATIC, RAW, "fromWire", "(Lnet/minecraft/resources/ResourceLocation;[B)L" + PAYLOAD + ";", false));
        code.insertBefore(bufferCall, new InsnNode(ICONST_0));
        code.insertBefore(bufferCall, new TypeInsnNode(ANEWARRAY, PAYLOAD));
        code.insertBefore(bufferCall, new MethodInsnNode(INVOKESTATIC, "net/neoforged/neoforge/network/PacketDistributor", "sendToServer", "(L" + PAYLOAD + ";[L" + PAYLOAD + ";)V", false));
        removeUntil(code, bufferCall, end.getNext());
    }

    private static void removeUntil(InsnList code, AbstractInsnNode start, AbstractInsnNode stop) {
        for (AbstractInsnNode instruction = start; instruction != stop;) {
            if (instruction == null) throw new IllegalStateException("StorageBox bytecode range ended unexpectedly");
            AbstractInsnNode next = instruction.getNext();
            code.remove(instruction);
            instruction = next;
        }
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) if (name.equals(method.name) && desc.equals(method.desc)) return method;
        return null;
    }

    private static boolean hasField(ClassNode node, String name, String desc) {
        for (FieldNode field : node.fields) if (name.equals(field.name) && desc.equals(field.desc)) return true;
        return false;
    }

    private static IllegalStateException unsupported(ClassNode node, String detail) {
        return new IllegalStateException("Unsupported StorageBox 1.20.1 bytecode in " + node.name + ": " + detail);
    }
}
