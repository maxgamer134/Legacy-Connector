package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.synth.CtorChooser;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Bridge methods of a forward version (1.6.4 on the 1.7.10 shim), like the ones javac generates for covariant overrides: a mod block that
 * overrides {@code breakBlock(World, x, y, z, int id, int meta)} overrides nothing in the 1.7.10 shim, which calls
 * {@code breakBlock(World, x, y, z, Block, int)}. For each such method the mod declares, the class gets the 1.7.10-shaped method, which converts
 * the arguments (a Block or Item to its numeric id through the version's facade, a differing reference type by a cast) and calls the mod's method;
 * the result is converted back. Calls of the old method on shim types, including {@code super.} calls of an override, are rewritten to the new one,
 * so the shim's own implementation and the mod's other classes stay consistent.
 *
 * <p>Table: {@code legacyconnector/forward/<id>/bridge-methods.tsv} (see the file's header). Runs after relocation, before {@link ForwardCalls}.</p>
 */
public final class BridgeMethods {
    /** One row of the table, relocated: {@code owner} is the shim class (or interface) the new method belongs to. */
    record Rule(String owner, String oldName, String oldDesc, String newName, String newDesc, int[] from, boolean declarationsOnly, boolean superOnly, int[] guard) {
        /** The new parameter indexes {player, hand} of a hand guard (1.8.9 methods run for the main hand only), or null. */
        /** The new parameter index each old parameter takes its value from (the table's optional sixth column, e.g. {@code 0,2}); positional when absent. */
        int source(int oldIndex) {
            return from == null ? oldIndex : from[oldIndex];
        }

        /** The old parameter fed by new parameter {@code newIndex}, or -1 when the old method has none (the call passes a default). */
        int target(int newIndex, int oldCount) {
            for (int i = 0; i < oldCount; i++) if (source(i) == newIndex) return i;
            return -1;
        }
    }

    /** Sixth column of a rule that only gives a mod's implementation its 1.7.10 shape: calls of the old method already have their own redirect. */
    private static final String DECLARATIONS_ONLY = "declarations";
    /** Seventh column of a rule for the mod's implementation and its {@code super} call: other calls have their own redirect, which keeps the arguments the new method lacks. */
    private static final String SUPER_ONLY = "super";
    private static final String HELPERS147 = "org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects147";

    private static final Map<LegacyVersion, List<String[]>> RAW = new EnumMap<>(LegacyVersion.class);

    private BridgeMethods() {}

    /** @return the number of bridge methods added plus call sites rewritten in {@code node} */
    public static int apply(ClassNode node, Hierarchy h, LegacyVersion version) {
        if (version.forward() == null) return 0;
        List<Rule> rules = rules(version, h);
        if (rules.isEmpty()) return 0;
        Map<String, List<Rule>> byOld = new java.util.HashMap<>();
        for (Rule r : rules) if (!r.declarationsOnly()) byOld.computeIfAbsent(r.oldName() + r.oldDesc(), k -> new ArrayList<>()).add(r);

        int n = lambdas(node, rules, h);
        for (MethodNode method : List.copyOf(node.methods)) {
            if (method.instructions == null || method.instructions.size() == 0) continue;
            SpillSlots spill = new SpillSlots(method);
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode m) || m.owner.startsWith("[")) continue;
                List<Rule> candidates = byOld.get(m.name + m.desc);
                if (candidates == null) continue;
                for (Rule rule : candidates) {
                    if (rule.superOnly() && m.getOpcode() != Opcodes.INVOKESPECIAL || !callApplies(m, rule, h)) continue;
                    spill.next();
                    AbstractInsnNode last = rewriteCall(method, m, rule, h);
                    if (last != null) {
                        insn = last;
                        n++;
                        break;
                    }
                }
            }
            spill.close();
        }

        if ((node.access & Opcodes.ACC_INTERFACE) == 0) {
            for (Rule rule : rules) {
                MethodNode old = declared(node, rule.oldName(), rule.oldDesc());
                if (old == null || (old.access & Opcodes.ACC_STATIC) != 0) continue;
                if (declared(node, rule.newName(), rule.newDesc()) != null) continue;
                if (!h.isSubclassOf(node.name, rule.owner())) continue;
                MethodNode bridge = bridge(node, old, rule, h);
                if (bridge == null) continue;
                node.methods.add(bridge);
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ lambdas

    /** A lambda or method reference that implements the old shape of an interface method: the object made for it only has the old method, the shim calls the new one. */
    private static int lambdas(ClassNode node, List<Rule> rules, Hierarchy h) {
        int n = 0;
        for (MethodNode method : List.copyOf(node.methods)) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof InvokeDynamicInsnNode d) || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || !d.bsm.getName().equals("metafactory")) continue;
                Type itf = Type.getReturnType(d.desc);
                for (Rule rule : rules) {
                    if (rule.guard() != null || !d.name.equals(rule.oldName()) || !((Type) d.bsmArgs[0]).getDescriptor().equals(rule.oldDesc())
                            || !h.isSubclassOf(itf.getInternalName(), rule.owner())) continue;
                    MethodNode shaped = lambdaBridge(node, d, rule, h);
                    if (shaped == null) continue;
                    node.methods.add(shaped);
                    Type now = Type.getMethodType(rule.newDesc());
                    d.name = rule.newName();
                    d.bsmArgs = new Object[] {now, new Handle(Opcodes.H_INVOKESTATIC, node.name, shaped.name, shaped.desc, (node.access & Opcodes.ACC_INTERFACE) != 0), now};
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /** {@code static <new result> (captured..., new arguments)}: converts the arguments, calls the lambda's own body, converts the result; null when that is not possible. */
    private static MethodNode lambdaBridge(ClassNode node, InvokeDynamicInsnNode d, Rule rule, Hierarchy h) {
        Handle body = (Handle) d.bsmArgs[1];
        int opcode = switch (body.getTag()) {
            case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
            case Opcodes.H_INVOKEVIRTUAL -> Opcodes.INVOKEVIRTUAL;
            case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
            case Opcodes.H_INVOKESPECIAL -> Opcodes.INVOKESPECIAL;
            default -> -1;
        };
        if (opcode < 0) return null;
        List<Type> takes = new ArrayList<>();
        if (opcode != Opcodes.INVOKESTATIC) takes.add(Type.getObjectType(body.getOwner()));
        takes.addAll(List.of(Type.getArgumentTypes(body.getDesc())));
        Type[] captured = Type.getArgumentTypes(d.desc), oldArgs = Type.getArgumentTypes(rule.oldDesc()), newArgs = Type.getArgumentTypes(rule.newDesc());
        if (rule.from() == null && oldArgs.length != newArgs.length || takes.size() != captured.length + oldArgs.length) return null;
        InsnList il = new InsnList();
        List<Type> params = new ArrayList<>(List.of(captured));
        params.addAll(List.of(newArgs));
        int[] slots = new int[params.size()];
        int slot = 0, stack = 2;
        for (int i = 0; i < slots.length; i++) {
            slots[i] = slot;
            slot += params.get(i).getSize();
        }
        for (int i = 0; i < takes.size(); i++) {
            int from = i < captured.length ? i : rule.source(i - captured.length);
            if (i >= captured.length) {
                if (from < 0 || from >= newArgs.length) return null; // a value the bridge of a method makes from the object itself
                from += captured.length;
            }
            Type given = params.get(from);
            il.add(new VarInsnNode(given.getOpcode(Opcodes.ILOAD), slots[from]));
            if (i >= captured.length) {
                Type old = oldArgs[i - captured.length];
                if (!convert(il, given, old, rule, h)) return null;
                given = old;
            }
            // the lambda's own type, which can be narrower than the interface's (a callback for the entries of one registry): the old call cast it so as well
            if (!given.equals(takes.get(i))) {
                if (given.getSort() < Type.ARRAY || takes.get(i).getSort() < Type.ARRAY) return null;
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, takes.get(i).getInternalName()));
            }
            stack += 2;
        }
        il.add(new MethodInsnNode(opcode, body.getOwner(), body.getName(), body.getDesc(), body.isInterface()));
        Type gives = Type.getReturnType(body.getDesc()), oldRet = Type.getReturnType(rule.oldDesc()), newRet = Type.getReturnType(rule.newDesc());
        if (!gives.equals(oldRet)) return null;
        if (oldRet.getSort() == Type.VOID ? newRet.getSort() != Type.VOID : newRet.getSort() == Type.VOID || !convert(il, oldRet, newRet, rule, h)) return null;
        il.add(new InsnNode(newRet.getOpcode(Opcodes.IRETURN)));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "mcc$shaped$" + node.methods.size(),
                Type.getMethodDescriptor(newRet, params.toArray(new Type[0])), null, null);
        m.instructions = il;
        m.maxLocals = slot;
        m.maxStack = stack;
        return m;
    }

    // ------------------------------------------------------------------ bridge

    private static MethodNode bridge(ClassNode node, MethodNode old, Rule rule, Hierarchy h) {
        Type[] oldArgs = Type.getArgumentTypes(rule.oldDesc());
        Type[] newArgs = Type.getArgumentTypes(rule.newDesc());
        InsnList il = new InsnList();
        int[] slots = new int[newArgs.length];
        int slot = 1;
        for (int i = 0; i < newArgs.length; i++) {
            slots[i] = slot;
            slot += newArgs[i].getSize();
        }
        if (rule.guard() != null && !addHandGuard(node, il, rule, newArgs, slots, h)) return null;
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int stack = 4;
        for (int i = 0; i < oldArgs.length; i++) {
            int src = rule.source(i);
            if (src == THIS) {
                il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                stack += 2;
                continue;
            }
            if (src <= HELD_BASE) {
                // 1.10's hooks were handed the held stack, 1.11's read it themselves: the stack in the player's hand (null when empty, the mod's convention)
                int enc = HELD_BASE - src;
                int player = enc / 64, hand = enc % 64;
                il.add(new VarInsnNode(Opcodes.ALOAD, slots[player]));
                il.add(new VarInsnNode(Opcodes.ALOAD, slots[hand]));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS_1102, "heldItem", "(L" + newArgs[player].getInternalName() + ";L" + newArgs[hand].getInternalName() + ";)L"
                        + oldArgs[i].getInternalName() + ";", false));
                stack += 3;
                continue;
            }
            if (src == BLOCK_ITEM || src == PLAYER) {
                // helpers take and return Object so the table needs no shim types
                if (src == BLOCK_ITEM) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, src == BLOCK_ITEM ? "itemOfBlock" : "clientPlayer",
                        src == BLOCK_ITEM ? "(Ljava/lang/Object;)Ljava/lang/Object;" : "()Ljava/lang/Object;", false));
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, oldArgs[i].getInternalName()));
                stack += 2;
                continue;
            }
            if (src == PLACED) {
                il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "placedStack", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, oldArgs[i].getInternalName()));
                stack += 2;
                continue;
            }
            if (src == NONE) {
                // a parameter the new method no longer has (1.11's partial ticks of getBrightness): the default value
                il.add(new InsnNode(CtorChooser.defaultConst(oldArgs[i])));
                stack += oldArgs[i].getSize();
                continue;
            }
            if (src == LABEL_SCALE) {
                il.add(new org.objectweb.asm.tree.LdcInsnNode(0.02666667F)); // what RendererLivingEntity.renderName of 1.8.9 passes
                stack++;
                continue;
            }
            if (src == VEC) {   // up to 1.6.4 a place was a Vec3 where 1.7.10 passes its three numbers
                String vec = h.relocate(VEC3);
                for (int k = 0; k < 3; k++) il.add(new VarInsnNode(Opcodes.DLOAD, slots[k]));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, vec, "createVectorHelper", "(DDD)L" + vec + ";", false));
                stack += 6;
                continue;
            }
            if (src < 0 || src >= newArgs.length) return null;
            il.add(new VarInsnNode(newArgs[src].getOpcode(Opcodes.ILOAD), slots[src]));
            if (!convert(il, newArgs[src], oldArgs[i], rule, h)) return null;
            stack += Math.max(newArgs[src].getSize(), oldArgs[i].getSize()) + 1;
        }
        boolean priv = (old.access & Opcodes.ACC_PRIVATE) != 0;
        il.add(new MethodInsnNode(priv ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL, node.name, rule.oldName(), rule.oldDesc(), false));
        Type oldRet = Type.getReturnType(rule.oldDesc());
        Type newRet = Type.getReturnType(rule.newDesc());
        if (newRet.getSort() == Type.VOID && oldRet.getSort() == Type.OBJECT && oldRet.getInternalName().equals("java/util/List") && newArgs.length > 0
                && newArgs[0].getSort() == Type.OBJECT && newArgs[0].getInternalName().equals(h.relocate("net/minecraft/util/NonNullList"))) {
            // 1.11 Block.getDrops returned the list, 1.12's hook fills the one it is given (its first parameter)
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
            il.add(new InsnNode(Opcodes.SWAP));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, newArgs[0].getInternalName(), "addAll", "(Ljava/util/Collection;)Z", false));
            il.add(new InsnNode(Opcodes.POP));
        } else if (newRet.getSort() == Type.VOID) {
            if (oldRet.getSize() > 0) il.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        } else if (oldRet.getSort() == Type.VOID && newRet.getSort() == Type.OBJECT && newArgs.length > 0 && newArgs[0].equals(newRet)
                && newRet.getInternalName().equals(h.relocate("net/minecraft/nbt/NBTTagCompound"))) {
            // 1.8 TileEntity.writeToNBT(tag) filled the tag and returned nothing, 1.9 returns it
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
        } else if (rule.guard() != null && oldRet.getSort() == Type.OBJECT && newRet.getSort() == Type.OBJECT
                && oldRet.getInternalName().equals(h.relocate("net/minecraft/item/ItemStack")) && newRet.getInternalName().equals(h.relocate("net/minecraft/util/ActionResult"))) {
            // 1.8 Item.onItemRightClick answered the stack that replaces the held one
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[rule.guard()[0]]));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[rule.guard()[1]]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "rightClickResult", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, newRet.getInternalName()));
            stack += 3;
        } else if (oldRet.getSort() == Type.VOID) {
            // an old void hook the engine now asks a result of (1.4.7 onBlockEventReceived/receiveClientEvent): "handled", true for a boolean, else the default
            int same = -1;
            for (int k = 0; k < newArgs.length && newRet.getSort() == Type.OBJECT; k++) if (newArgs[k].equals(newRet)) same = k;
            if (same >= 0) il.add(new VarInsnNode(Opcodes.ALOAD, slots[same])); // 1.10 Slot.onPickupFromSlot was void, 1.11's onTake answers the stack it was given
            else il.add(new InsnNode(newRet.getSort() == Type.BOOLEAN ? Opcodes.ICONST_1 : CtorChooser.defaultConst(newRet)));
        } else if (oldRet.getSort() == Type.INT && newRet.getSort() == Type.OBJECT && newRet.getInternalName().equals(h.relocate("net/minecraft/util/IIcon"))) {
            // 1.4.7's sprite sheet index -> the sprite of that index in the owner's sheet (the owner, this, is the block or item)
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new InsnNode(Opcodes.SWAP));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_6_4/bridge/SpriteSheets147", "mcc$icon",
                    "(Ljava/lang/Object;I)L" + newRet.getInternalName() + ";", false));
        } else if (!convert(il, oldRet, newRet, rule, h)) {
            return null;
        }
        il.add(new InsnNode(newRet.getOpcode(Opcodes.IRETURN)));
        MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, rule.newName(), rule.newDesc(), null, null);
        b.instructions = il;
        b.maxLocals = slot;
        b.maxStack = Math.max(stack, 2) + Math.max(newRet.getSize(), 1);
        return b;
    }

    /** Returns early for the off hand: {@code if (hand != MAIN_HAND) return <pass>} (1.8.9 had one hand, the mod's method must run once). */
    private static boolean addHandGuard(ClassNode node, InsnList il, Rule rule, Type[] newArgs, int[] slots, Hierarchy h) {
        int pi = rule.guard()[0], hi = rule.guard()[1];
        if (pi == TYPE_GUARD || pi == SLOT_GUARD) return addSuperGuard(node, il, rule, newArgs, slots, h);
        if (pi == -1) {
            // creative tab guard: {@code if (!this.isInCreativeTab(tab)) return;}, as 1.12 mods write it themselves
            if (hi >= newArgs.length || Type.getReturnType(rule.newDesc()).getSort() != Type.VOID) return false;
            LabelNode listed = new LabelNode();
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[hi]));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "isInCreativeTab", "(" + newArgs[hi].getDescriptor() + ")Z", false));
            il.add(new JumpInsnNode(Opcodes.IFNE, listed));
            il.add(new InsnNode(Opcodes.RETURN));
            il.add(listed);
            if ((node.version & 0xFFFF) >= Opcodes.V1_6) il.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            return true;
        }
        if (pi >= newArgs.length || hi >= newArgs.length) return false;
        String hand = h.relocate("net/minecraft/util/EnumHand");
        Type ret = Type.getReturnType(rule.newDesc());
        LabelNode main = new LabelNode();
        il.add(new VarInsnNode(Opcodes.ALOAD, slots[hi]));
        il.add(new FieldInsnNode(Opcodes.GETSTATIC, hand, "MAIN_HAND", "L" + hand + ";"));
        il.add(new JumpInsnNode(Opcodes.IF_ACMPEQ, main));
        if (ret.getSort() == Type.BOOLEAN) {
            il.add(new InsnNode(Opcodes.ICONST_0));
        } else if (ret.getSort() == Type.OBJECT) {
            int kind = ret.getInternalName().equals(h.relocate("net/minecraft/util/ActionResult")) ? 0 : ret.getInternalName().equals(h.relocate("net/minecraft/util/EnumActionResult")) ? 1 : -1;
            if (kind < 0) return false;
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[pi]));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[hi]));
            il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, kind));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "handPass", "(Ljava/lang/Object;Ljava/lang/Object;I)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        } else {
            return false;
        }
        il.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        il.add(main);
        // the class writer does not compute frames: the branch target keeps the entry locals and an empty stack
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) il.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        return true;
    }

    /**
     * "I,n": {@code if (!(argN instanceof OldType)) return super.new(...)} (the newer hook is asked with more than the old one took, e.g. any living
     * entity where the old took the player). "S,n": the same unless the item of {@code this} counts in the slot argN (1.8 modifiers had no slot).
     */
    private static boolean addSuperGuard(ClassNode node, InsnList il, Rule rule, Type[] newArgs, int[] slots, Hierarchy h) {
        int at = rule.guard()[1];
        if (at >= newArgs.length) return false;
        LabelNode own = new LabelNode();
        if (rule.guard()[0] == TYPE_GUARD) {
            Type[] oldArgs = Type.getArgumentTypes(rule.oldDesc());
            int old = rule.target(at, oldArgs.length);
            if (old < 0) return false;
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[at]));
            il.add(new TypeInsnNode(Opcodes.INSTANCEOF, oldArgs[old].getInternalName()));
        } else {
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[at]));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "modifiersApply", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
        }
        il.add(new JumpInsnNode(Opcodes.IFNE, own));
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 0; i < newArgs.length; i++) il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
        il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, rule.newName(), rule.newDesc(), false));
        il.add(new InsnNode(Type.getReturnType(rule.newDesc()).getOpcode(Opcodes.IRETURN)));
        il.add(own);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) il.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        return true;
    }

    /**
     * The 1.8 values 1.9 gave a type of their own: the {@code Redirects189} helper that converts one into the other, or null. An armour slot number
     * counts from the feet (1 to 4), but {@code isValidArmor} was asked for the armour type, which counts from the head (0 to 3).
     */
    private static String valueHelper(Type from, Type to, Rule rule, Hierarchy h) {
        String a = valueKind(from, h), b = valueKind(to, h);
        if (a == null || b == null) return null;
        boolean armorType = rule.oldName().equals("isValidArmor");
        return switch (a + " " + b) {
            case "int click" -> "clickType";
            case "int slot" -> armorType ? "slotOfArmorType" : "slotOfIndex";
            case "slot int" -> armorType ? "armorTypeOf" : "slotIndexOf";
            case "int push" -> "pushReaction";
            case "push int" -> "mobilityFlag";
            case "sound string" -> "soundName";
            case "string sound" -> "soundOf";
            case "uuid string" -> "ownerName";
            case "string uuid" -> "ownerUuid";
            default -> null;
        };
    }

    private static String valueKind(Type t, Hierarchy h) {
        if (t.getSort() == Type.INT) return "int";
        if (t.getSort() != Type.OBJECT) return null;
        String name = t.getInternalName();
        if (name.equals("java/lang/String")) return "string";
        if (name.equals("java/util/UUID")) return "uuid";
        if (name.equals(h.relocate("net/minecraft/util/SoundEvent"))) return "sound";
        if (name.equals(h.relocate("net/minecraft/inventory/ClickType"))) return "click";
        if (name.equals(h.relocate("net/minecraft/inventory/EntityEquipmentSlot"))) return "slot";
        return name.equals(h.relocate("net/minecraft/block/material/EnumPushReaction")) ? "push" : null;
    }

    private static boolean convert(InsnList il, Type from, Type to, Rule rule, Hierarchy h) {
        if (rule.oldName().equals("getBackgroundIconTexture")) {   // 1.5.2 slots named the sheet of their background icon by its path
            boolean path = to.getInternalName().equals("java/lang/String");
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS147, path ? "sheetPath" : "sheetLocation", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (rule.oldName().equals("getBlockId") && from.getSort() == Type.INT && to.getSort() == Type.OBJECT) { // number 0 was air, and 1.7.10's getBlock never answers null
            if (!convert(il, from, to, h)) return false;
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS147, "blockOrAir", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        String helper = valueHelper(from, to, rule, h);
        if (helper == null) return convert(il, from, to, h);
        // helpers take and return Object so the desc needs no shim types
        String in = from.getSort() == Type.INT ? "I" : "Ljava/lang/Object;", out = to.getSort() == Type.INT ? "I" : "Ljava/lang/Object;";
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, helper, "(" + in + ")" + out, false));
        if (to.getSort() != Type.INT) il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
        return true;
    }

    /**
     * Converts the value on top of the stack from type {@code from} to {@code to}; false when this is not possible (no facade).
     * Block/Item to int is the id of the object, int to Block/Item the object of the id, reference types are cast when they differ.
     */
    private static boolean convert(InsnList il, Type from, Type to, Hierarchy h) {
        if (from.equals(to)) return true;
        String chat = chatHelper(from, to, h);
        if (chat != null) {
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS164, chat, "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && to.getInternalName().equals("java/util/Map")
                && from.getInternalName().equals(h.relocate("net/minecraftforge/registries/IForgeRegistryInternal"))) {   // 1.10's registry callback was handed the slave maps, 1.12's the registry that keeps them
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "slaveMaps", "(Ljava/lang/Object;)Ljava/util/Map;", false));
            return true;
        }
        if (isGuavaPair(from, to)) {   // Forge's model API took Guava's Optional and Function up to 1.11, java.util's since 1.12
            boolean toGuava = to.getInternalName().startsWith(GUAVA);
            boolean optional = to.getInternalName().endsWith("Optional");
            if (!optional && !toGuava) return true;   // Guava's Function is a java.util.function.Function
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, optional ? toGuava ? "guavaOptional" : "javaOptional" : "guavaFunction", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/item/Item"))
                && to.getInternalName().equals(h.relocate("net/minecraft/item/ItemStack"))) {   // 1.11 CreativeTabs.getTabIconItem answered the Item
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "stackOf", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/item/ItemStack"))
                && to.getInternalName().equals(h.relocate("net/minecraft/item/Item"))) {   // 1.8 Block.getItem answered the Item
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, from.getInternalName(), "getItem", "()" + to.getDescriptor(), false));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/block/state/IBlockState"))
                && to.getInternalName().equals(h.relocate("net/minecraft/block/Block"))) {   // 1.8 item hooks took the block
            il.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, from.getInternalName(), "getBlock", "()" + to.getDescriptor(), true));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.BOOLEAN && from.getInternalName().equals(h.relocate("net/minecraft/client/util/ITooltipFlag"))) {   // 1.11 "advanced" flag
            il.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, from.getInternalName(), "isAdvanced", "()Z", true));
            return true;
        }
        if (from.getSort() == Type.BOOLEAN && to.getSort() == Type.OBJECT && to.getInternalName().equals(h.relocate("net/minecraft/util/EnumActionResult"))) {   // 1.8 item use: handled or not
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "actionResult", "(Z)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.BOOLEAN && from.getInternalName().equals(h.relocate("net/minecraft/util/EnumActionResult"))) {   // ... and back, for a super call
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "used", "(Ljava/lang/Object;)Z", false));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/util/ActionResult"))
                && to.getInternalName().equals(h.relocate("net/minecraft/item/ItemStack"))) {   // 1.8 Item.onItemRightClick answered the stack
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "resultStack", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.INT && from.getInternalName().equals(h.relocate("net/minecraft/inventory/ClickType"))) {   // 1.8 slotClick mode: the same order
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, from.getInternalName(), "ordinal", "()I", false));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.ARRAY && from.getInternalName().equals("java/util/List")
                && to.getInternalName().equals("[L" + h.relocate("net/minecraft/item/ItemStack") + ";")) {   // up to 1.10 a container's whole content was an array (null for an empty slot)
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS194, "listToStacks", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.ARRAY && to.getSort() == Type.OBJECT && from.getInternalName().startsWith("[L" + h.relocate("net/minecraft/item/ItemStack") + ";")
                && to.getInternalName().equals(h.relocate("net/minecraft/util/NonNullList"))) {   // 1.9/1.10 IRecipe.getRemainingItems answered an array (null for an empty slot)
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS194, "remainingToList", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        if (from.getSort() == Type.INT && to.getSort() == Type.FLOAT) {   // 1.5.2 health and damage were ints
            il.add(new InsnNode(Opcodes.I2F));
            return true;
        }
        if (from.getSort() == Type.FLOAT && to.getSort() == Type.INT) {
            il.add(new InsnNode(Opcodes.F2I));
            return true;
        }
        if (from.getSort() == Type.FLOAT && to.getSort() == Type.DOUBLE) {   // 1.5.2 speeds were floats, 1.6.4 made them doubles
            il.add(new InsnNode(Opcodes.F2D));
            return true;
        }
        if (from.getSort() == Type.DOUBLE && to.getSort() == Type.FLOAT) {
            il.add(new InsnNode(Opcodes.D2F));
            return true;
        }
        if (from.getSort() == Type.BOOLEAN && to.getSort() == Type.INT) {   // 1.4.7's isProviding...Power returned a boolean: full strength
            il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, 15));
            il.add(new InsnNode(Opcodes.IMUL));
            return true;
        }
        if (from.getSort() == Type.INT && to.getSort() == Type.BOOLEAN) {   // (x | -x) >>> 31: whether x is not 0
            il.add(new InsnNode(Opcodes.DUP));
            il.add(new InsnNode(Opcodes.INEG));
            il.add(new InsnNode(Opcodes.IOR));
            il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, 31));
            il.add(new InsnNode(Opcodes.IUSHR));
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.INT) {
            MethodInsnNode id = idOf(h, from.getInternalName());
            if (id == null) return false;
            il.add(id);
            return true;
        }
        if (from.getSort() == Type.INT && to.getSort() == Type.OBJECT) {
            MethodInsnNode obj = fromId(h, to.getInternalName());
            if (obj == null) return false;
            il.add(obj);
            return true;
        }
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/world/IBlockAccess"))
                && to.getInternalName().equals(h.relocate("net/minecraft/world/World"))) {
            // a block query that took the World then and any block view since (getLightOpacity, isBlockReplaceable, getPlantID, 1.8's collision
            // box): the light engine, chunk meshing and path finding ask with a view that is no World, which a cast refused
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, to.getInternalName().startsWith("legacyconnector/v1_12_2/") ? ACCESS_WORLD_1122 : ACCESS_WORLD_1710,
                    "of", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        // a vanilla generator is no IChunkProvider here; 1.8 code only calls it, and those calls dispatch (Worldgen189): no cast, the JVM accepts any object as an interface
        if (from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/world/gen/IChunkGenerator"))
                && to.getInternalName().equals(h.relocate("net/minecraft/world/chunk/IChunkProvider"))) return true;
        if ((from.getSort() == Type.OBJECT || from.getSort() == Type.ARRAY) && (to.getSort() == Type.OBJECT || to.getSort() == Type.ARRAY)) {
            if (!to.getInternalName().equals("java/lang/Object")) il.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
            return true;
        }
        return false;
    }

    /** The {@code Redirects164} helper between 1.7.10's chat component and what stood in its place before (1.6.4's ChatMessageComponent, a text up to 1.5.2), or null. */
    private static String chatHelper(Type from, Type to, Hierarchy h) {
        if (from.getSort() != Type.OBJECT || to.getSort() != Type.OBJECT) return null;
        String chat = h.relocate("net/minecraft/util/IChatComponent");
        if (!chat.startsWith("legacyconnector/v1_7_10/")) return null;
        String other = from.getInternalName().equals(chat) ? to.getInternalName() : to.getInternalName().equals(chat) ? from.getInternalName() : null;
        if (other == null) return null;
        boolean toNew = to.getInternalName().equals(chat);
        if (other.equals("java/lang/String")) return toNew ? "textToChat" : "chatToText";
        return other.equals(h.relocate("net/minecraft/util/ChatMessageComponent")) ? toNew ? "messageToChat" : "chatToMessage" : null;
    }

    private static final String HELPERS164 = "org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects164";
    private static final String VEC3 = "net/minecraft/util/Vec3";
    private static final String ACCESS_WORLD_1710 = "org/kylebeep/legacyconnector/v1_7_10/bridge/AccessWorld";
    private static final String ACCESS_WORLD_1122 = "org/kylebeep/legacyconnector/v1_12_2/bridge/AccessWorld1122";
    private static final String GUAVA = "com/google/common/base/";
    private static final Map<String, String> GUAVA_TYPES = Map.of(GUAVA + "Optional", "java/util/Optional", GUAVA + "Function", "java/util/function/Function");

    /** Whether the two types are Guava's and java.util's form of the same thing, in either order. */
    private static boolean isGuavaPair(Type a, Type b) {
        if (a.getSort() != Type.OBJECT || b.getSort() != Type.OBJECT) return false;
        return b.getInternalName().equals(GUAVA_TYPES.get(a.getInternalName())) || a.getInternalName().equals(GUAVA_TYPES.get(b.getInternalName()));
    }

    /** Forge named a side by its number up to 1.2.5, by a ForgeDirection since. */
    private static boolean isDirection(Hierarchy h, String cls) {
        return cls.equals(h.relocate("net/minecraftforge/common/util/ForgeDirection"));
    }

    private static MethodInsnNode idOf(Hierarchy h, String cls) {
        if (isDirection(h, cls)) return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, cls, "ordinal", "()I", false);
        String blockCls = h.relocate("net/minecraft/block/Block");
        String itemCls = h.relocate("net/minecraft/item/Item");
        String name = cls.equals(blockCls) ? "mcc$get$blockID" : cls.equals(itemCls) ? "mcc$get$itemID" : null;
        if (name == null) return null;
        String facade = h.facadeOf(cls);
        String desc = "(L" + cls + ";)I";
        if (facade == null || !h.find(facade).hasMethod(name, desc)) return null;
        return new MethodInsnNode(Opcodes.INVOKESTATIC, facade, name, desc, false);
    }

    private static MethodInsnNode fromId(Hierarchy h, String cls) {
        if (isDirection(h, cls)) return new MethodInsnNode(Opcodes.INVOKESTATIC, cls, "getOrientation", "(I)L" + cls + ";", false);
        String blockCls = h.relocate("net/minecraft/block/Block");
        String itemCls = h.relocate("net/minecraft/item/Item");
        if (!cls.equals(blockCls) && !cls.equals(itemCls)) return null;
        String facade = h.facadeOf(cls);
        String desc = "(I)L" + cls + ";";
        if (facade == null || !h.find(facade).hasMethod("mcc$fromId", desc)) return null;
        return new MethodInsnNode(Opcodes.INVOKESTATIC, facade, "mcc$fromId", desc, false);
    }

    private static MethodNode declared(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    /** Whether a mod class below {@code owner} that declares the old method gets a bridge for it: a call of the new method then reaches that override. */
    static boolean carries(String owner, String name, String desc, Hierarchy h, LegacyVersion version) {
        for (Rule r : rules(version, h)) {
            if (r.oldName().equals(name) && r.oldDesc().equals(desc) && h.isSubclassOf(owner, r.owner())) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ call sites

    /** The call's receiver type is a shim type (or a mod class inheriting the shim's method) below the rule's owner, and no mod class declares the old method on the way. */
    private static boolean callApplies(MethodInsnNode m, Rule rule, Hierarchy h) {
        Set<String> seen = new HashSet<>();
        String c = m.owner;
        while (c != null && seen.add(c)) {
            ClassInfo ci = h.find(c);
            if (ci == null) break;
            if (!h.isShim(c) && ci.hasMethod(m.name, m.desc)) return false; // the mod's own method: it keeps the 1.6.4 signature
            c = ci.superName;
        }
        return h.isSubclassOf(m.owner, rule.owner());
    }

    private static AbstractInsnNode rewriteCall(MethodNode method, MethodInsnNode m, Rule rule, Hierarchy h) {
        Type[] oldArgs = Type.getArgumentTypes(m.desc);
        Type[] newArgs = Type.getArgumentTypes(rule.newDesc());
        // fewer new parameters only with an explicit mapping (the old ones mapped to none are dropped)
        if (newArgs.length < oldArgs.length && rule.from() == null) return null;
        Type oldRet = Type.getReturnType(m.desc);
        Type newRet = Type.getReturnType(rule.newDesc());

        boolean needsConversion = newArgs.length != oldArgs.length || rule.from() != null;
        for (int i = 0; i < Math.min(oldArgs.length, newArgs.length); i++) {
            needsConversion |= oldArgs[i].getSort() == Type.INT && (newArgs[i].getSort() == Type.OBJECT || newArgs[i].getSort() == Type.FLOAT);
            needsConversion |= oldArgs[i].getSort() == Type.FLOAT && newArgs[i].getSort() == Type.DOUBLE;
            needsConversion |= blockToState(oldArgs[i], newArgs[i], h);
            needsConversion |= isGuavaPair(oldArgs[i], newArgs[i]);
            needsConversion |= valueHelper(oldArgs[i], newArgs[i], rule, h) != null;
            needsConversion |= narrows(oldArgs[i], newArgs[i], h);
            needsConversion |= chatHelper(oldArgs[i], newArgs[i], h) != null;
        }
        InsnList pre = new InsnList();
        if (needsConversion) {
            // spill the arguments to fresh locals, then push them again converted (the receiver stays below)
            int[] slots = new int[oldArgs.length];
            int slot = method.maxLocals;
            for (int i = 0; i < oldArgs.length; i++) {
                slots[i] = slot;
                slot += oldArgs[i].getSize();
            }
            for (int i = oldArgs.length - 1; i >= 0; i--) pre.add(new VarInsnNode(oldArgs[i].getOpcode(Opcodes.ISTORE), slots[i]));
            // the receiver, now on top, for the parameters only it can supply
            int receiver = slot++;
            if (m.getOpcode() != Opcodes.INVOKESTATIC) {   // a static call has none, whatever lies below its arguments
                pre.add(new InsnNode(Opcodes.DUP));
                pre.add(new VarInsnNode(Opcodes.ASTORE, receiver));
            }
            int pushed = 0;
            for (int j = 0; j < newArgs.length; j++) {
                int i = rule.target(j, oldArgs.length);
                if (i >= 0) {
                    pre.add(new VarInsnNode(oldArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
                    if (oldArgs[i].getSort() == Type.BOOLEAN && newArgs[j].getSort() == Type.OBJECT
                            && newArgs[j].getInternalName().equals(h.relocate("net/minecraft/client/util/ITooltipFlag"))) {
                        // 1.11's "advanced" tooltip flag became 1.12's ITooltipFlag
                        pre.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "tooltipFlag", "(Z)Ljava/lang/Object;", false));
                        pre.add(new TypeInsnNode(Opcodes.CHECKCAST, newArgs[j].getInternalName()));
                    } else if (valueHelper(oldArgs[i], newArgs[j], rule, h) != null) {
                        convert(pre, oldArgs[i], newArgs[j], rule, h);
                    } else if (blockToState(oldArgs[i], newArgs[j], h)) {
                        pre.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, oldArgs[i].getInternalName(), "getDefaultState", "()" + newArgs[j].getDescriptor(), false));
                    } else if (oldArgs[i].getSort() == Type.INT && newArgs[j].getSort() == Type.OBJECT) {
                        MethodInsnNode conv = fromId(h, newArgs[j].getInternalName());
                        if (conv == null) return null;
                        pre.add(conv);
                    } else if (oldArgs[i].getSort() == Type.INT && newArgs[j].getSort() == Type.FLOAT) {
                        pre.add(new InsnNode(Opcodes.I2F));
                    } else if (oldArgs[i].getSort() == Type.FLOAT && newArgs[j].getSort() == Type.DOUBLE) {
                        pre.add(new InsnNode(Opcodes.F2D));
                    } else if (isGuavaPair(oldArgs[i], newArgs[j]) || chatHelper(oldArgs[i], newArgs[j], h) != null) {
                        convert(pre, oldArgs[i], newArgs[j], h);
                    } else if (narrows(oldArgs[i], newArgs[j], h)) {
                        pre.add(new TypeInsnNode(Opcodes.CHECKCAST, newArgs[j].getInternalName()));
                    }
                } else if (rule.source(0) == VEC && j < 3) {
                    pre.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
                    pre.add(new FieldInsnNode(Opcodes.GETFIELD, oldArgs[0].getInternalName(), VEC_FIELDS[j], "D"));
                } else if (!addStateAt(pre, newArgs[j], rule, receiver, oldArgs, slots, h)) {
                    addDefault(pre, newArgs[j], rule, receiver, h);
                }
                pushed += newArgs[j].getSize();
            }
            method.maxLocals = Math.max(method.maxLocals, slot);
            method.maxStack += pushed + 4;
        }
        InsnList post = new InsnList();
        if (oldRet.getSort() == Type.VOID) {
            if (newRet.getSort() != Type.VOID) post.add(new InsnNode(newRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));   // the new method answers what the old one never did
        } else if (!convert(post, newRet, oldRet, rule, h)) return null;
        if (needsConversion) method.instructions.insertBefore(m, pre);
        m.name = rule.newName();
        m.desc = rule.newDesc();
        if (post.size() == 0) return m;
        AbstractInsnNode last = post.getLast();
        method.instructions.insert(m, post);
        method.maxStack += 1;
        return last;
    }

    /** Whether the new parameter is a subclass of the old one: the verifier wants the cast (every player a client renders is an AbstractClientPlayer). */
    private static boolean narrows(Type from, Type to, Hierarchy h) {
        return from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && !from.equals(to) && h.isSubclassOf(to.getInternalName(), from.getInternalName());
    }

    /** A block hook that took the world and a position but no state: the state there, when it is the receiver's (else its default state). */
    private static boolean addStateAt(InsnList il, Type type, Rule rule, int receiver, Type[] oldArgs, int[] slots, Hierarchy h) {
        if (type.getSort() != Type.OBJECT || !type.getInternalName().equals(h.relocate("net/minecraft/block/state/IBlockState"))
                || !rule.owner().equals(h.relocate("net/minecraft/block/Block"))) return false;
        int access = -1, pos = -1;
        for (int i = 0; i < oldArgs.length; i++) {
            if (oldArgs[i].getSort() != Type.OBJECT) continue;
            String name = oldArgs[i].getInternalName();
            if (access < 0 && (name.equals(h.relocate("net/minecraft/world/IBlockAccess")) || name.equals(h.relocate("net/minecraft/world/World")))) access = i;
            if (pos < 0 && name.equals(h.relocate("net/minecraft/util/math/BlockPos"))) pos = i;
        }
        if (access < 0 || pos < 0) return false;
        il.add(new VarInsnNode(Opcodes.ALOAD, receiver));
        il.add(new VarInsnNode(Opcodes.ALOAD, slots[access]));
        il.add(new VarInsnNode(Opcodes.ALOAD, slots[pos]));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "stateAt", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
        il.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
        return true;
    }

    private static boolean blockToState(Type from, Type to, Hierarchy h) {
        return from.getSort() == Type.OBJECT && to.getSort() == Type.OBJECT && from.getInternalName().equals(h.relocate("net/minecraft/block/Block"))
                && to.getInternalName().equals(h.relocate("net/minecraft/block/state/IBlockState"));
    }

    /**
     * The value of a new parameter the old method does not have. 1.12's code never passes null for a state, a stack or a slot, so a rewritten
     * call passes the receiver block's default state, the empty stack and the slot the receiver item counts in.
     */
    private static void addDefault(InsnList il, Type type, Rule rule, int receiver, Hierarchy h) {
        // only where the shim has block states (1.12.2): find() makes up a class for a name the 1.7.10 shim lacks, and the empty stack is null there
        String states = h.relocate("net/minecraft/block/state/IBlockState");
        if (type.getSort() == Type.OBJECT && !h.isSynth(states) && h.find(states) != null) {
            String name = type.getInternalName();
            if (name.equals(h.relocate("net/minecraft/block/state/IBlockState")) && rule.owner().equals(h.relocate("net/minecraft/block/Block"))) {
                il.add(new VarInsnNode(Opcodes.ALOAD, receiver));
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, rule.owner(), "getDefaultState", "()" + type.getDescriptor(), false));
                return;
            }
            if (name.equals(h.relocate("net/minecraft/item/ItemStack"))) {
                il.add(new FieldInsnNode(Opcodes.GETSTATIC, name, "EMPTY", type.getDescriptor()));
                return;
            }
            if (name.equals(h.relocate("net/minecraft/util/EnumHand"))) {
                il.add(new FieldInsnNode(Opcodes.GETSTATIC, name, "MAIN_HAND", type.getDescriptor()));
                return;
            }
            if (name.equals(h.relocate("net/minecraft/util/EnumHandSide"))) { // 1.8's held item was in the right arm
                il.add(new FieldInsnNode(Opcodes.GETSTATIC, name, "RIGHT", type.getDescriptor()));
                return;
            }
            if (name.equals(h.relocate("net/minecraft/inventory/EntityEquipmentSlot"))) {
                il.add(new VarInsnNode(Opcodes.ALOAD, receiver));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS189, "modifierSlot", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, name));
                return;
            }
        }
        // up to 1.10.2 a slime given its size was healed too
        if (type.getSort() == Type.BOOLEAN && rule.newName().equals("setSlimeSize")) il.add(new InsnNode(Opcodes.ICONST_1));
        else il.add(new InsnNode(CtorChooser.defaultConst(type)));
    }

    // ------------------------------------------------------------------ table
    /**
     * The older shapes (name + descriptor) that tables of the same shim name and the tables of {@code version} do not: the shim may declare such a method
     * for those older jars, and a mod of {@code version} that has one overrides nothing by it.
     */
    static Set<String> formsOfOtherVersions(LegacyVersion version, Hierarchy h) {
        LegacyVersion host = version.forward() != null ? version.forward() : version;
        Set<String> forms = new HashSet<>();
        for (LegacyVersion v : LegacyVersion.values()) {
            if (v.forward() != host) continue;
            for (Rule r : rules(v, h)) if (!(r.oldName() + r.oldDesc()).equals(r.newName() + r.newDesc())) forms.add(r.oldName() + r.oldDesc());
        }
        if (version.forward() != null) for (Rule r : rules(version, h)) forms.remove(r.oldName() + r.oldDesc());
        return forms;
    }


    static List<Rule> rules(LegacyVersion version, Hierarchy h) {
        List<String[]> raw;
        synchronized (RAW) {
            raw = RAW.computeIfAbsent(version, BridgeMethods::load);
        }
        List<Rule> out = new ArrayList<>(raw.size());
        for (String[] f : raw) {
            int[] from = null;
            boolean declarationsOnly = f.length >= 6 && f[5].strip().equals(DECLARATIONS_ONLY) || f.length >= 7 && f[6].strip().equals(DECLARATIONS_ONLY);
            if (f.length >= 6 && !f[5].isBlank() && !f[5].strip().equals(DECLARATIONS_ONLY)) {
                String[] parts = f[5].split(",");
                from = new int[parts.length];
                for (int i = 0; i < parts.length; i++) from[i] = sourceToken(parts[i].strip());
            }
            boolean superOnly = f.length >= 7 && f[6].strip().equals(SUPER_ONLY);
            int[] guard = null;
            if (f.length >= 8 && !f[7].isBlank()) {
                String[] g = f[7].strip().split(",");
                // "T,<index>": the creative tab guard (a getSubItems of 1.8-1.11 ran only for the tabs the item names)
                String kind = g[0].strip();
                guard = kind.equals("I") ? new int[] {TYPE_GUARD, Integer.parseInt(g[1].strip())}
                        : kind.equals("S") ? new int[] {SLOT_GUARD, Integer.parseInt(g[1].strip())}
                        : kind.equals("T") ? new int[] {-1, Integer.parseInt(g[1].strip())}
                        : new int[] {Integer.parseInt(g[0].strip()), Integer.parseInt(g[1].strip())};
            }
            out.add(new Rule(h.relocate(f[0]), f[1], relocateDesc(f[2], h), f[3], relocateDesc(f[4], h), from, declarationsOnly, superOnly, guard));
        }
        return out;
    }

    /**
     * Sixth-column tokens besides parameter indexes: the old parameter is {@code this}, the item of {@code this} block, the client player, or
     * {@code none} (the new method dropped it: a bridge passes the default value, a rewritten call drops the argument). {@code labelScale} is a dropped
     * one whose value was a constant: the scale of an entity's name label. {@code placed} is the stack being placed as {@code this} block. {@code vec} (first
     * old parameter only) is the Vec3 of the new method's first three parameters, which are doubles.
     */
    static final int THIS = -1, BLOCK_ITEM = -2, PLAYER = -3, NONE = -4, LABEL_SCALE = -5, PLACED = -6, VEC = -7;
    private static final String[] VEC_FIELDS = {"xCoord", "yCoord", "zCoord"};
    /** {@code held<p>_<h>}: the stack in the hand of new parameter p (the player) in the hand of new parameter h; encoded as {@code HELD_BASE - (p * 64 + h)}. */
    static final int HELD_BASE = -1000;
    private static final int TYPE_GUARD = -2, SLOT_GUARD = -3;
    private static final String HELPERS_1102 = "org/kylebeep/legacyconnector/v1_10_2/bridge/Redirects1102";

    private static int sourceToken(String t) {
        return switch (t) {
            case "this" -> THIS;
            case "blockItem" -> BLOCK_ITEM;
            case "player" -> PLAYER;
            case "none" -> NONE;
            case "labelScale" -> LABEL_SCALE;
            case "placed" -> PLACED;
            case "vec" -> VEC;
            default -> {
                if (t.startsWith("held")) {
                    String[] ph = t.substring(4).split("_");
                    yield HELD_BASE - (Integer.parseInt(ph[0]) * 64 + Integer.parseInt(ph[1]));
                }
                yield Integer.parseInt(t);
            }
        };
    }

    private static final String HELPERS = "org/kylebeep/legacyconnector/v1_11_2/bridge/Redirects1112";
    private static final String HELPERS194 = "org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194";
    private static final String HELPERS189 = "org/kylebeep/legacyconnector/v1_8_9/bridge/Redirects189";

    private static List<String[]> load(LegacyVersion v) {
        List<String[]> out = new ArrayList<>();
        for (String id : v.forwardTableIds()) {
            String resource = "legacyconnector/forward/" + id + "/bridge-methods.tsv";
            try (InputStream in = BridgeMethods.class.getClassLoader().getResourceAsStream(resource)) {
                if (in == null) continue;
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] f = line.strip().split("\t");
                    if (f.length < 5) throw new IllegalStateException("Corrupt bridge rule in " + resource + ": " + line);
                    out.add(f);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt bridge table " + resource, e);
            }
        }
        return List.copyOf(out);
    }

    private static String relocateDesc(String desc, Hierarchy h) {
        StringBuilder out = new StringBuilder(desc.length() + 24);
        for (int i = 0; i < desc.length(); i++) {
            char ch = desc.charAt(i);
            out.append(ch);
            if (ch == 'L') {
                int end = desc.indexOf(';', i);
                if (end < 0) break;
                out.append(h.relocate(desc.substring(i + 1, end))).append(';');
                i = end;
            }
        }
        return out.toString();
    }
}
