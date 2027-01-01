package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forward stage B: Minecraft 1.19 replaced {@code java.util.Random} with {@code RandomSource} in about 750 signatures (block ticks, world generation,
 * models, {@code Mth}, the {@code random} fields of entities and levels). Instead of a table row per member, this pass works on the translated class
 * (names already the host's) and converts wherever the host declares the {@code RandomSource} form of a member the mod names with {@code Random}
 * ({@code mc-members.index.gz}):
 * <ul>
 *   <li>a call: each {@code Random} argument becomes a {@code RandomSource}, a {@code Random} result is converted back;</li>
 *   <li>a field ({@code entity.random}, {@code level.random}, {@code Mth.RANDOM}): read as the {@code RandomSource} it is, converted for the mod; a write
 *       converts the other way;</li>
 *   <li>an override ({@code animateTick(..., Random)} of a block, {@code getQuads(..., Random)} of a model): the class gets the host-shaped method,
 *       which converts and calls the mod's;</li>
 *   <li>a lambda or method reference: a host functional interface ({@code SpawnPlacements.SpawnPredicate}) is called with a {@code RandomSource}, a host
 *       method ({@code Animal::checkAnimalSpawnRules}) wants one; where what the interface passes and what the method takes differ, the class gets a
 *       synthetic static method in between that converts.</li>
 * </ul>
 * Conversions go through {@code Random1182} of the runtime, whose views unwrap instead of nesting. A member the mod (or a jar of its set) declares
 * itself keeps its signature.
 */
final class Random1182Pass {
    static final String RANDOM = "Ljava/util/Random;";
    static final String SOURCE = "Lnet/minecraft/util/RandomSource;";
    static final String HELPER = "org/kylebeep/legacyconnector/v1_18_2/migrate/Random1182";
    // Object: a value 1.18.2 typed as a Random may be a Minecraft class that is a RandomSource on 1.21.1 (WorldgenRandom extended Random in 1.18.2)
    private static final String TO_SOURCE = "(Ljava/lang/Object;)" + SOURCE;
    private static final String TO_RANDOM = "(" + SOURCE + ")" + RANDOM;

    private Random1182Pass() {}

    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    /**
     * A mixin into Minecraft classes: an {@code @Inject} handler gets the target's arguments, and a target that took a {@code Random} takes a
     * {@code RandomSource} since 1.19. The handler (and a method selector that spells the descriptor) take the {@code RandomSource}, and the handler
     * converts it on entry for its own code. An {@code @Overwrite} of such a method takes the {@code RandomSource} the same way, so it still names
     * the method it replaces (and follows that method's later signature changes). Mixins into a mod's classes keep the mod's signatures.
     */
    static int injectHandlers(ClassNode node, Mc1201Hierarchy h) {
        List<String> targets = mixinTargets(node);
        if (targets.isEmpty()) return 0;
        for (String t : targets) if (!h.isMinecraft(t)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            // an @Inject's @At(target) naming a Minecraft call that took a Random (Block.animateTick in ClientLevel.doAnimateTick): the call takes a
            // RandomSource now; the handler does not receive the call's arguments, so only the selector changes
            org.objectweb.asm.tree.AnnotationNode at = annotation(m, INJECT);
            if (at != null) n += randomInAtTargets(at, h);
            // the other injectors whose handler takes no Random (an argument or a result changed at random.nextInt(n)): only the selector, as well
            if (!m.desc.contains(RANDOM)) for (String other : OTHER_INJECTORS) {
                org.objectweb.asm.tree.AnnotationNode a = annotation(m, other);
                if (a != null) n += randomInAtTargets(a, h);
            }
        }
        for (MethodNode m : node.methods) {
            // a @Redirect of a Minecraft call that took a Random (BakedModel.getQuads): the handler gets the call's values and then the target's
            // arguments, every Random of either a RandomSource now
            org.objectweb.asm.tree.AnnotationNode redirect = annotation(m, REDIRECT);
            if (redirect == null || Type.getReturnType(m.desc).getDescriptor().equals(RANDOM)) continue;
            int moved = randomInAtTargets(redirect, h);
            if (moved > 0 && m.desc.contains(RANDOM)) moved += takeSource(m);
            n += moved;
        }
        for (MethodNode m : node.methods) {
            if (!m.desc.contains(RANDOM)) continue;
            org.objectweb.asm.tree.AnnotationNode inject = annotation(m, INJECT);
            boolean overwrite = annotation(m, OVERWRITE) != null;
            if (overwrite) {
                if (!Type.getReturnType(m.desc).getDescriptor().equals(RANDOM)) n += takeSource(m);
                continue;
            }
            if (!m.desc.contains("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo")) continue;
            if (inject == null) continue;
            if (inject.values != null) for (int i = 0; i + 1 < inject.values.size(); i += 2) {
                if ("method".equals(inject.values.get(i)) && inject.values.get(i + 1) instanceof List<?> l) {
                    @SuppressWarnings("unchecked") List<Object> list = (List<Object>) l;
                    for (int k = 0; k < list.size(); k++) if (list.get(k) instanceof String sel) list.set(k, sel.replace(RANDOM, SOURCE));
                }
            }
            n += takeSource(m);
        }
        return n;
    }

    private static final List<String> OTHER_INJECTORS = List.of("Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;", "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;");
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /**
     * A mixin's {@code @Shadow} of a Minecraft {@code Random} field ({@code BlockRenderDispatcher.random}, {@code WanderingTraderSpawner.random}): the
     * field is a {@code RandomSource} since 1.19, so the shadow takes that type and the mixin's reads and writes of it convert (Mixin would not find
     * the field under the old type and drop the whole class).
     */
    static int shadowRandoms(ClassNode node, Mc1201Hierarchy h) {
        List<String> targets = mixinTargets(node);
        if (targets.isEmpty()) return 0;
        for (String t : targets) if (!h.isMinecraft(t)) return 0;
        java.util.Set<String> retyped = new java.util.HashSet<>();
        for (org.objectweb.asm.tree.FieldNode f : node.fields) {
            if (!RANDOM.equals(f.desc) || !shadow(f)) continue;
            boolean everywhere = true;
            for (String t : targets) everywhere &= hostDeclaring(t, f.name + ":" + SOURCE, true, h) != null;
            if (!everywhere) continue;
            f.desc = SOURCE;
            f.signature = null;
            retyped.add(f.name);
        }
        if (retyped.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof FieldInsnNode f) || !f.owner.equals(node.name) || !RANDOM.equals(f.desc) || !retyped.contains(f.name)) continue;
                int op = f.getOpcode();
                if (op == Opcodes.GETFIELD || op == Opcodes.GETSTATIC) {
                    m.instructions.insert(f, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
                } else {
                    m.instructions.insertBefore(f, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
                }
                f.desc = SOURCE;
                m.maxStack += 1;
                n++;
            }
        }
        return n + retyped.size();
    }

    private static boolean shadow(org.objectweb.asm.tree.FieldNode f) {
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(f.invisibleAnnotations, f.visibleAnnotations)) {
            if (list != null) for (org.objectweb.asm.tree.AnnotationNode a : list) if (SHADOW.equals(a.desc)) return true;
        }
        return false;
    }

    /** {@code m}'s {@code Random} parameters become {@code RandomSource}s, each converted back into its slot on entry for the method's own code. */
    private static int takeSource(MethodNode m) {
        Type[] args = Type.getArgumentTypes(m.desc);
        InsnList head = new InsnList();
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type a : args) {
            if (a.getDescriptor().equals(RANDOM)) {
                head.add(new VarInsnNode(Opcodes.ALOAD, slot));
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
                head.add(new VarInsnNode(Opcodes.ASTORE, slot));
            }
            slot += a.getSize();
        }
        m.desc = m.desc.replace(RANDOM, SOURCE);
        m.signature = null;
        if (m.instructions != null && m.instructions.size() > 0) m.instructions.insert(head);
        m.maxStack = Math.max(m.maxStack, 1);
        return 1;
    }

    /** The {@code target} strings of an injector's {@code @At}s: a Minecraft owner's descriptor takes a {@code RandomSource}. */
    private static int randomInAtTargets(org.objectweb.asm.tree.AnnotationNode inject, Mc1201Hierarchy h) {
        if (inject.values == null) return 0;
        int n = 0;
        for (int i = 0; i + 1 < inject.values.size(); i += 2) {
            if (!"at".equals(inject.values.get(i))) continue;
            Object v = inject.values.get(i + 1);
            List<?> ats = v instanceof List<?> l ? l : List.of(v);
            for (Object o : ats) {
                if (!(o instanceof org.objectweb.asm.tree.AnnotationNode a) || a.values == null) continue;
                for (int k = 0; k + 1 < a.values.size(); k += 2) {
                    if (!"target".equals(a.values.get(k)) || !(a.values.get(k + 1) instanceof String t) || !t.contains(RANDOM)) continue;
                    int semi = t.indexOf(';');
                    String owner = t.startsWith("L") && semi > 0 ? t.substring(1, semi) : null;
                    // the Random's own call too (the chicken's random.nextFloat()): the target's method draws from a RandomSource
                    if (owner == null || !t.startsWith(RANDOM) && !h.isMinecraft(owner)) continue;
                    a.values.set(k + 1, t.replace(RANDOM, SOURCE));
                    n++;
                }
            }
        }
        return n;
    }

    private static List<String> mixinTargets(ClassNode node) {
        org.objectweb.asm.tree.AnnotationNode mixin = null;
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list != null) for (org.objectweb.asm.tree.AnnotationNode a : list) if (MIXIN.equals(a.desc)) mixin = a;
        }
        List<String> out = new ArrayList<>();
        if (mixin == null || mixin.values == null) return out;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!(mixin.values.get(i + 1) instanceof List<?> l)) continue;
            for (Object o : l) {
                if (o instanceof Type t) out.add(t.getInternalName());
                else if (o instanceof String str) out.add(str.replace('.', '/'));
            }
        }
        return out;
    }

    private static org.objectweb.asm.tree.AnnotationNode annotation(MethodNode m, String desc) {
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list != null) for (org.objectweb.asm.tree.AnnotationNode a : list) if (desc.equals(a.desc)) return a;
        }
        return null;
    }

    /** Converts one class; returns the number of calls, field accesses and bridges changed or added. */
    static int apply(ClassNode node, Mc1201Hierarchy h) {
        return apply(node, h, java.util.Set.of());
    }

    /**
     * {@code rewritten}: call keys ({@code owner.name+desc}, host names) that a stage's call table rewrites (a RandomSource method 1.21.1 changed
     * again, {@code ItemStack.hurt}): a call converted to that form reaches the row as if the host declared it.
     */
    static int apply(ClassNode node, Mc1201Hierarchy h, java.util.Set<String> rewritten) {
        return apply(node, h, rewritten, null);
    }

    /**
     * {@code tables}: the jar's composed tables, whose member renames run after this pass ({@code ChangeOverTimeBlock.onRandomTick} is
     * {@code changeOverTime} in 1.21.1): a call reaches the host method under its later name too. Null: no renames.
     */
    static int apply(ClassNode node, Mc1201Hierarchy h, java.util.Set<String> rewritten, Mc1201Tables tables) {
        int n = injectHandlers(node, h) + shadowRandoms(node, h) + spawnPredicates(node);
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; ) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof MethodInsnNode call && call.desc.contains(RANDOM)) {
                    if (convertCall(m, call, h, rewritten, tables)) n++;
                } else if (insn instanceof FieldInsnNode f && f.desc.equals(RANDOM)) {
                    if (convertField(m, f, h)) n++;
                } else if (insn instanceof InvokeDynamicInsnNode indy && lambda(indy)) {
                    if (convertLambda(node, indy, h, added)) n++;
                } else if (insn instanceof TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST && cast.desc.equals("java/util/Random") && supplied(cast)) {
                    m.instructions.set(cast, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "supplied", "(Ljava/lang/Object;)" + RANDOM, false));
                    n++;
                }
                insn = next;
            }
        }
        node.methods.addAll(added);
        n += bridges(node, h, tables);
        return n;
    }

    private static final String SPAWN_PREDICATE = "net/minecraft/world/entity/SpawnPlacements$SpawnPredicate";
    private static final String LEVEL = "Lnet/minecraft/world/level/LevelAccessor;";
    private static final String SERVER_LEVEL = "Lnet/minecraft/world/level/ServerLevelAccessor;";
    /** 1.14.4's and 1.15.2's {@code SpawnPredicate.test}, in the host's names; 1.16.2 gave it the server's level. */
    private static final String OLD_TEST = "(Lnet/minecraft/world/entity/EntityType;" + LEVEL
            + "Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/core/BlockPos;" + RANDOM + ")Z";

    /**
     * A spawn predicate written before 1.16.2 takes a {@code LevelAccessor} where the host's takes a {@code ServerLevelAccessor}: without this its
     * {@code Random} finds no host method either, and the first spawn check throws {@code AbstractMethodError} inside chunk generation. A lambda or
     * method reference gets the host's level type (its implementation takes the wider one still); a class that implements the interface gets the
     * method of that type, which the {@code Random} bridge then turns into the host's.
     */
    private static int spawnPredicates(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof InvokeDynamicInsnNode indy && lambda(indy) && indy.name.equals("test")
                        && Type.getReturnType(indy.desc).getDescriptor().equals("L" + SPAWN_PREDICATE + ";")
                        && ((Type) indy.bsmArgs[0]).getDescriptor().equals(OLD_TEST)) {
                    indy.bsmArgs[0] = Type.getMethodType(OLD_TEST.replace(LEVEL, SERVER_LEVEL));
                    indy.bsmArgs[2] = Type.getMethodType(((Type) indy.bsmArgs[2]).getDescriptor().replace(LEVEL, SERVER_LEVEL));
                    n++;
                }
            }
        }
        if ((node.access & Opcodes.ACC_INTERFACE) == 0 && node.interfaces != null && node.interfaces.contains(SPAWN_PREDICATE)) {
            String newDesc = OLD_TEST.replace(LEVEL, SERVER_LEVEL);
            if (declares(node, "test", OLD_TEST) && !declares(node, "test", newDesc)) {
                MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "test", newDesc, null, null);
                int slot = 0;
                b.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot++));
                for (int i = 0; i < 5; i++) b.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot++));
                b.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "test", OLD_TEST, false));
                b.instructions.add(new InsnNode(Opcodes.IRETURN));
                b.maxLocals = slot;
                b.maxStack = slot;
                node.methods.add(b);
                n++;
            }
        }
        return n;
    }

    /** The cast of what a {@code Supplier<Random>} answered: a renderer's supplier gives a {@code RandomSource}, and no descriptor says so. */
    private static boolean supplied(TypeInsnNode cast) {
        AbstractInsnNode before = cast.getPrevious();
        while (before != null && before.getOpcode() < 0) before = before.getPrevious();
        return before instanceof MethodInsnNode get && get.owner.equals("java/util/function/Supplier") && get.name.equals("get");
    }

    private static boolean lambda(InvokeDynamicInsnNode indy) {
        return indy.bsm != null && indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") && indy.bsmArgs.length >= 3
                && indy.bsmArgs[0] instanceof Type && indy.bsmArgs[1] instanceof Handle && indy.bsmArgs[2] instanceof Type;
    }

    /**
     * A lambda or method reference whose interface or implementation names {@code Random} where the host has {@code RandomSource}: the interface's
     * types follow the host interface, the implementation the host method, and a synthetic static method converts between them where they differ.
     */
    private static boolean convertLambda(ClassNode node, InvokeDynamicInsnNode indy, Mc1201Hierarchy h, List<MethodNode> added) {
        Type sam = (Type) indy.bsmArgs[0];
        Handle impl = (Handle) indy.bsmArgs[1];
        Type inst = (Type) indy.bsmArgs[2];
        if (!sam.getDescriptor().contains(RANDOM) && !impl.getDesc().contains(RANDOM)) return false;
        String iface = Type.getReturnType(indy.desc).getInternalName();
        boolean hostSam = sam.getDescriptor().contains(RANDOM) && h.declaredIn(iface, indy.name, sam.getDescriptor()) != Mc1201Hierarchy.Origin.MOD
                && hostDeclaring(iface, indy.name + sam.getDescriptor().replace(RANDOM, SOURCE), false, h) != null;
        String implDesc = impl.getDesc();
        boolean hostImpl = implDesc.contains(RANDOM) && h.declaredIn(impl.getOwner(), impl.getName(), implDesc) != Mc1201Hierarchy.Origin.MOD
                && hostDeclaring(impl.getOwner(), impl.getName() + implDesc.replace(RANDOM, SOURCE), false, h) != null;
        if (!hostSam && !hostImpl) return false;
        Type newSam = hostSam ? Type.getMethodType(sam.getDescriptor().replace(RANDOM, SOURCE)) : sam;
        Type newInst = hostSam ? Type.getMethodType(inst.getDescriptor().replace(RANDOM, SOURCE)) : inst;
        String target = hostImpl ? implDesc.replace(RANDOM, SOURCE) : implDesc;
        // what the factory passes: the captured values, then the interface method's arguments (as instantiated)
        List<Type> given = new ArrayList<>(List.of(Type.getArgumentTypes(indy.desc)));
        given.addAll(List.of(newInst.getArgumentTypes()));
        int kind = impl.getTag();
        boolean instance = kind == Opcodes.H_INVOKEVIRTUAL || kind == Opcodes.H_INVOKEINTERFACE || kind == Opcodes.H_INVOKESPECIAL;
        List<Type> wanted = new ArrayList<>();
        if (instance) wanted.add(Type.getObjectType(impl.getOwner()));
        wanted.addAll(List.of(Type.getArgumentTypes(target)));
        Type wantedRet = kind == Opcodes.H_NEWINVOKESPECIAL ? Type.getObjectType(impl.getOwner()) : Type.getReturnType(target);
        Type givenRet = newInst.getReturnType();
        if (given.size() != wanted.size()) return false;
        boolean differs = !wantedRet.equals(givenRet) && pair(wantedRet, givenRet);
        for (int i = 0; i < given.size(); i++) {
            Type g = given.get(i), w = wanted.get(i);
            if (g.equals(w)) continue;
            if (pair(g, w)) differs = true;
            else if (g.getSort() < Type.ARRAY || w.getSort() < Type.ARRAY) return false; // primitives and boxing: left to the factory as they were
        }
        if (!wantedRet.equals(givenRet) && !pair(wantedRet, givenRet) && givenRet.getSort() != Type.VOID
                && (wantedRet.getSort() < Type.ARRAY || givenRet.getSort() < Type.ARRAY)) return false;
        Handle newImpl = new Handle(kind, impl.getOwner(), impl.getName(), target, impl.isInterface());
        if (differs) {
            // the synthetic method in between: takes what the factory passes, converts, calls the implementation
            String desc = Type.getMethodDescriptor(givenRet, given.toArray(new Type[0]));
            String name = "lambda$random1182$" + added.size();
            for (int i = added.size(); declares(node, name, desc) || declares(added, name, desc); i++) name = "lambda$random1182$" + i;
            MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
            InsnList il = b.instructions;
            if (kind == Opcodes.H_NEWINVOKESPECIAL) {
                il.add(new TypeInsnNode(Opcodes.NEW, impl.getOwner()));
                il.add(new InsnNode(Opcodes.DUP));
            }
            int slot = 0;
            for (int i = 0; i < given.size(); i++) {
                Type g = given.get(i), w = wanted.get(i);
                il.add(new VarInsnNode(g.getOpcode(Opcodes.ILOAD), slot));
                slot += g.getSize();
                if (g.getDescriptor().equals(SOURCE) && w.getDescriptor().equals(RANDOM)) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
                else if (g.getDescriptor().equals(RANDOM) && w.getDescriptor().equals(SOURCE)) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
                else if (!g.equals(w) && w.getSort() >= Type.ARRAY) il.add(new TypeInsnNode(Opcodes.CHECKCAST, w.getInternalName()));
            }
            int op = switch (kind) {
                case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
                case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
                case Opcodes.H_INVOKESPECIAL, Opcodes.H_NEWINVOKESPECIAL -> Opcodes.INVOKESPECIAL;
                default -> Opcodes.INVOKEVIRTUAL;
            };
            il.add(new MethodInsnNode(op, impl.getOwner(), impl.getName(), target, impl.isInterface()));
            if (givenRet.getSort() == Type.VOID) {
                if (wantedRet.getSort() != Type.VOID) il.add(new InsnNode(wantedRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            } else if (wantedRet.getDescriptor().equals(RANDOM) && givenRet.getDescriptor().equals(SOURCE)) {
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
            } else if (wantedRet.getDescriptor().equals(SOURCE) && givenRet.getDescriptor().equals(RANDOM)) {
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
            } else if (!wantedRet.equals(givenRet)) {
                il.add(new TypeInsnNode(Opcodes.CHECKCAST, givenRet.getInternalName()));
            }
            il.add(new InsnNode(givenRet.getOpcode(Opcodes.IRETURN)));
            b.maxLocals = slot;
            b.maxStack = slot + 3;
            added.add(b);
            newImpl = new Handle(Opcodes.H_INVOKESTATIC, node.name, name, desc, (node.access & Opcodes.ACC_INTERFACE) != 0);
        }
        indy.bsmArgs[0] = newSam;
        indy.bsmArgs[1] = newImpl;
        indy.bsmArgs[2] = newInst;
        return true;
    }

    /** Random and RandomSource, either way round. */
    private static boolean pair(Type a, Type b) {
        String x = a.getDescriptor(), y = b.getDescriptor();
        return x.equals(RANDOM) && y.equals(SOURCE) || x.equals(SOURCE) && y.equals(RANDOM);
    }

    /** The host class on the way up from {@code owner} that declares {@code nameAndDesc} (a method {@code name+desc} or a field {@code name:desc}), or null. */
    private static String hostDeclaring(String owner, String nameAndDesc, boolean field, Mc1201Hierarchy h) {
        for (String a : h.minecraftAncestors(owner)) {
            McMembers1201.Members members = McMembers1201.get(a);
            if (members != null && (field ? members.fields() : members.methods()).contains(nameAndDesc)) return a;
        }
        return null;
    }

    private static boolean convertCall(MethodNode m, MethodInsnNode call, Mc1201Hierarchy h, java.util.Set<String> rewritten, Mc1201Tables tables) {
        if (call.owner.startsWith("[") || call.owner.equals("java/util/Random")) return false;
        String newDesc = call.desc.replace(RANDOM, SOURCE);
        if (h.declaredIn(call.owner, call.name, call.desc) == Mc1201Hierarchy.Origin.MOD) return false;
        if (hostDeclaring(call.owner, call.name + newDesc, false, h) == null && !rewrittenOnTheWayUp(call.owner, call.name + newDesc, h, rewritten)
                && !renamedOnTheWayUp(call.owner, call.name, newDesc, h, tables)) return false;
        Type[] args = Type.getArgumentTypes(call.desc);
        int randoms = 0;
        for (Type t : args) if (t.getDescriptor().equals(RANDOM)) randoms++;
        if (randoms == 1 && args[args.length - 1].getDescriptor().equals(RANDOM)) {
            // the usual case (Mth.nextInt(random, a, b) excepted): the Random is on top of the stack
            m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
        } else if (randoms > 0) {
            // park the arguments in fresh locals, then push them back converted
            int[] slot = new int[args.length];
            int next = m.maxLocals;
            for (int i = 0; i < args.length; i++) {
                slot[i] = next;
                next += args[i].getSize();
            }
            InsnList il = new InsnList();
            for (int i = args.length - 1; i >= 0; i--) il.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slot[i]));
            for (int i = 0; i < args.length; i++) {
                il.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot[i]));
                if (args[i].getDescriptor().equals(RANDOM)) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
            }
            m.instructions.insertBefore(call, il);
            m.maxLocals = next;
        }
        if (Type.getReturnType(call.desc).getDescriptor().equals(RANDOM)) {
            m.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
        }
        call.desc = newDesc;
        m.maxStack += 2;
        return true;
    }

    /** A host class on the way up whose method of that descriptor a later member rename gives the call ({@code tables} may be null). */
    private static boolean renamedOnTheWayUp(String owner, String name, String desc, Mc1201Hierarchy h, Mc1201Tables tables) {
        if (tables == null) return false;
        for (String a : h.minecraftAncestors(owner)) {
            String renamed = tables.renamedMember(a, name, desc);
            if (renamed.equals(name)) continue;
            McMembers1201.Members members = McMembers1201.get(a);
            if (members != null && members.methods().contains(renamed + desc)) return true;
        }
        return false;
    }

    private static boolean rewrittenOnTheWayUp(String owner, String nameAndDesc, Mc1201Hierarchy h, java.util.Set<String> rewritten) {
        if (rewritten.isEmpty()) return false;
        for (String a : h.minecraftAncestors(owner)) if (rewritten.contains(a + "." + nameAndDesc)) return true;
        return false;
    }

    private static boolean convertField(MethodNode m, FieldInsnNode f, Mc1201Hierarchy h) {
        if (h.declaredByModOrPeer(f.owner, f.name, f.desc)) return false;
        if (hostDeclaring(f.owner, f.name + ":" + SOURCE, true, h) == null) return false;
        int op = f.getOpcode();
        if (op == Opcodes.GETFIELD || op == Opcodes.GETSTATIC) {
            m.instructions.insert(f, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
        } else {
            m.instructions.insertBefore(f, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
        }
        f.desc = SOURCE;
        m.maxStack += 1;
        return true;
    }

    /**
     * Host-shaped methods for the mod's overrides that still take (or answer) {@code Random}: where the host declares the {@code RandomSource}
     * form, or where a later stage's bridge row starts from it (1.19.2's {@code FoliagePlacer.createFoliage} took a setter 1.20 replaced: the
     * {@code RandomSource} form is what that row turns into 1.21.1's).
     */
    private static int bridges(ClassNode node, Mc1201Hierarchy h, Mc1201Tables tables) {
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC)) != 0 || m.name.startsWith("<") || !m.desc.contains(RANDOM)) continue;
            String newDesc = m.desc.replace(RANDOM, SOURCE);
            if (declares(node, m.name, newDesc) || declares(added, m.name, newDesc)) continue;
            if (hostDeclaring(node.name, m.name + newDesc, false, h) == null && !bridgedOnTheWayUp(node.name, m.name, newDesc, h, tables)) continue;
            int access = (m.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_SYNTHETIC;
            if (access == Opcodes.ACC_SYNTHETIC) access |= Opcodes.ACC_PUBLIC;
            MethodNode b = new MethodNode(access, m.name, newDesc, null, m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
            InsnList il = b.instructions;
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int slot = 1;
            for (Type t : Type.getArgumentTypes(newDesc)) {
                il.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
                if (t.getDescriptor().equals(SOURCE)) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "random", TO_RANDOM, false));
                slot += t.getSize();
            }
            il.add(new MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, node.name, m.name, m.desc, itf));
            Type ret = Type.getReturnType(m.desc);
            if (ret.getDescriptor().equals(RANDOM)) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "source", TO_SOURCE, false));
            il.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
            b.maxLocals = slot;
            b.maxStack = slot + 2;
            added.add(b);
        }
        node.methods.addAll(added);
        return added.size();
    }

    /** A bridge row of the jar's tables on a Minecraft class on the way up whose old form is {@code name+desc} ({@code tables} may be null). */
    private static boolean bridgedOnTheWayUp(String owner, String name, String desc, Mc1201Hierarchy h, Mc1201Tables tables) {
        if (tables == null || tables.bridges.isEmpty()) return false;
        List<String> ancestors = h.minecraftAncestors(owner);
        for (Mc1201Tables.Bridge b : tables.bridges) {
            if (b.oldName().equals(name) && b.oldDesc().equals(desc) && ancestors.contains(b.owner())) return true;
        }
        return false;
    }

    private static boolean declares(ClassNode node, String name, String desc) {
        return declares(node.methods, name, desc);
    }

    private static boolean declares(List<MethodNode> methods, String name, String desc) {
        for (MethodNode m : methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
        return false;
    }
}
