package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: ASJCore (ASJLib + ASJPatcher) 1.7.0.3 for 1.7.10, the library of Alfheim. */
final class AsjCoreFixes {
    private static final String HOOKS = "AsjCoreHooks";
    private static final String BUF = "Lio/netty/buffer/ByteBuf;";

    private AsjCoreFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of("alexsocol/asjlib/command/CommandRtp", "/rtp searches its random column on the server thread, after the chunk has loaded (it read the world from a worker thread)", (c, a) -> {
                    MethodNode m = a.method("processCommand");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.INVOKEDYNAMIC), op(Opcodes.INVOKEINTERFACE));
                    if (r == null || find(m, field(Opcodes.GETSTATIC, "executor")).size() != 1) return false;
                    InvokeDynamicInsnNode indy = (InvokeDynamicInsnNode) r[0];
                    MethodInsnNode exec = (MethodInsnNode) r[1];
                    if (!exec.owner.equals("java/util/concurrent/ExecutorService") || !exec.name.equals("execute") || !exec.desc.equals("(Ljava/lang/Runnable;)V")) return false;
                    if (!indy.name.equals("run") || indy.bsmArgs.length < 2 || !(indy.bsmArgs[1] instanceof Handle impl) || !impl.getOwner().equals(c.name)) return false;
                    // the lambda's captures, in order: x ref, radius, world, centre x, coordinate limit, z ref, centre z, y ref, sender
                    Type[] args = Type.getArgumentTypes(indy.desc);
                    String refs = "LILIILILL";
                    if (args.length != refs.length()) return false;
                    for (int k = 0; k < args.length; k++) {
                        boolean isInt = args[k].getSort() == Type.INT, isRef = args[k].getSort() == Type.OBJECT;
                        if (refs.charAt(k) == 'I' ? !isInt : !isRef) return false;
                    }
                    if (!args[2].getInternalName().endsWith("net/minecraft/world/World") || !args[8].getInternalName().endsWith("net/minecraft/command/ICommandSender")) return false;
                    MethodNode lambda = a.method(impl.getName(), impl.getDesc());
                    if (lambda == null || !impl.getDesc().equals(Type.getMethodDescriptor(Type.VOID_TYPE, args))) return false;
                    // the lambda: x and z from world.rand around (centre x, centre z), y = searchSuitableYLevel, then tp or the fail message
                    if (find(lambda, load(Opcodes.ALOAD, 2), field(Opcodes.GETFIELD, "rand")).size() != 2
                            || one(lambda, load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "element"), load(Opcodes.ALOAD, 5), field(Opcodes.GETFIELD, "element"), call("searchSuitableYLevel")) == null
                            || one(lambda, call("searchSuitableYLevel"), field(Opcodes.PUTFIELD, "element")) == null
                            || find(lambda, ldc("asjcore.commands.rtp.fail")).size() != 1 || find(lambda, call("tp")).size() != 1) return false;
                    remove(m, indy);
                    replace(m, exec, new FieldInsnNode(Opcodes.GETSTATIC, c.name, "INSTANCE", "L" + c.name + ";"), hook(HOOKS, "rtp",
                            "(Ljava/util/concurrent/ExecutorService;Ljava/lang/Object;ILjava/lang/Object;IILjava/lang/Object;ILjava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("alexsocol/patcher/network/MessageTpRequest$Companion", "/chunkmap teleport clicks need permission level 2 and a spot inside the world border (any player could teleport anywhere)", (c, a) -> {
                    MethodNode m = null;
                    for (MethodNode n : c.methods) if (n.name.equals("onMessage") && n.desc.startsWith("(Lalexsocol/patcher/network/MessageTpRequest;")) m = n;
                    if (m == null) return false;
                    AbstractInsnNode[] top = one(m, callOn("net/minecraft/world/World", "getTopSolidOrLiquidBlock"));
                    AbstractInsnNode[] player = one(m, field(Opcodes.GETFIELD, "playerEntity"), op(Opcodes.ASTORE));
                    if (top == null || player == null) return false;
                    MethodInsnNode send = null;
                    for (AbstractInsnNode i : code(m)) {
                        if (i instanceof MethodInsnNode n && n.getOpcode() == Opcodes.INVOKESTATIC && n.owner.equals("alexsocol/asjlib/ASJUtilities") && n.name.equals("sendToDimensionWithoutPortal")) {
                            if (send != null) return false;
                            send = n;
                        }
                    }
                    if (send == null || !send.desc.equals("(" + a.mcDesc("net/minecraft/entity/Entity") + "IDDD)V")) return false;
                    MethodInsnNode topCall = (MethodInsnNode) top[0];
                    if (topCall.getOpcode() != Opcodes.INVOKEVIRTUAL || !topCall.desc.equals("(II)I")) return false;
                    int playerVar = ((VarInsnNode) player[1]).var;
                    List<AbstractInsnNode> order = code(m);
                    if (order.indexOf(player[1]) > order.indexOf(topCall)) return false;
                    // the y = -1 lookup reads the world at the requested column: only for a player who may teleport there
                    replace(m, topCall, aload(playerVar), hook(HOOKS, "tpTopY", "(L" + topCall.owner + ";IILjava/lang/Object;)I"));
                    replace(m, send, new LdcInsnNode(Type.getObjectType(send.owner)), hook(HOOKS, "tpRequest", "(Ljava/lang/Object;IDDDLjava/lang/Class;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("alexsocol/patcher/network/MessageChunkMap", "/chunkmap sends the server's world seed with the map, for the slime chunks (the client used its own seed)", (c, a) -> {
                    MethodNode out = a.method("toCustomBytes", "(" + BUF + ")V"), in = a.method("fromCustomBytes", "(" + BUF + ")V");
                    if (out == null || in == null || find(out, op(Opcodes.RETURN)).size() != 1 || find(in, op(Opcodes.RETURN)).size() != 1) return false;
                    if (find(out, op(Opcodes.ATHROW)).size() + find(in, op(Opcodes.ATHROW)).size() != 0) return false;
                    if (!a.hasField("loaded") || !a.hasField("forced") || !a.hasField("worldSpawn")) return false;
                    beforeReturns(out, () -> new AbstractInsnNode[] {aload(1), hook(HOOKS, "writeChunkMapSeed", "(" + BUF + ")V")});
                    beforeReturns(in, () -> new AbstractInsnNode[] {aload(1), hook(HOOKS, "readChunkMapSeed", "(" + BUF + ")V")});
                    out.maxStack = Math.max(out.maxStack, 1);
                    in.maxStack = Math.max(in.maxStack, 1);
                    return true;
                }),
                PortFix.of("alexsocol/patcher/client/GuiChunkMap", "/chunkmap slime chunks come from the server's world seed (sent with the map), not the client's", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc(987234911L), callOn("net/minecraft/world/chunk/Chunk", "getRandomWithSeed"), intConst(10), call("nextInt", "(I)I"))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || find(in, field(Opcodes.GETSTATIC, "SLIMECHUNK")).size() != 1) return false;
                    MethodInsnNode n = (MethodInsnNode) found[1];
                    if (!n.desc.equals("(J)Ljava/util/Random;")) return false;
                    replace(in, n, hook(HOOKS, "slimeChunkRandom", "(L" + n.owner + ";J)Ljava/util/Random;"));
                    return true;
                }));
    }
}
