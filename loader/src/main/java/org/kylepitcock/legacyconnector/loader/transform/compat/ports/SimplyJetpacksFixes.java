package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: Simply Jetpacks 1.5.x (1.7.10). */
final class SimplyJetpacksFixes {
    private static final String P = "tonius/simplyjetpacks/";
    private static final String HOOKS = "SimplyJetpacksHooks";

    private SimplyJetpacksFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "item/ItemPack", "Armored packs that use no fuel per hit (creative packs) absorb damage (the absorb limit was fuel / cost, 0 when the cost is 0)", (c, a) -> {
                    MethodNode m = a.method("getProperties");
                    AbstractInsnNode[] r = one(m, call("getFuelPerDamage"), op(Opcodes.ISTORE), op(Opcodes.ILOAD), op(Opcodes.IFLE));
                    if (r == null) return false;
                    AbstractInsnNode zero = next(((JumpInsnNode) r[3]).label);
                    if (zero == null || zero.getOpcode() != Opcodes.ICONST_0 || next(zero) == null || next(zero).getOpcode() != Opcodes.ISTORE) return false;
                    replace(m, zero, cst(Integer.MAX_VALUE));
                    return true;
                }),
                PortFix.of(P + "handler/EntityInteractHandler", "Putting a jetpack on a zombie or skeleton drops only the chest piece it replaces (it dropped copies of all its gear, which it kept)", (c, a) -> {
                    MethodNode m = a.method("onEntityInteract");
                    AbstractInsnNode[] r = one(m, i -> i instanceof MethodInsnNode mi && mi.name.equals("dropEquipment") && mi.desc.equals("(ZI)V"));
                    if (r == null) return false;
                    MethodInsnNode drop = (MethodInsnNode) r[0];
                    replace(m, drop, hook(HOOKS, "dropReplacedChest", "(L" + drop.owner + ";ZI)V"));
                    return true;
                }),
                PortFix.of(P + "handler/SyncHandler", "Only mobs fly a worn jetpack on their own (every non-player did: an armor stand wearing a running jetpack sprayed exhaust forever)", (c, a) -> {
                    String[] names = {"isFlyKeyDown", "isForwardKeyDown"};
                    AbstractInsnNode[][] hits = new AbstractInsnNode[names.length][];
                    MethodNode[] ms = new MethodNode[names.length];
                    for (int k = 0; k < names.length; k++) {
                        ms[k] = a.method(names[k]);
                        hits[k] = one(ms[k], load(Opcodes.ALOAD, 0), type(Opcodes.INSTANCEOF, "/entity/player/EntityPlayer"), op(Opcodes.IFEQ));
                        if (hits[k] == null) return false;
                    }
                    for (int k = 0; k < names.length; k++) replace(ms[k], hits[k][1], hook(HOOKS, "notMob", "(Ljava/lang/Object;)Z"));
                    return true;
                }),
                PortFix.of(P + "item/meta/Jetpack", "Emergency hover catches a fall into the void below the world's floor (it fired below y -5, inside the 1.21 caves)", (c, a) -> {
                    MethodNode m = a.method("flyUser");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "posY"), ldc(-5.0), op(Opcodes.DCMPG));
                    if (r == null || m == null || !m.desc.startsWith("(" + a.mcDesc("net/minecraft/entity/EntityLivingBase"))) return false;
                    replace(m, r[1], aload(1), hook(HOOKS, "voidY", "(Ljava/lang/Object;)D"));
                    return true;
                }),
                PortFix.of(P + "handler/LivingTickHandler", "Mobs flying a jetpack are hurt only 10 blocks above the world's build top (it was the 1.7.10 height 256 + 10, inside a 1.21 world)", (c, a) -> {
                    MethodNode m = a.method("mobUseJetpack");
                    AbstractInsnNode[] r = one(m, call("getActualHeight"));
                    if (r == null) return false;
                    MethodInsnNode h = (MethodInsnNode) r[0];
                    if (!h.desc.equals("()I")) return false;
                    replace(m, h, hook(HOOKS, "buildTop", "(L" + h.owner + ";)I"));
                    return true;
                }),
                PortFix.of(P + "client/handler/KeyHandler", "Held jetpack keys are sent again after a respawn or dimension change (they were sent only on change, so a held key was lost)", (c, a) -> {
                    MethodNode m = a.method("tickStart");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "lastFlyState"), op(Opcodes.IF_ICMPNE));
                    List<AbstractInsnNode[]> player = find(m, field(Opcodes.GETSTATIC, "mc"), field(Opcodes.GETFIELD, "thePlayer"));
                    if (r == null || player.isEmpty()) return false;
                    FieldInsnNode mc = (FieldInsnNode) player.get(0)[0];
                    FieldInsnNode the = (FieldInsnNode) player.get(0)[1];
                    after(m, r[1], new FieldInsnNode(Opcodes.GETSTATIC, mc.owner, mc.name, mc.desc), new FieldInsnNode(Opcodes.GETFIELD, the.owner, the.name, the.desc),
                            new VarInsnNode(Opcodes.ILOAD, ((VarInsnNode) r[0]).var), hook(HOOKS, "lastFlyState", "(ZLjava/lang/Object;Z)Z"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "item/meta/PackBase", "A Flux Pack or JetPlate charger also charges the item in the offhand (it charged the held item and armor, the slots 1.7.10 had)", (c, a) -> {
                    MethodNode m = a.method("chargeInventory");
                    String living = a.mcDesc("net/minecraft/entity/EntityLivingBase");
                    String stack = a.mcDesc("net/minecraft/item/ItemStack");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ILOAD), op(Opcodes.ICONST_4), op(Opcodes.IF_ICMPGT), load(Opcodes.ALOAD, 1), op(Opcodes.ILOAD),
                            call("getEquipmentInSlot", "(I)" + stack));
                    if (r == null || !m.desc.startsWith("(" + living) || ((VarInsnNode) r[0]).var != ((VarInsnNode) r[4]).var) return false;
                    replace(m, r[1], insn(Opcodes.ICONST_5));
                    replace(m, r[5], hook(HOOKS, "chargeSlot", "(" + living + "I)" + stack));
                    return true;
                }));
    }
}
