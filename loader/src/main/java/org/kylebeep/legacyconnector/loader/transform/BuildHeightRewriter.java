package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 1.7.10 worlds were 0..255 high and mod code hard-codes that range on the y coordinate it is handed: RotaryCraft's and
 * ChromatiCraft's {@code ItemBlockPlacer.checkValidBounds(stack, player, world, x, y, z)} is {@code y >= 0 && y < ...}, so their
 * machines could not be placed below y=0 of a modern overworld (-64..319). This pass makes such checks ask the world for its
 * real build range.
 *
 * <p>Rules. A method qualifies when its descriptor has a parameter that is a legacy {@code World} or {@code IBlockAccess} (or a
 * subtype) directly followed by three {@code int}s (x, y, z), and the method never stores to the world parameter's slot. The
 * middle int is {@code y}. Stores to y are accepted: javac never reuses a parameter's slot for another variable, so the local
 * stays the source's {@code y} (scans like {@code for (; y > 0; y--)} keep meaning "down to the bottom"). Then, with the y
 * load directly followed by the comparison:</p>
 * <ul>
 *   <li>{@code iload y; iflt|ifge|ifle|ifgt L} becomes {@code iload y; aload world; invokestatic BuildHeight.bottom; if_icmplt|ge|le|gt L}
 *       ({@code y < 0} is "below the bottom", {@code y > 0} "above the bottom", which is how "has a block under it" checks read);</li>
 *   <li>{@code iload y; sipush 256; if_icmp* L} becomes {@code iload y; aload world; invokestatic BuildHeight.top; if_icmp* L}, and
 *       {@code sipush 255} likewise {@code BuildHeight.lastY} (top - 1).</li>
 * </ul>
 * <p>Two more y sources: a tile entity's local derived from {@code yCoord} ({@link #tileLocals}), and the {@code double y} of an
 * instance method {@code (double x, double y, double z, ...)} of a class holding one world field (rays, {@link #doubleY}).</p>
 * <p>So is the height of a position object the method also reads the world with ({@link #positionY}).</p>
 * <p>{@code (int)} of an entity's {@code posY} and of that ray {@code y} becomes floor (see {@link #floorPosY}).</p>
 * <p>{@code y == 0} tests and comparisons against other constants are left alone. Every rewrite keeps the stack empty at the
 * branch, so the existing stack map frames stay valid; the method's max stack grows by one. The runtime answers 0..256 for
 * generation views and dimensions that are that high, so world generation keeps 1.7.10's range (see the shim World's
 * {@code mcc$buildBottom}).</p>
 */
public final class BuildHeightRewriter {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_7_10/bridge/BuildHeight";

    private BuildHeightRewriter() {}

    /** Number of comparisons rewritten in the class. */
    public static int apply(ClassNode node, Hierarchy hierarchy, LegacyVersion version) {
        if (version.family() == LegacyVersion.V1_12_2) {
            // 1.12.2 code takes positions as BlockPos (no int heights to widen), but (int) posY truncates there too, and an entity that ends itself at
            // posY < 0 does so on the ground of a flat world (Galacticraft's rockets, #336)
            int entityHeights = 0;
            for (MethodNode m : node.methods) {
                if (m.instructions != null) entityHeights += floorPosY(m) + voidPosY(m, BuildHeightRewriter::readsEntityY, PosHeightChecks.HELPER_1122, "java/lang/Object")
                        + blockOfEntityY(m, BuildHeightRewriter::readsEntityY, PosHeightChecks.HELPER_1122, "java/lang/Object");
            }
            return entityHeights;
        }
        if (version.family() != LegacyVersion.V1_7_10) return 0;
        String world = version.linkPrefix() + "net/minecraft/world/World";
        String access = version.linkPrefix() + "net/minecraft/world/IBlockAccess";
        String entity = version.linkPrefix() + "net/minecraft/entity/Entity";
        String helperArg = "(L" + access + ";)I";
        Map<String, Boolean> worldLike = new HashMap<>();
        String worldField = null;
        int rewritten = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            rewritten += floorPosY(m);
            rewritten += voidPosY(m, BuildHeightRewriter::readsEntityY, HELPER, entity);
            rewritten += blockOfEntityY(m, BuildHeightRewriter::readsEntityY, HELPER, entity);
            rewritten += voidViewY(m);
            // IGuiHandler's (id, player, world, x, y, z): y is a marker there, not a height (Railcraft's entity GUIs pass x = entity id, y = -1)
            if (m.name.equals("getServerGuiElement") || m.name.equals("getClientGuiElement")) continue;
            rewritten += positionY(m, t -> worldLike.computeIfAbsent(t, n -> isWorldLike(n, world, access, hierarchy, 0)), helperArg);
            int[] slots = slots(m, t -> worldLike.computeIfAbsent(t, n -> isWorldLike(n, world, access, hierarchy, 0)));
            if (slots == null) {
                int[] dSlots = doubleSlots(m, t -> worldLike.computeIfAbsent(t, n -> isWorldLike(n, world, access, hierarchy, 0)));
                if (dSlots != null && !storesTo(m, dSlots[0])) {
                    rewritten += worldDoubleY(m, dSlots[0], dSlots[1], helperArg);
                }
                rewritten += tileLocals(m, world, helperArg);
                if (worldField == null) worldField = worldField(node, t -> worldLike.computeIfAbsent(t, n -> isWorldLike(n, world, access, hierarchy, 0)));
                if (!worldField.isEmpty()) rewritten += doubleY(node, m, worldField, helperArg);
                if (!worldField.isEmpty() && isSubclassOf(node.name, version.linkPrefix() + "net/minecraft/world/gen/feature/WorldGenerator", hierarchy, 0)) {
                    rewritten += heightCaps(node.name, m, worldField, helperArg);
                }
                continue;
            }
            int worldSlot = slots[0], ySlot = slots[1];
            if (storesTo(m, worldSlot)) continue;
            int n = 0;
            InsnList insns = m.instructions;
            for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) insn).var != ySlot) continue;
                AbstractInsnNode next = insn.getNext();
                if (next == null) break;
                int op = next.getOpcode();
                if (op == Opcodes.IFLT || op == Opcodes.IFGE || op == Opcodes.IFLE || op == Opcodes.IFGT) {
                    JumpInsnNode jump = (JumpInsnNode) next;
                    insns.insert(insn, helper(worldSlot, "bottom", helperArg));
                    jump.setOpcode(op - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                    insn = jump;
                    n++;
                } else if (op == Opcodes.SIPUSH && (((IntInsnNode) next).operand == 256 || ((IntInsnNode) next).operand == 255)
                        && next.getNext() != null && next.getNext().getOpcode() >= Opcodes.IF_ICMPEQ && next.getNext().getOpcode() <= Opcodes.IF_ICMPLE) {
                    String name = ((IntInsnNode) next).operand == 256 ? "top" : "lastY";
                    AbstractInsnNode jump = next.getNext();
                    insns.insert(insn, helper(worldSlot, name, helperArg));
                    insns.remove(next);
                    insn = jump;
                    n++;
                }
            }
            int d = scaledLocals(m, worldSlot, ySlot, helperArg);
            if (d > 0) {
                n += d;
            }
            if (n > 0) {
                m.maxStack += 1;
                rewritten += n;
            }
        }
        return rewritten;
    }

    /**
     * A block coordinate derived from y by a division ({@code int by = (y - (y % 5)) / 5; if (by < 0) return null;}: Billund keeps five stud layers
     * per block, so a world below y=0 gave "no brick can be placed"): a local int whose every store is an integer expression of the y parameter,
     * constants and other such locals, ending in a division or shift, is a scaled y, and its zero tests ask the world for the bottom of the build
     * range like a direct y test does. Returns the number of comparisons rewritten.
     */
    private static int scaledLocals(MethodNode m, int worldSlot, int ySlot, String helperArg) {
        int paramSlots = (Type.getArgumentsAndReturnSizes(m.desc) >> 2) - ((m.access & Opcodes.ACC_STATIC) != 0 ? 1 : 0);
        java.util.Set<Integer> family = new java.util.HashSet<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ISTORE && ((VarInsnNode) insn).var >= paramSlots) family.add(((VarInsnNode) insn).var);
        }
        // greatest fixpoint: a local stays in the family while every store is an expression of y and family locals, and it is never incremented
        boolean changed = true;
        while (changed) {
            changed = false;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof org.objectweb.asm.tree.IincInsnNode inc) {
                    if (family.remove(inc.var)) changed = true;
                } else if (insn.getOpcode() == Opcodes.ISTORE && family.contains(((VarInsnNode) insn).var)
                        && yExpression(insn, ySlot, family) == 0) {
                    family.remove(((VarInsnNode) insn).var);
                    changed = true;
                }
            }
        }
        // scaled: every store ends in a division or shift
        java.util.Set<Integer> scaled = new java.util.HashSet<>(family);
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ISTORE && scaled.contains(((VarInsnNode) insn).var) && yExpression(insn, ySlot, family) != 2) {
                scaled.remove(((VarInsnNode) insn).var);
            }
        }
        if (scaled.isEmpty()) return 0;
        InsnList insns = m.instructions;
        int n = 0;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ILOAD || !scaled.contains(((VarInsnNode) insn).var)) continue;
            AbstractInsnNode next = insn.getNext();
            if (next == null) break;
            int op = next.getOpcode();
            if (op == Opcodes.IFLT || op == Opcodes.IFGE || op == Opcodes.IFLE || op == Opcodes.IFGT) {
                JumpInsnNode jump = (JumpInsnNode) next;
                insns.insert(insn, helper(worldSlot, "bottom", helperArg));
                jump.setOpcode(op - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                insn = jump;
                n++;
            }
        }
        return n;
    }

    /**
     * The expression stored by {@code store} (an ISTORE), scanned backwards: only int loads of {@code ySlot} or {@code family} locals, int constants and
     * the binary int operators. 0 when it is anything else, 2 when its last operator is a division or shift, else 1.
     */
    private static int yExpression(AbstractInsnNode store, int ySlot, java.util.Set<Integer> family) {
        int need = 1;
        int kind = 1;
        boolean first = true;
        boolean usesY = false;
        for (AbstractInsnNode p = store.getPrevious(); p != null && need > 0; p = p.getPrevious()) {
            int op = p.getOpcode();
            if (op == -1) continue;
            if (op == Opcodes.IADD || op == Opcodes.ISUB || op == Opcodes.IMUL || op == Opcodes.IDIV || op == Opcodes.IREM
                    || op == Opcodes.ISHL || op == Opcodes.ISHR || op == Opcodes.IUSHR || op == Opcodes.IAND) {
                if (first) kind = (op == Opcodes.IDIV || op == Opcodes.ISHR) ? 2 : 1;
                need++;
            } else if (op == Opcodes.ILOAD) {
                int v = ((VarInsnNode) p).var;
                if (v == ySlot) usesY = true;
                else if (!family.contains(v)) return 0;
                else usesY = true;
                need--;
            } else if ((op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) || op == Opcodes.BIPUSH || op == Opcodes.SIPUSH
                    || (op == Opcodes.LDC && ((org.objectweb.asm.tree.LdcInsnNode) p).cst instanceof Integer)) {
                need--;
            } else {
                return 0;
            }
            first = false;
        }
        return need == 0 && usesY ? kind : 0;
    }

    /**
     * Tile entity methods that scan from their own {@code yCoord} with a local ({@code int y = yCoord - 1; ... y >= 0}; BuildCraft's
     * mining well and quarry): a local int whose every store is {@code this.yCoord} plus or minus constants (or itself) is a y
     * coordinate, and its zero tests ask the tile's {@code worldObj} for the bottom of the build range instead.
     */
    private static int tileLocals(MethodNode m, String world, String helperArg) {
        if ((m.access & Opcodes.ACC_STATIC) != 0) return 0;
        int paramSlots = Type.getArgumentsAndReturnSizes(m.desc) >> 2;
        java.util.Map<Integer, String> owners = new HashMap<>();
        java.util.Set<Integer> bad = new java.util.HashSet<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ISTORE) continue;
            int slot = ((VarInsnNode) insn).var;
            if (slot < paramSlots) { bad.add(slot); continue; }
            String owner = null;
            boolean ok = false;
            for (AbstractInsnNode p = insn.getPrevious(); p != null; p = p.getPrevious()) {
                int op = p.getOpcode();
                if (op == -1) continue;
                if (op == Opcodes.GETFIELD) {
                    FieldInsnNode f = (FieldInsnNode) p;
                    if (f.name.equals("yCoord") && f.desc.equals("I")) {
                        AbstractInsnNode q = p.getPrevious();
                        ok = q != null && q.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) q).var == 0;
                        owner = f.owner;
                    }
                    break;
                }
                if (op == Opcodes.ILOAD && ((VarInsnNode) p).var == slot) { ok = true; break; } // y = y +- constants
                if (!( (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) || op == Opcodes.BIPUSH || op == Opcodes.SIPUSH
                        || op == Opcodes.IADD || op == Opcodes.ISUB)) break;
            }
            if (!ok) bad.add(slot);
            else if (owner != null) owners.putIfAbsent(slot, owner);
        }
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ILOAD) continue;
            int slot = ((VarInsnNode) insn).var;
            if (bad.contains(slot) || !owners.containsKey(slot)) continue;
            AbstractInsnNode next = insn.getNext();
            if (next == null) break;
            int op = next.getOpcode();
            if (op == Opcodes.IFLT || op == Opcodes.IFGE || op == Opcodes.IFLE || op == Opcodes.IFGT) {
                JumpInsnNode jump = (JumpInsnNode) next;
                InsnList l = new InsnList();
                l.add(new VarInsnNode(Opcodes.ALOAD, 0));
                l.add(new FieldInsnNode(Opcodes.GETFIELD, owners.get(slot), "worldObj", "L" + world + ";"));
                l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "bottom", helperArg, false));
                m.instructions.insert(insn, l);
                jump.setOpcode(op - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                insn = jump;
                n++;
            }
        }
        if (n > 0) m.maxStack += 1;
        return n;
    }

    /** The descriptor of the class's only world field (declared in the class itself, not static), or "" when it has none or several. */
    /**
     * Tree generators cap their height at 1.7.10's top: {@code heightLimit = Math.min(heightLimit + basePos[1], 255) - basePos[1]} (vanilla's big oak and
     * the generators copied from it, mods' massive trees), so a tree grown in a taller world stopped at y 254. In an instance
     * method of a world generator holding one world field, {@code sipush 255|256} directly followed by {@code Math.min(II)I} becomes the world's
     * {@code BuildHeight.lastY|top} (256 for generation views that keep 1.7.10's range). Only feature generators: there the constant is a height, not a
     * colour channel.
     */
    private static int heightCaps(String owner, MethodNode m, String worldField, String helperArg) {
        if ((m.access & Opcodes.ACC_STATIC) != 0) return 0;
        String[] field = worldField.split(" ");
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.SIPUSH) continue;
            int k = ((IntInsnNode) insn).operand;
            if (k != 255 && k != 256) continue;
            AbstractInsnNode next = insn.getNext();
            if (!(next instanceof MethodInsnNode mi) || mi.getOpcode() != Opcodes.INVOKESTATIC || !mi.owner.equals("java/lang/Math")
                    || !mi.name.equals("min") || !mi.desc.equals("(II)I")) continue;
            InsnList l = new InsnList();
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, owner, field[0], field[1]));
            l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, k == 256 ? "top" : "lastY", helperArg, false));
            AbstractInsnNode last = l.getLast();
            m.instructions.insert(insn, l);
            m.instructions.remove(insn);
            insn = last;
            n++;
        }
        if (n > 0) m.maxStack += 1;
        return n;
    }

    private static boolean isSubclassOf(String name, String target, Hierarchy hierarchy, int depth) {
        if (name == null || depth > 32 || name.startsWith("java/")) return false;
        if (name.equals(target)) return true;
        ClassInfo info = hierarchy.find(name);
        return info != null && isSubclassOf(info.superName, target, hierarchy, depth + 1);
    }

    private static String worldField(ClassNode node, java.util.function.Predicate<String> isWorld) {
        String found = "";
        for (var f : node.fields) {
            if ((f.access & Opcodes.ACC_STATIC) != 0 || !f.desc.startsWith("L") || !isWorld.test(f.desc.substring(1, f.desc.length() - 1))) continue;
            if (!found.isEmpty()) return "";
            found = f.name + " " + f.desc;
        }
        return found;
    }

    /**
     * A height kept in a position object: RedPower's {@code FrameSolver.step()} takes its next {@code WorldCoord} and gives up when {@code pos.y < 0 ||
     * pos.y >= world.getHeight() - 1}, so a frame motor below y=0 turned and moved nothing. Which field is the height shows in the method itself: it hands
     * {@code pos.x, pos.y, pos.z} of the same local to a call right after a world. The tests of that field against 0, 255 and 256 then ask that world.
     * Left alone: fields of {@code this} (a target of the object's own, where a negative height often means "none"), and a position whose x or z is
     * tested against 0 as well (the same sort of mark). Returns the number of comparisons rewritten.
     */
    private static int positionY(MethodNode m, java.util.function.Predicate<String> isWorld, String helperArg) {
        InsnList insns = m.instructions;
        java.util.Set<LabelNode> joins = joins(m);
        Map<String, List<AbstractInsnNode>> worldOf = new HashMap<>();
        java.util.Set<String> marks = new java.util.HashSet<>();
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            FieldInsnNode x = intFieldOfLocal(insn, joins);
            if (x == null) continue;
            AbstractInsnNode after = real(x.getNext(), joins);
            if (after != null && after.getOpcode() >= Opcodes.IFLT && after.getOpcode() <= Opcodes.IFLE) marks.add(key(insn, x));
            FieldInsnNode y = after == null ? null : intFieldOfLocal(after, joins);
            AbstractInsnNode third = y == null ? null : real(y.getNext(), joins);
            FieldInsnNode z = third == null ? null : intFieldOfLocal(third, joins);
            if (z == null || !x.owner.equals(y.owner) || !y.owner.equals(z.owner) || x.name.equals(y.name) || y.name.equals(z.name) || x.name.equals(z.name)) continue;
            int local = ((VarInsnNode) insn).var;
            if (((VarInsnNode) after).var != local || ((VarInsnNode) third).var != local) continue;
            List<AbstractInsnNode> world = worldBefore(m, insn, isWorld, joins);
            if (world == null) continue;
            worldOf.putIfAbsent(key(insn, y), world);
            marks.add("x " + key(insn, y) + " " + key(insn, x));
            marks.add("x " + key(insn, y) + " " + key(insn, z));
        }
        if (worldOf.isEmpty()) return 0;
        int n = 0;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            FieldInsnNode y = intFieldOfLocal(insn, joins);
            List<AbstractInsnNode> world = y == null ? null : worldOf.get(key(insn, y));
            if (world == null) continue;
            String prefix = "x " + key(insn, y) + " ";
            if (marks.stream().anyMatch(s -> s.startsWith(prefix) && marks.contains(s.substring(prefix.length())))) continue;
            AbstractInsnNode next = real(y.getNext(), joins);
            if (next == null) continue; // another way joins between the height and its test: (c ? 5 : pos.y) < 0
            int op = next.getOpcode();
            String name;
            if (op >= Opcodes.IFLT && op <= Opcodes.IFLE) {
                name = "bottom";
                ((JumpInsnNode) next).setOpcode(op - Opcodes.IFLT + Opcodes.IF_ICMPLT);
            } else {
                AbstractInsnNode jump = op == Opcodes.SIPUSH ? real(next.getNext(), joins) : null;
                int limit = op == Opcodes.SIPUSH ? ((IntInsnNode) next).operand : 0;
                if (limit != 255 && limit != 256 || jump == null || jump.getOpcode() < Opcodes.IF_ICMPEQ || jump.getOpcode() > Opcodes.IF_ICMPLE) continue;
                name = limit == 256 ? "top" : "lastY";
                insns.remove(next);
            }
            InsnList l = new InsnList();
            for (AbstractInsnNode w : world) l.add(w.clone(Map.of()));
            l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, name, helperArg, false));
            insns.insert(y, l);
            n++;
        }
        if (n > 0) m.maxStack += 1;
        return n;
    }

    /** {@code aload p; getfield owner.f : I} of a local other than {@code this}, from its load; else null. */
    private static FieldInsnNode intFieldOfLocal(AbstractInsnNode load, java.util.Set<LabelNode> joins) {
        if (load.getOpcode() != Opcodes.ALOAD || ((VarInsnNode) load).var == 0) return null;
        return real(load.getNext(), joins) instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.equals("I") ? f : null;
    }

    private static String key(AbstractInsnNode load, FieldInsnNode f) {
        return ((VarInsnNode) load).var + " " + f.owner + "." + f.name;
    }

    /** The load of a world directly before {@code insn}: a parameter that is never stored to, or a world field of {@code this}; else null. */
    private static List<AbstractInsnNode> worldBefore(MethodNode m, AbstractInsnNode insn, java.util.function.Predicate<String> isWorld,
                                                      java.util.Set<LabelNode> joins) {
        AbstractInsnNode before = realBefore(insn.getPrevious(), joins);
        if (before instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.startsWith("L") && isWorld.test(f.desc.substring(1, f.desc.length() - 1))) {
            AbstractInsnNode self = realBefore(f.getPrevious(), joins);
            boolean ofThis = (m.access & Opcodes.ACC_STATIC) == 0 && self != null && self.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) self).var == 0;
            return ofThis ? List.of(self, f) : null;
        }
        if (before == null || before.getOpcode() != Opcodes.ALOAD) return null;
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type arg : Type.getArgumentTypes(m.desc)) {
            if (slot == ((VarInsnNode) before).var) {
                return arg.getSort() == Type.OBJECT && isWorld.test(arg.getInternalName()) && !storesTo(m, slot) ? List.of(before) : null;
            }
            slot += arg.getSize();
        }
        return null;
    }

    /** The labels some jump, switch or exception handler leads to: another way reaches the code there, with a stack of its own. */
    private static java.util.Set<LabelNode> joins(MethodNode m) {
        java.util.Set<LabelNode> out = new java.util.HashSet<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof JumpInsnNode j) out.add(j.label);
            if (insn instanceof TableSwitchInsnNode t) {
                out.add(t.dflt);
                out.addAll(t.labels);
            }
            if (insn instanceof LookupSwitchInsnNode l) {
                out.add(l.dflt);
                out.addAll(l.labels);
            }
        }
        if (m.tryCatchBlocks != null) m.tryCatchBlocks.forEach(t -> out.add(t.handler));
        out.clear();
        return out;
    }

    /** The instruction itself or the first real one after it (no label, line number or frame); null when another way joins before it. */
    private static AbstractInsnNode real(AbstractInsnNode insn, java.util.Set<LabelNode> joins) {
        while (insn != null && insn.getOpcode() < 0) insn = joins.contains(insn) ? null : insn.getNext();
        return insn;
    }

    private static AbstractInsnNode realBefore(AbstractInsnNode insn, java.util.Set<LabelNode> joins) {
        while (insn != null && insn.getOpcode() < 0) insn = joins.contains(insn) ? null : insn.getPrevious();
        return insn;
    }

    /**
     * Ray and scan methods of an object holding a world ({@code this.worldObj}) that start from {@code (double x, double y, double z)}:
     * IC2's {@code ExplosionIC2.shootRay} steps along a ray {@code while (y > 0.0 && y < mapHeight)}, so an explosion below y=0 of a
     * modern world (deepslate, superflat) stopped every ray at once and broke nothing. A zero test of that y
     * ({@code dload y; dconst_0; dcmpl|dcmpg; if*}) compares with the bottom of the build range of the object's world instead.
     */
    private static int doubleY(ClassNode node, MethodNode m, String worldField, String helperArg) {
        if ((m.access & Opcodes.ACC_STATIC) != 0) return 0;
        Type[] args = Type.getArgumentTypes(m.desc);
        if (args.length < 3 || args[0] != Type.DOUBLE_TYPE || args[1] != Type.DOUBLE_TYPE || args[2] != Type.DOUBLE_TYPE) return 0;
        int ySlot = 3; // this, x (2 slots), y
        String[] field = worldField.split(" ");
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DLOAD || ((VarInsnNode) insn).var != ySlot) continue;
            AbstractInsnNode zero = insn.getNext();
            if (zero == null || zero.getOpcode() != Opcodes.DCONST_0) continue;
            AbstractInsnNode cmp = zero.getNext();
            if (cmp == null || (cmp.getOpcode() != Opcodes.DCMPL && cmp.getOpcode() != Opcodes.DCMPG)) continue;
            AbstractInsnNode jump = cmp.getNext();
            if (jump == null || jump.getOpcode() < Opcodes.IFEQ || jump.getOpcode() > Opcodes.IFLE
                    || jump.getOpcode() == Opcodes.IFEQ || jump.getOpcode() == Opcodes.IFNE) continue;
            InsnList l = new InsnList();
            l.add(new VarInsnNode(Opcodes.ALOAD, 0));
            l.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, field[0], field[1]));
            l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "bottom", helperArg, false));
            l.add(new org.objectweb.asm.tree.InsnNode(Opcodes.I2D));
            m.instructions.insert(insn, l);
            m.instructions.remove(zero);
            insn = jump;
            n++;
        }
        if (n > 0) m.maxStack += 2;
        // the same ray reads its blocks at (int) y, which truncates towards zero: below y=0 that is the block above
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DLOAD || ((VarInsnNode) insn).var != ySlot) continue;
            if (insn.getNext() != null && insn.getNext().getOpcode() == Opcodes.D2I) {
                insn = floor(m, insn.getNext());
                n++;
            }
        }
        return n;
    }

    /**
     * {@code (int) posY} (also {@code (int) (posY + 0.5)}) is the block an entity is in only while y is not negative, which
     * 1.7.10 guaranteed: IC2's dynamite centres its 3x3x3 blast on it, so below y=0 it missed the floor. Floor gives the same
     * result for every y a 1.7.10 world had.
     */
    private static int floorPosY(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!readsEntityY(insn)) continue;
            AbstractInsnNode next = insn.getNext();
            if (next != null && (next.getOpcode() == Opcodes.LDC || next.getOpcode() == Opcodes.DCONST_1) && next.getNext() != null
                    && (next.getNext().getOpcode() == Opcodes.DADD || next.getNext().getOpcode() == Opcodes.DSUB)) {
                next = next.getNext().getNext();
            }
            if (next != null && next.getOpcode() == Opcodes.D2I) {
                insn = floor(m, next);
                n++;
            }
        }
        return n;
    }

    /**
     * Shifts negative {@code Entity.posY} void-threshold checks (e.g. {@code this.posY > -10.0D}) by the world's real
     * build bottom so projectiles and entities remain valid below {@code y = 0} in modern worlds.
     */
    private static int voidPosY(MethodNode m, java.util.function.Predicate<AbstractInsnNode> readsHeight, String helper, String receiverType) {
        int n = 0;
        InsnList insns = m.instructions;
        String desc = "(L" + receiverType + ";D)D";
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (!readsHeight.test(insn)) continue;
            if (!(insn.getPrevious() instanceof VarInsnNode prev) || prev.getOpcode() != Opcodes.ALOAD) continue;
            // a constant below the bottom (-10.0), or the plain 0 (dconst_0: Galacticraft's rockets kill themselves at posY < 0, which on a flat world
            // whose ground is at -60 was the whole world)
            AbstractInsnNode constant = insn.getNext();
            double d;
            if (constant instanceof LdcInsnNode ldc && ldc.cst instanceof Double dd) d = dd;
            else if (constant != null && constant.getOpcode() == Opcodes.DCONST_0) d = 0.0D;
            else continue;
            if (d > 0.0D || d < -64.0D) continue;
            AbstractInsnNode cmp = constant.getNext();
            if (cmp == null || (cmp.getOpcode() != Opcodes.DCMPL && cmp.getOpcode() != Opcodes.DCMPG)) continue;
            AbstractInsnNode jump = cmp.getNext();
            if (jump == null || (jump.getOpcode() != Opcodes.IFLT && jump.getOpcode() != Opcodes.IFLE
                    && jump.getOpcode() != Opcodes.IFGT && jump.getOpcode() != Opcodes.IFGE)) continue;

            InsnList replacement = new InsnList();
            replacement.add(new VarInsnNode(Opcodes.ALOAD, prev.var));
            replacement.add(new LdcInsnNode(d));
            MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "shiftBottom", desc, false);
            replacement.add(call);
            insns.insert(constant, replacement);
            insns.remove(constant);
            insn = jump;
            n++;
        }
        if (n > 0) m.maxStack += 1;
        return n;
    }

    /**
     * The block an entity is in, read once into a local ({@code int y = MathHelper.floor_double(posY)}), and compared with the old range: a crate that ends
     * itself at {@code y < 0} was gone before it reached the ground of a flat world (#680), and the original falling block's own
     * {@code y < 1 || y > 256}, which mods copied. The local's tests ask the level of the entity whose height it is. Only locals whose every store is that
     * read, of one entity variable that is never set again, and that are no array index or byte. Counting it up or down keeps it a height: the original
     * enderman's teleport looks for ground with {@code while (!found && y > 0) --y}.
     */
    private static int blockOfEntityY(MethodNode m, java.util.function.Predicate<AbstractInsnNode> readsHeight, String helper, String receiverType) {
        int params = (Type.getArgumentsAndReturnSizes(m.desc) >> 2) - ((m.access & Opcodes.ACC_STATIC) != 0 ? 1 : 0);
        Map<Integer, Integer> entityOf = new HashMap<>(); // -1: something else is stored there too
        InsnList insns = m.instructions;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ISTORE) continue;
            int slot = ((VarInsnNode) insn).var, entity = slot < params ? -1 : flooredEntity(insn.getPrevious(), readsHeight);
            if (entity >= 0 && storesTo(m, entity)) entity = -1;
            entityOf.merge(slot, entity, (a, b) -> a.equals(b) ? a : -1);
        }
        entityOf.values().removeIf(e -> e < 0);
        for (AbstractInsnNode insn = insns.getFirst(); insn != null && !entityOf.isEmpty(); insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ILOAD || insn.getNext() == null) continue;
            int op = insn.getNext().getOpcode();
            if (op == Opcodes.I2B || op >= Opcodes.IALOAD && op <= Opcodes.SALOAD) entityOf.remove(((VarInsnNode) insn).var);
        }
        if (entityOf.isEmpty()) return 0;
        int n = 0;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ILOAD || !entityOf.containsKey(((VarInsnNode) insn).var)) continue;
            AbstractInsnNode test = insn.getNext(), jump = test == null ? null : test.getNext();
            if (test == null) break;
            InsnList bound = new InsnList();
            bound.add(new VarInsnNode(Opcodes.ALOAD, entityOf.get(((VarInsnNode) insn).var)));
            if (test.getOpcode() >= Opcodes.IFLT && test.getOpcode() <= Opcodes.IFLE) {
                bound.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "bottom", "(L" + receiverType + ";)I", false));
                insns.insert(insn, bound);
                ((JumpInsnNode) test).setOpcode(test.getOpcode() - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                insn = test;
            } else if (jump != null && test.getOpcode() == Opcodes.ICONST_1 && (jump.getOpcode() == Opcodes.IF_ICMPLT || jump.getOpcode() == Opcodes.IF_ICMPGE)) {
                bound.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "bottom", "(L" + receiverType + ";)I", false));
                bound.add(new org.objectweb.asm.tree.InsnNode(Opcodes.IADD));
                insns.insert(test, bound);
                insn = jump;
            } else if (jump != null && test.getOpcode() == Opcodes.SIPUSH && jump.getOpcode() >= Opcodes.IF_ICMPLT && jump.getOpcode() <= Opcodes.IF_ICMPLE
                    && (((IntInsnNode) test).operand == 256 || ((IntInsnNode) test).operand == 255)) {
                bound.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper, ((IntInsnNode) test).operand == 256 ? "top" : "lastY", "(L" + receiverType + ";)I", false));
                insns.insert(test, bound);
                insns.remove(test);
                insn = jump;
            } else {
                continue;
            }
            n++;
        }
        if (n > 0) m.maxStack += 2;
        return n;
    }

    /** The variable of the entity whose height, with a constant added or not, was floored into the value on the stack after {@code last}; else -1. */
    private static int flooredEntity(AbstractInsnNode last, java.util.function.Predicate<AbstractInsnNode> readsHeight) {
        if (!(last instanceof MethodInsnNode floor) || floor.getOpcode() != Opcodes.INVOKESTATIC || !floor.desc.equals("(D)I")
                || !floor.name.startsWith("floor") && !floor.name.equals("func_76128_c")) return -1;
        AbstractInsnNode p = floor.getPrevious();
        if (p != null && (p.getOpcode() == Opcodes.DADD || p.getOpcode() == Opcodes.DSUB) && p.getPrevious() != null
                && (p.getPrevious().getOpcode() == Opcodes.LDC || p.getPrevious().getOpcode() == Opcodes.DCONST_1)) p = p.getPrevious().getPrevious();
        if (p == null || !readsHeight.test(p)) return -1;
        return p.getPrevious() instanceof VarInsnNode e && e.getOpcode() == Opcodes.ALOAD ? e.var : -1;
    }

    /**
     * The same void threshold on the height of {@code entity.getPosition(partialTicks)}, the camera's position vector: Starminer's burning
     * screen draws its red gradient when {@code player.getPosition(f).yCoord < -20.0} (the re-entry from space; 1.7.10 below y=-20 was
     * void), which on a modern overworld is the ordinary ground of a flat world at y=-61 (#106). The height is read into a local once
     * ({@code getPosition(F); getfield yCoord; dstore n}); where that local is compared with a constant between -64 and 0 the constant becomes
     * {@code BuildHeight.shiftBottomView(constant)}, shifted by the viewing world's real bottom (the constant itself where the world keeps
     * 1.7.10's range or no client world is up). Only locals whose every store is that read.
     */
    private static int voidViewY(MethodNode m) {
        java.util.Map<Integer, Boolean> viewSlots = new java.util.HashMap<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DSTORE) continue;
            int slot = ((VarInsnNode) insn).var;
            boolean fromView = insn.getPrevious() instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.name.equals("yCoord") && f.desc.equals("D")
                    && f.getPrevious() instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKEVIRTUAL && c.name.equals("getPosition") && c.desc.startsWith("(F)L") && c.desc.endsWith("/Vec3;");
            viewSlots.merge(slot, fromView, (x, y) -> x && y);
        }
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DLOAD || !Boolean.TRUE.equals(viewSlots.get(((VarInsnNode) insn).var))) continue;
            AbstractInsnNode constant = insn.getNext();
            double d;
            if (constant instanceof LdcInsnNode ldc && ldc.cst instanceof Double dd) d = dd;
            else if (constant != null && constant.getOpcode() == Opcodes.DCONST_0) d = 0.0D;
            else continue;
            if (d > 0.0D || d < -64.0D) continue;
            AbstractInsnNode cmp = constant.getNext();
            if (cmp == null || (cmp.getOpcode() != Opcodes.DCMPL && cmp.getOpcode() != Opcodes.DCMPG)) continue;
            AbstractInsnNode jump = cmp.getNext();
            if (jump == null || (jump.getOpcode() != Opcodes.IFLT && jump.getOpcode() != Opcodes.IFLE
                    && jump.getOpcode() != Opcodes.IFGT && jump.getOpcode() != Opcodes.IFGE)) continue;
            InsnList replacement = new InsnList();
            replacement.add(new LdcInsnNode(d));
            replacement.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "shiftBottomView", "(D)D", false));
            m.instructions.insert(constant, replacement);
            m.instructions.remove(constant);
            insn = jump;
            n++;
        }
        return n;
    }

    /**
     * The same thresholds in a mod for Minecraft 1.17.1 or older on the in-place pipeline: the height is {@code getY()}, or the field {@code y} up to
     * 1.14.4. The helper answers 0 for a receiver without a level (a vector's {@code y}), so the number stays there.
     */
    static int voidHeightsModern(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions != null) n += voidPosY(m, BuildHeightRewriter::readsModernY, PosHeightChecks.HELPER_1165, "java/lang/Object")
                    + blockOfEntityY(m, BuildHeightRewriter::readsModernY, PosHeightChecks.HELPER_1165, "java/lang/Object");
        }
        return n;
    }

    private static boolean readsModernY(AbstractInsnNode insn) {
        if (insn instanceof MethodInsnNode c) return c.getOpcode() == Opcodes.INVOKEVIRTUAL && c.name.equals("getY") && c.desc.equals("()D");
        return insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.equals("D") && (f.name.equals("y") || f.name.equals("posY"));
    }

    /** A read of an entity's height: the field, or (once the linker made it a virtual field) its {@code mcc$get$} accessor. */
    private static boolean readsEntityY(AbstractInsnNode insn) {
        String name;
        if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.equals("D")) name = f.name;
        else if (insn instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESTATIC && c.name.startsWith("mcc$get$") && c.desc.endsWith(")D")) {
            name = c.name.substring("mcc$get$".length());
        } else return false;
        return name.equals("posY") || name.equals("prevPosY") || name.equals("lastTickPosY");
    }

    private static AbstractInsnNode floor(MethodNode m, AbstractInsnNode d2i) {
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "floor", "(D)I", false);
        m.instructions.set(d2i, call);
        return call;
    }

    private static InsnList helper(int worldSlot, String name, String desc) {
        InsnList l = new InsnList();
        l.add(new VarInsnNode(Opcodes.ALOAD, worldSlot));
        l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, name, desc, false));
        return l;
    }

    /** {world slot, y slot} of the first (world, double, double, double) run of parameters, or null. */
    private static int[] doubleSlots(MethodNode m, java.util.function.Predicate<String> isWorld) {
        Type[] args = Type.getArgumentTypes(m.desc);
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < args.length; i++) {
            if (i + 3 < args.length && args[i].getSort() == Type.OBJECT && args[i + 1] == Type.DOUBLE_TYPE
                    && args[i + 2] == Type.DOUBLE_TYPE && args[i + 3] == Type.DOUBLE_TYPE
                    && isWorld.test(args[i].getInternalName())) {
                return new int[] {slot, slot + 3};
            }
            slot += args[i].getSize();
        }
        return null;
    }

    /**
     * Handles {@code (World, double x, double y, double z, ...)} helpers that truncate {@code y} (or {@code y + 0.5})
     * into an {@code int} local and then test {@code yi < 0} / {@code yi > 255} or {@code (yi +- offset) < 0} / {@code > 255}.
     */
    private static int worldDoubleY(MethodNode m, int worldSlot, int doubleYSlot, String helperArg) {
        int n = 0;
        java.util.Set<Integer> yIntSlots = new java.util.HashSet<>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DLOAD || ((VarInsnNode) insn).var != doubleYSlot) continue;
            AbstractInsnNode after = insn.getNext();
            if (after != null && (after.getOpcode() == Opcodes.LDC || after.getOpcode() == Opcodes.DCONST_1)
                    && after.getNext() != null && (after.getNext().getOpcode() == Opcodes.DADD || after.getNext().getOpcode() == Opcodes.DSUB)) {
                after = after.getNext().getNext();
            }
            if (after != null && after.getOpcode() == Opcodes.D2I) {
                AbstractInsnNode floored = floor(m, after);
                n++;
                if (floored.getNext() != null && floored.getNext().getOpcode() == Opcodes.ISTORE) {
                    yIntSlots.add(((VarInsnNode) floored.getNext()).var);
                }
                insn = floored;
            }
        }
        if (yIntSlots.isEmpty()) return n;
        int boundsRewritten = 0;
        InsnList insns = m.instructions;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.ILOAD || !yIntSlots.contains(((VarInsnNode) insn).var)) continue;
            AbstractInsnNode valueEnd = insn;
            AbstractInsnNode next = insn.getNext();
            if (next != null && next.getOpcode() == Opcodes.ILOAD && next.getNext() != null
                    && (next.getNext().getOpcode() == Opcodes.IADD || next.getNext().getOpcode() == Opcodes.ISUB)) {
                valueEnd = next.getNext();
                next = valueEnd.getNext();
            }
            if (next == null) break;
            int op = next.getOpcode();
            if (op == Opcodes.IFLT || op == Opcodes.IFGE || op == Opcodes.IFLE || op == Opcodes.IFGT) {
                JumpInsnNode jump = (JumpInsnNode) next;
                insns.insert(valueEnd, helper(worldSlot, "bottom", helperArg));
                jump.setOpcode(op - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                insn = jump;
                boundsRewritten++;
            } else if (op == Opcodes.SIPUSH && (((IntInsnNode) next).operand == 256 || ((IntInsnNode) next).operand == 255)
                    && next.getNext() != null && next.getNext().getOpcode() >= Opcodes.IF_ICMPEQ && next.getNext().getOpcode() <= Opcodes.IF_ICMPLE) {
                String name = ((IntInsnNode) next).operand == 256 ? "top" : "lastY";
                AbstractInsnNode jump = next.getNext();
                insns.insert(valueEnd, helper(worldSlot, name, helperArg));
                insns.remove(next);
                insn = jump;
                boundsRewritten++;
            }
        }
        if (boundsRewritten > 0) m.maxStack += 1;
        return n + boundsRewritten;
    }

    /** {world slot, y slot} of the first (world, int, int, int) run of parameters, or null. */
    private static int[] slots(MethodNode m, java.util.function.Predicate<String> isWorld) {
        Type[] args = Type.getArgumentTypes(m.desc);
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < args.length; i++) {
            if (i + 3 < args.length && args[i].getSort() == Type.OBJECT && args[i + 1] == Type.INT_TYPE && args[i + 2] == Type.INT_TYPE
                    && args[i + 3] == Type.INT_TYPE && isWorld.test(args[i].getInternalName())) {
                return new int[] {slot, slot + 2};
            }
            slot += args[i].getSize();
        }
        return null;
    }

    private static boolean storesTo(MethodNode m, int slot) {
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) insn).var == slot) return true;
        }
        return false;
    }

    private static boolean isWorldLike(String name, String world, String access, Hierarchy hierarchy, int depth) {
        if (name == null || depth > 32) return false;
        if (name.equals(world) || name.equals(access)) return true;
        if (name.startsWith("java/")) return false;
        ClassInfo info = hierarchy.find(name);
        if (info == null) return false;
        if (isWorldLike(info.superName, world, access, hierarchy, depth + 1)) return true;
        for (String i : info.interfaces) if (isWorldLike(i, world, access, hierarchy, depth + 1)) return true;
        return false;
    }
}
