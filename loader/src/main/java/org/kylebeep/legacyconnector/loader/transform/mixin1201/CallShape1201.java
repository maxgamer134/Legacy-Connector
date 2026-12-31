package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A {@code @WrapOperation} or {@code @Redirect} of a call that 1.21.1 makes on another receiver with other operands ({@code W} rows of
 * {@code mixin-targets.tsv}): 1.19.2 drew GUI text with {@code font.drawShadow(poseStack, text, x, y, color)}, 1.21.1 with
 * {@code graphics.drawString(font, text, x, y, color)}. The handler gets a wrapper of the new call's shape that rebuilds the old operands and, for
 * {@code @WrapOperation}, an {@code Operation} taking the old operands that calls the new one; the injector annotation moves to the wrapper.
 *
 * <pre>
 * W  oldOwner  name  oldDesc  newOwner  newName  newDesc  operands  operation
 * </pre>
 * Both calls are instance calls: the operands are the receiver, then the arguments. {@code operands}: one token per old operand, an index into the new
 * operands or {@code Helper.method@N[+M]} (a static helper of the migrate package taking those new operands; {@code Helper.method@}: taking none, a value the
 * new call no longer takes, such as a fresh pose stack). {@code operation}: {@code Helper.method@N...}, a static helper taking the wrapper's
 * {@code Operation} and the new operands N (comma free, joined by '+') and answering an {@code Operation} of the old operands. A MixinExtras
 * {@code @WrapWithCondition} of a call returning nothing needs no operation: its wrapper answers what the handler answers (whether the call is made).
 * The token {@code this} is the target instance, for an old call a class made on itself (a 1.19.2 screen's own {@code renderTooltip}).
 * An operand index may also widen a new operand to {@code Object} where the old call took one. A {@code @Redirect} of an old call returning nothing
 * whose new call answers its receiver (a fluent {@code accept}) returns the receiver. A 10th column {@code in=name} limits the row to injectors into
 * methods of that name: the old call may still be made elsewhere ({@code Consumer.accept} is still {@code ServerEntity}'s broadcast). The 10th column
 * holds comma separated flags: {@code in=name} (several names: {@code in=a+b}), and {@code static}: the new call is a static one, its operands are its arguments alone (1.21.1's
 * {@code Potion.getName(potion, prefix)} for 1.20.1's {@code potion.getName(prefix)}), and {@code ret=Helper.method}: the handler's value, of the old
 * call's meaning, is turned into the new call's ({@code (Object) -> Object}; 1.20.1's {@code Optional<Recipe>} of {@code getRecipeFor} is an
 * {@code Optional<RecipeHolder>} in 1.21.1, the same descriptor). A handler may also take arguments of the method it injects into after the operands
 * and the {@code Operation} (MixinExtras), or after the operands of a {@code @Redirect} (Mixin): the wrapper takes and passes them on.
 * <p>
 * A {@code @Redirect} (or a {@code @WrapOperation}, when the row has an operation) whose answer means something else in the new call has the flag {@code combine=Helper.method}: {@code (old value, new operands...) ->
 * new value} (1.16's reach distance is part of 1.21.1's {@code canInteractWithBlock(pos, slack)}). {@code ord=a:b[+c:d]}: the new call is made only where
 * the old one was the {@code a}-th in the method, and there it is the {@code b}-th of its own; a hook without one of those ordinals stays.
 * {@code params=type[+type]}: the first parameters of the injected method, which an operand {@code pN} names (the block position of {@code levelEvent}
 * for 1.16's {@code state.isAir(level, pos)}); not for a handler that captures parameters itself. The old call may be a field read, its descriptor then
 * is {@code :type} (1.16's {@code options.renderDistance} is {@code getEffectiveRenderDistance()}).
 * <p>
 * A {@code @ModifyArgs} handler of the old call gets its {@code Args} over the new call's ({@code OldArgs1201}): old arguments the row passes on are read
 * and written there, the ones a helper makes are only handed over, unless the row's {@code argN=Helper.method} puts the value the handler left there
 * back into the new argument it was made from. Arguments of the injected method after the {@code Args} are passed on.
 * <p>
 * A MixinExtras {@code @ModifyExpressionValue} of the old call needs no operands (column 8 may be {@code -}): the flags {@code val=Helper.method} (the new
 * call's value to the old one's meaning, {@code (newType) -> oldType}) and {@code back=Helper.method} (the handler's answer and the new call's value to
 * the value the method goes on with, {@code (oldType, newType) -> newType}) let it modify the new call's value: 1.20.1's Lure level of
 * {@code getFishingSpeedBonus(stack)} is 1.21.1's seconds of {@code getFishingTimeReduction(level, stack, entity)}.
 * The new "call" may be a field read ({@code :type}): the old field with another type.
 * <p>
 * A {@code @ModifyArg} whose old argument is only a part of a new one (a colour channel of the packed colour) needs the flag {@code argN=Helper.method}
 * (N: the old call's argument index, as {@code index} names it; {@code (newArg, answer) -> newArg}); without it such a hook does not follow the call.
 * With it the argument may also have another type, which the operand's helper makes the old one from (1.19.2's {@code RepositorySource} array).
 * <p>
 * The flag {@code oldStatic}: the old call was a static one, its operands are its arguments alone. The flag {@code ordinal=N}: only the Nth call of the
 * new target in the method stands for the old one (1.20.1's {@code EnchantmentHelper.getSweepingDamageRatio(entity)} is the second
 * {@code getAttributeValue} of {@code Player.attack}). The flag {@code unless=Helper.method@8+9}: a {@code @Redirect} or
 * {@code @WrapOperation} (a {@code @WrapWithCondition} too) is left out for a call whose named operands the helper ({@code (operands) -> boolean}) says the old game had no such thing for;
 * the new call runs, other mods' hooks of it included. A {@code ret=} helper of a primitive result is {@code (old return) -> new return}.
 */
public final class CallShape1201 {
    private static final String HELPER_PACKAGE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
    static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    static final String MODIFY_RECEIVER = "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;";
    static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    static final String OPERATION = "com/llamalad7/mixinextras/injector/wrapoperation/Operation";
    static final String MODIFY_EXPRESSION = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    static final java.util.Set<String> WRAP_WITH_CONDITION = java.util.Set.of("Lcom/llamalad7/mixinextras/injector/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;");

    /** The operand token for the instance the mixin is applied to. */
    private static final String THIS = "this";

    private CallShape1201() {}

    /** One {@code W} row. */
    public record Row(String newOwner, String newName, String newDesc, List<String> operands, String operation, String scope, boolean newStatic, String ret,
            String val, String back, java.util.Map<Integer, String> argBack, String combine, java.util.Map<Integer, Integer> ordinals, List<String> params,
            boolean oldStatic, Integer ordinal, String unless) {
        public Row(String newOwner, String newName, String newDesc, List<String> operands, String operation, String scope) {
            this(newOwner, newName, newDesc, operands, operation, scope, false, null);
        }

        public Row(String newOwner, String newName, String newDesc, List<String> operands, String operation, String scope, boolean newStatic, String ret) {
            this(newOwner, newName, newDesc, operands, operation, scope, newStatic, ret, null, null, java.util.Map.of(), null, java.util.Map.of(), List.of(), false, null, null);
        }

        public Row(String newOwner, String newName, String newDesc, List<String> operands, String operation, String scope, boolean newStatic) {
            this(newOwner, newName, newDesc, operands, operation, scope, newStatic, null);
        }

        /** The same call with parameters added: the old operands are new ones, at the places {@code operands} names; no table row, see {@link #KEPT}. */
        static Row gained(String owner, String name, String newDesc, List<String> operands, boolean isStatic) {
            return new Row(owner, name, newDesc, operands, KEPT, null, isStatic, null, null, null, java.util.Map.of(), null, java.util.Map.of(), List.of(), isStatic, null, null);
        }

        /**
         * The same call with a game object passed or answered in a {@code Holder} now ({@link #HELD}); no table row. {@code operands}: the place of an old
         * operand, or {@link #HELD_VALUE}{@code @place} for a held one. {@code heldAnswer}: the call answers a holder where the old one answered the object.
         */
        static Row held(String owner, String name, String newDesc, List<String> operands, boolean isStatic, boolean heldAnswer) {
            java.util.Map<Integer, String> back = new java.util.HashMap<>();
            int receiver = isStatic ? 0 : 1;
            for (int i = receiver; i < operands.size(); i++) if (operands.get(i).indexOf('@') > 0) back.put(i - receiver, "HeldCalls1201.replaced");
            return new Row(owner, name, newDesc, operands, HELD, null, isStatic, null, heldAnswer ? HELD_VALUE : null, heldAnswer ? "HeldCalls1201.answered" : null,
                    java.util.Map.copyOf(back), null, java.util.Map.of(), List.of(), isStatic, null, null);
        }

        /** The {@code @At} target string of the new call; a constructor that answers its class is a {@code NEW} point, named by its descriptor. */
        public String target() {
            if (newName.equals("<init>") && !newDesc.endsWith(")V")) return newDesc;
            return "L" + newOwner + ";" + newName + newDesc;
        }
    }

    /** Operation of a call that only gained parameters: the old operands go back to their places among the new ones, which stay what the game passed. */
    private static final String KEPT = "kept";
    /** Operation of a call that passes or answers a game object in a {@code Holder} now ({@link Row#held}). */
    private static final String HELD = "held";
    /** The object in a holder, as the type the handler knows. */
    static final String HELD_VALUE = "HeldCalls1201.value";
    static final Type HOLDER = Type.getObjectType("net/minecraft/core/Holder");

    /**
     * One {@code X} row: a {@code @Redirect} of an {@code instanceof} test ({@code (Object, Class) -> boolean}, found by the call it follows,
     * {@code @At(INVOKE, shift = AFTER)}) that 1.21.1 replaced with a call: 1.16's {@code Player.attack} swept when the held item was a
     * {@code SwordItem}, 1.21.1 when the stack can perform NeoForge's {@code SWORD_SWEEP}. The handler is called from a wrapper of the new call with
     * what the old test saw ({@code object}: {@code Helper.method@N} of new operand N) and the old class, and {@code combine} answers the new call's
     * value from the handler's answer and the new operands ({@code (Z, operands...) -> new return}).
     */
    public record InstanceofRow(String type, String newOwner, String newName, String newDesc, String object, String combine, String flags) {
        public String target() {
            return "L" + newOwner + ";" + newName + newDesc;
        }
    }

    /** Moves a redirected {@code instanceof}'s annotation of {@code handler} to a wrapper of the row's new call; true when done. */
    public static boolean wrapInstanceof(ClassNode node, MethodNode handler, AnnotationNode annotation, InstanceofRow row) {
        if (!REDIRECT.equals(annotation.desc)) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length != 2 || !ha[0].getDescriptor().equals("Ljava/lang/Object;") || !ha[1].getDescriptor().equals("Ljava/lang/Class;")
                || !Type.getReturnType(handler.desc).equals(Type.BOOLEAN_TYPE)) return false;
        List<Type> newOps = new ArrayList<>();
        newOps.add(Type.getObjectType(row.newOwner()));
        newOps.addAll(List.of(Type.getArgumentTypes(row.newDesc())));
        Type ret = Type.getReturnType(row.newDesc());
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        String desc = Type.getMethodDescriptor(ret, newOps.toArray(new Type[0]));
        String name = handler.name + "$mcc1201instanceof";
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int[] slots = new int[newOps.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < newOps.size(); i++) {
            slots[i] = slot;
            slot += newOps.get(i).getSize();
        }
        int at = row.object().indexOf('@');
        if (at < 0) return false;
        int objectOperand = Integer.parseInt(row.object().substring(at + 1));
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.instructions.add(new VarInsnNode(newOps.get(objectOperand).getOpcode(Opcodes.ILOAD), slots[objectOperand]));
        w.instructions.add(helper(row.object().substring(0, at), "(" + newOps.get(objectOperand).getDescriptor() + ")Ljava/lang/Object;"));
        w.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getObjectType(row.type())));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        StringBuilder cd = new StringBuilder("(Z");
        for (int i = 0; i < newOps.size(); i++) {
            w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
            cd.append(newOps.get(i).getDescriptor());
        }
        w.instructions.add(helper(row.combine(), cd.append(')').append(ret.getDescriptor()).toString()));
        w.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = slot + 4;
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        TargetRemap.retire(handler);
        setTarget(annotation, row.target());
        clearShift(annotation);
        if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
        w.visibleAnnotations.add(annotation);
        node.methods.add(w);
        return true;
    }

    /** Drops the {@code shift} of the annotation's {@code @At}(s): the redirect aims at the new call itself. */
    @SuppressWarnings("unchecked")
    private static void clearShift(AnnotationNode injector) {
        if (injector.values == null) return;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            List<AnnotationNode> ats = v instanceof AnnotationNode a ? List.of(a) : v instanceof List<?> l ? (List<AnnotationNode>) l : List.of();
            for (AnnotationNode a : ats) {
                if (a.values == null) continue;
                for (int j = 0; j + 1 < a.values.size(); j += 2) {
                    if ("shift".equals(a.values.get(j))) {
                        a.values.remove(j + 1);
                        a.values.remove(j);
                        break;
                    }
                }
            }
        }
    }

    /**
     * Whether a wrapper of the row's call can answer this kind of hook at all: a void call that has a result now, with nothing in the row that makes it,
     * can't be redirected or wrapped (only a redirect of a call that answers its receiver can). {@link #wrap} refuses the same.
     */
    static boolean serves(String injector, String oldDesc, Row row) {
        if (WRAP_OPERATION.equals(injector) && row.operation() == null) return false;
        if (!REDIRECT.equals(injector) && !WRAP_OPERATION.equals(injector) && !WRAP_WITH_CONDITION.contains(injector) || row.combine() != null) return true;
        if (!oldDesc.startsWith("(") || !row.newDesc().startsWith("(") || !Type.getReturnType(oldDesc).equals(Type.VOID_TYPE)) return true;
        Type now = Type.getReturnType(row.newDesc());
        return now.equals(Type.VOID_TYPE) || REDIRECT.equals(injector) && !row.newStatic() && now.equals(Type.getObjectType(row.newOwner()));
    }

    /** The row keeps the receiver: a virtual call before and after, made on the same object and the same class ({@code @ModifyReceiver}). */
    private static boolean keepsReceiver(String oldOwner, Row row) {
        return !row.oldStatic() && !row.newStatic() && row.newOwner().equals(oldOwner) && !row.operands().isEmpty() && row.operands().get(0).trim().equals("0");
    }

    /**
     * Moves {@code annotation} of {@code handler} to a wrapper of the row's new call; true when done. The handler must take exactly the old operands
     * (and, for {@code @WrapOperation}, the {@code Operation} after them).
     */
    public static boolean wrap(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldOwner, String oldDesc, Row row) {
        return wrap(node, handler, annotation, oldOwner, oldDesc, row, "$mcc1201call");
    }

    /** {@link #wrap(ClassNode, MethodNode, AnnotationNode, String, String, Row)} with the end of the wrapper's name: a handler one hook of which has two places now gets two. */
    static boolean wrap(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldOwner, String oldDesc, Row row, String suffix) {
        // a read field is hooked as a call without arguments
        if (oldDesc.startsWith(":")) oldDesc = "()" + oldDesc.substring(1);
        if (MODIFY_EXPRESSION.equals(annotation.desc)) return wrapExpression(node, handler, annotation, oldDesc, row);
        if (MODIFY_ARGS.equals(annotation.desc)) return wrapModifyArgs(node, handler, annotation, oldDesc, row);
        if (MODIFY_ARG.equals(annotation.desc)) return wrapModifyArg(node, handler, annotation, oldDesc, row);
        boolean wrapOp = WRAP_OPERATION.equals(annotation.desc);
        boolean condition = WRAP_WITH_CONDITION.contains(annotation.desc);
        boolean redirect = REDIRECT.equals(annotation.desc);
        // MixinExtras' @ModifyReceiver: (receiver, arguments) returning the receiver; it never sees the result, so the row's result helpers do not matter
        boolean receiver = MODIFY_RECEIVER.equals(annotation.desc);
        if (receiver ? !keepsReceiver(oldOwner, row) : !redirect && !(wrapOp && row.operation() != null) && row.combine() != null
                || !redirect && !row.params().isEmpty()) return false;
        Integer ordinal = row.ordinals().isEmpty() ? row.ordinal() : row.ordinals().get(ordinalOf(annotation));
        if (!row.ordinals().isEmpty() && ordinal == null) return false;
        if (!wrapOp && !condition && !redirect && !receiver) return false;
        // a field read has no operands to rebuild; "-" names one the new call has nothing for
        if (row.newDesc().startsWith(":") || row.operands().stream().anyMatch(o -> o.trim().equals("-"))) return false;
        List<Type> oldOps = new ArrayList<>();
        if (!row.oldStatic()) oldOps.add(Type.getObjectType(oldOwner));
        oldOps.addAll(List.of(Type.getArgumentTypes(oldDesc)));
        List<Type> newOps = new ArrayList<>();
        if (!row.newStatic()) newOps.add(Type.getObjectType(row.newOwner()));
        newOps.addAll(List.of(Type.getArgumentTypes(row.newDesc())));
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int expected = oldOps.size() + (wrapOp ? 1 : 0);
        if (ha.length < expected || row.operands().size() != oldOps.size()) return false;
        // arguments of the injected method the handler takes after the operands (MixinExtras, @WrapWithCondition too, or a @Redirect's captured arguments):
        // passed on unchanged
        List<Type> trailing = List.of(ha).subList(expected, ha.length);
        if (!trailing.isEmpty() && !row.params().isEmpty()) return false;
        // an S row moved the hook to a method with other parameters: the wrapper takes those and makes the old ones the handler took
        TargetRemap.Entry args = trailing.isEmpty() ? null : TargetRemap.movedArguments(annotation);
        int[] moved = args == null ? null : TargetRemap.movedSources(handler, expected, args);
        if (args != null && moved == null) return false;
        List<Type> passed = trailing;
        if (moved != null) {
            passed = new ArrayList<>(List.of(Type.getArgumentTypes(args.newDesc())));
            for (int i = 0; i < moved.length; i++) if (moved[i] < 0) passed.add(trailing.get(i));
        }
        for (int i = 0; i < oldOps.size(); i++) {
            if (ha[i].equals(oldOps.get(i))) continue;
            // the annotation names the old class, the handler takes the layer's class for it (Enchantment: LegacyEnchantment)
            String standIn = oldOps.get(i).getSort() != Type.OBJECT ? null
                    : org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.classOf(oldOps.get(i).getInternalName());
            if (standIn == null || !ha[i].equals(Type.getObjectType(standIn))) return false;
            oldOps.set(i, ha[i]);
        }
        if (wrapOp && !ha[oldOps.size()].getInternalName().equals(OPERATION)) return false;
        if (wrapOp && row.operation() == null) return false;
        // a void call 1.21.1 made fluent (it answers its receiver): a redirect's wrapper returns the receiver after the handler ran
        boolean fluent = REDIRECT.equals(annotation.desc) && Type.getReturnType(oldDesc).equals(Type.VOID_TYPE)
                && !row.newStatic() && Type.getReturnType(row.newDesc()).equals(newOps.get(0));
        // a primitive result of another type (float, double) goes through the row's helper; a wrap's Operation helper answers the old type
        Type newRet = Type.getReturnType(row.newDesc());
        boolean primitive = !condition && row.combine() == null && row.ret() != null && newRet.getSort() > Type.VOID && newRet.getSort() < Type.ARRAY
                && Type.getReturnType(oldDesc).getSort() > Type.VOID && Type.getReturnType(oldDesc).getSort() < Type.ARRAY;
        // the old call answered the object, the new one its holder
        boolean heldAnswer = !condition && !receiver && HELD.equals(row.operation()) && row.val() != null;
        if (!receiver && !fluent && !primitive && !heldAnswer && row.combine() == null && !Type.getReturnType(oldDesc).equals(newRet)) return false;
        if (receiver ? !Type.getReturnType(handler.desc).equals(oldOps.get(0)) || !oldOps.get(0).equals(newOps.get(0)) : condition ? !Type.getReturnType(handler.desc).equals(Type.BOOLEAN_TYPE) || !Type.getReturnType(oldDesc).equals(Type.VOID_TYPE)
                : !Type.getReturnType(handler.desc).equals(Type.getReturnType(oldDesc))) return false;

        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        List<Type> wrapperArgs = new ArrayList<>(newOps);
        if (wrapOp) wrapperArgs.add(Type.getObjectType(OPERATION));
        wrapperArgs.addAll(passed);
        for (String p : row.params()) wrapperArgs.add(Type.getType(p));
        String desc = Type.getMethodDescriptor(fluent || receiver ? newOps.get(0) : primitive || heldAnswer || row.combine() != null ? newRet
                : Type.getReturnType(handler.desc), wrapperArgs.toArray(new Type[0]));
        String name = handler.name + suffix;
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int[] slots = new int[wrapperArgs.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < wrapperArgs.size(); i++) {
            slots[i] = slot;
            slot += wrapperArgs.get(i).getSize();
        }
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        if (row.unless() != null && condition) {
            // whether the call is made: it is, and the handler is not asked
            org.objectweb.asm.tree.LabelNode run = unless(w.instructions, row, newOps, slots);
            w.instructions.add(new InsnNode(Opcodes.ICONST_1));
            w.instructions.add(new InsnNode(Opcodes.IRETURN));
            w.instructions.add(run);
        } else if (row.unless() != null && !receiver) {
            if (!newRet.equals(Type.getReturnType(desc)) || newRet.getSort() != Type.VOID && newRet.getSort() != Type.BOOLEAN && newRet.getSort() < Type.ARRAY) return false;
            leaveOut(w.instructions, row, newOps, slots, wrapOp);
        }
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int p = 0; p < oldOps.size(); p++) {
            String tok = row.operands().get(p).trim();
            int at = tok.indexOf('@');
            if (tok.matches("p\\d+")) {
                int i = newOps.size() + Integer.parseInt(tok.substring(1));
                if (i >= wrapperArgs.size() || !wrapperArgs.get(i).equals(oldOps.get(p))) return false;
                w.instructions.add(new VarInsnNode(oldOps.get(p).getOpcode(Opcodes.ILOAD), slots[i]));
                continue;
            }
            if (tok.equals(THIS)) {
                // the old call was made on the target instance itself
                if (isStatic || oldOps.get(p).getSort() != Type.OBJECT) return false;
                w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                w.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, oldOps.get(p).getInternalName()));
                continue;
            }
            if (at < 0) {
                int i = Integer.parseInt(tok);
                Type t = newOps.get(i);
                boolean widened = oldOps.get(p).getDescriptor().equals("Ljava/lang/Object;") && (t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY);
                if (!t.equals(oldOps.get(p)) && !widened) return false;
                w.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slots[i]));
                continue;
            }
            if (at == tok.length() - 1) {
                w.instructions.add(helper(tok.substring(0, at), "()" + oldOps.get(p).getDescriptor()));
                continue;
            }
            StringBuilder from = new StringBuilder("(");
            for (String n : tok.substring(at + 1).split("\\+")) {
                int i = Integer.parseInt(n);
                w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
                from.append(newOps.get(i).getDescriptor());
            }
            w.instructions.add(helper(tok.substring(0, at), from.append(')').append(oldOps.get(p).getDescriptor()).toString()));
        }
        if (wrapOp && (row.operation().equals(KEPT) || row.operation().equals(HELD))) {
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, slots[newOps.size()]));
            w.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, newOps.size()));
            w.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
            for (int i = 0; i < newOps.size(); i++) {
                w.instructions.add(new InsnNode(Opcodes.DUP));
                w.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, i));
                w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
                box(w.instructions, newOps.get(i));
                w.instructions.add(new InsnNode(Opcodes.AASTORE));
            }
            boolean held = row.operation().equals(HELD);
            w.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(!held ? String.join(",", row.operands())
                    : String.join(",", row.operands()).replace(HELD_VALUE + "@", "h") + (heldAnswer ? ">h" : "")));
            w.instructions.add(helper(held ? "HeldCalls1201.operation" : "GainedCalls1201.operation", "(L" + OPERATION + ";[Ljava/lang/Object;Ljava/lang/String;)L" + OPERATION + ";"));
            if (!trailing(w.instructions, trailing, args, moved, slots, newOps.size() + 1, isStatic)) return false;
        } else if (wrapOp) {
            String tok = row.operation().trim();
            int at = tok.indexOf('@');
            StringBuilder hd = new StringBuilder("(L" + OPERATION + ";");
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, slots[newOps.size()]));
            if (at >= 0 && at + 1 < tok.length()) for (String n : tok.substring(at + 1).split("\\+")) {
                int i = Integer.parseInt(n.trim());
                w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
                hd.append(newOps.get(i).getDescriptor());
            }
            hd.append(")L").append(OPERATION).append(';');
            w.instructions.add(helper(at < 0 ? tok : tok.substring(0, at), hd.toString()));
            if (!trailing(w.instructions, trailing, args, moved, slots, newOps.size() + 1, isStatic)) return false;
        } else if (!trailing(w.instructions, trailing, args, moved, slots, newOps.size(), isStatic)) return false;
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        if (receiver) {
            // the handler's answer is the object the new call is made on: nothing to convert
        } else if (fluent) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, slots[0]));
        else if (row.combine() != null) {
            StringBuilder cd = new StringBuilder("(").append(Type.getReturnType(oldDesc).getDescriptor());
            for (int i = 0; i < newOps.size(); i++) {
                w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
                cd.append(newOps.get(i).getDescriptor());
            }
            w.instructions.add(helper(row.combine(), cd.append(')').append(Type.getReturnType(desc).getDescriptor()).toString()));
        } else if (heldAnswer) {
            w.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            w.instructions.add(helper(row.back(), "(" + Type.getReturnType(oldDesc).getDescriptor() + HOLDER.getDescriptor() + ")" + HOLDER.getDescriptor()));
        } else if (primitive) w.instructions.add(helper(row.ret(), "(" + Type.getReturnType(oldDesc).getDescriptor() + ")" + newRet.getDescriptor()));
        else if (row.ret() != null && Type.getReturnType(desc).getSort() >= Type.ARRAY) {
            w.instructions.add(helper(row.ret(), "(Ljava/lang/Object;)Ljava/lang/Object;"));
            w.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, Type.getReturnType(desc).getInternalName()));
        }
        w.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = slot + (row.unless() != null || wrapOp ? 8 : 4);
        // the annotation moves to the wrapper, aimed at the new call
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        // a @Share or @Local argument is marked on the method Mixin calls
        if (!trailing.isEmpty()) TargetRemap.moveSugar(handler, expected - 1, w, wrapperArgs.size() - (moved == null ? trailing.size() : (int) java.util.Arrays.stream(moved).filter(i -> i < 0).count()), moved);
        TargetRemap.retire(handler);
        setTarget(annotation, row.target());
        if (ordinal != null) for (AnnotationNode a : ats(annotation)) set(a, "ordinal", ordinal);
        if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
        w.visibleAnnotations.add(annotation);
        node.methods.add(w);
        return true;
    }

    /** Loads what the handler takes after the operands from the wrapper's arguments, which start at {@code base}: as they are, or made from the new method's parameters. */
    private static boolean trailing(InsnList il, List<Type> trailing, TargetRemap.Entry args, int[] from, int[] slots, int base, boolean isStatic) {
        Type[] params = args == null ? new Type[0] : Type.getArgumentTypes(args.newDesc());
        int next = base + params.length;
        for (int i = 0; i < trailing.size(); i++) {
            if (from == null || from[i] < 0) il.add(new VarInsnNode(trailing.get(i).getOpcode(Opcodes.ILOAD), slots[next++]));
            else if (!TargetRemap.loadOld(il, args.argMap().get(from[i]).trim(), trailing.get(i), params, slots, base, isStatic, false)) return false;
        }
        return true;
    }

    /** Asks the row's {@code unless=} helper and jumps to a new label, which the caller places, when it says no. */
    private static org.objectweb.asm.tree.LabelNode unless(InsnList il, Row row, List<Type> newOps, int[] slots) {
        String tok = row.unless();
        int at = tok.indexOf('@');
        StringBuilder desc = new StringBuilder("(");
        for (String n : tok.substring(at + 1).split("\\+")) {
            int i = Integer.parseInt(n);
            il.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
            desc.append(newOps.get(i).getDescriptor());
        }
        org.objectweb.asm.tree.LabelNode run = new org.objectweb.asm.tree.LabelNode();
        il.add(helper(tok.substring(0, at), desc.append(")Z").toString()));
        il.add(new org.objectweb.asm.tree.JumpInsnNode(Opcodes.IFEQ, run));
        return run;
    }

    /** {@code unless=}: the new call itself (a wrap's own operation) with its own arguments, when the row's helper says so. */
    private static void leaveOut(InsnList il, Row row, List<Type> newOps, int[] slots, boolean wrapOp) {
        org.objectweb.asm.tree.LabelNode run = unless(il, row, newOps, slots);
        Type ret = Type.getReturnType(row.newDesc());
        if (wrapOp) {
            il.add(new VarInsnNode(Opcodes.ALOAD, slots[newOps.size()]));
            il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, newOps.size()));
            il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        }
        for (int i = 0; i < newOps.size(); i++) {
            if (wrapOp) {
                il.add(new InsnNode(Opcodes.DUP));
                il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, i));
            }
            il.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
            if (wrapOp) {
                box(il, newOps.get(i));
                il.add(new InsnNode(Opcodes.AASTORE));
            }
        }
        if (wrapOp) {
            il.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, OPERATION, "call", "([Ljava/lang/Object;)Ljava/lang/Object;", true));
            if (ret.getSort() == Type.VOID) il.add(new InsnNode(Opcodes.POP));
            else if (ret.getSort() == Type.BOOLEAN) {
                il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Boolean"));
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue", "()Z", false));
            } else il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        } else il.add(new MethodInsnNode(row.newStatic() ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL, row.newOwner(), row.newName(), row.newDesc(), false));
        il.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        il.add(run);
    }

    /** The {@code ordinal} of the annotation's {@code @At}, -1 without one. */
    static int ordinalOf(AnnotationNode injector) {
        for (AnnotationNode at : ats(injector)) {
            for (int j = 0; at.values != null && j + 1 < at.values.size(); j += 2) if ("ordinal".equals(at.values.get(j)) && at.values.get(j + 1) instanceof Integer i) return i;
        }
        return -1;
    }

    static void set(AnnotationNode a, String name, Object value) {
        for (int j = 0; j + 1 < a.values.size(); j += 2) {
            if (!name.equals(a.values.get(j))) continue;
            a.values.set(j + 1, value);
            return;
        }
        a.values.add(name);
        a.values.add(value);
    }

    @SuppressWarnings("unchecked")
    static List<AnnotationNode> ats(AnnotationNode injector) {
        for (int i = 0; injector.values != null && i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            return v instanceof AnnotationNode a ? List.of(a) : v instanceof List<?> l ? (List<AnnotationNode>) l : List.of();
        }
        return List.of();
    }

    /**
     * A {@code @ModifyExpressionValue} of the old call: a wrapper taking the new call's value (and the handler's trailing arguments of the injected
     * method) converts it to the old meaning ({@code val}), asks the handler, and converts its answer back with the new value ({@code back}).
     */
    private static boolean wrapExpression(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldDesc, Row row) {
        if (row.val() == null || row.back() == null) return false;
        Type oldRet = Type.getReturnType(oldDesc);
        Type newRet = row.newDesc().startsWith(":") ? Type.getType(row.newDesc().substring(1)) : Type.getReturnType(row.newDesc());
        if (oldRet.getSort() == Type.VOID || newRet.getSort() == Type.VOID) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length < 1 || !ha[0].equals(oldRet) || !Type.getReturnType(handler.desc).equals(oldRet)) return false;
        List<Type> trailing = List.of(ha).subList(1, ha.length);
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        List<Type> wrapperArgs = new ArrayList<>();
        wrapperArgs.add(newRet);
        wrapperArgs.addAll(trailing);
        String desc = Type.getMethodDescriptor(newRet, wrapperArgs.toArray(new Type[0]));
        String name = handler.name + "$mcc1201call";
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int[] slots = new int[wrapperArgs.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < wrapperArgs.size(); i++) {
            slots[i] = slot;
            slot += wrapperArgs.get(i).getSize();
        }
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.instructions.add(new VarInsnNode(newRet.getOpcode(Opcodes.ILOAD), slots[0]));
        w.instructions.add(helper(row.val(), "(" + newRet.getDescriptor() + ")" + oldRet.getDescriptor()));
        for (int i = 0; i < trailing.size(); i++) w.instructions.add(new VarInsnNode(trailing.get(i).getOpcode(Opcodes.ILOAD), slots[1 + i]));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        w.instructions.add(new VarInsnNode(newRet.getOpcode(Opcodes.ILOAD), slots[0]));
        w.instructions.add(helper(row.back(), "(" + oldRet.getDescriptor() + newRet.getDescriptor() + ")" + newRet.getDescriptor()));
        w.instructions.add(new InsnNode(newRet.getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = slot + 4;
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        // a @Share or @Local argument is marked on the method Mixin calls
        if (!trailing.isEmpty()) TargetRemap.moveSugar(handler, 0, w, 1);
        TargetRemap.retire(handler);
        setTarget(annotation, row);
        if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
        w.visibleAnnotations.add(annotation);
        node.methods.add(w);
        return true;
    }

    static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";
    static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";
    private static final String ARGS = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    /** Argument {@code index} of the {@code Args} in local {@code slot}, as its type. */
    private static void argument(InsnList il, int slot, int index, Type type) {
        il.add(new VarInsnNode(Opcodes.ALOAD, slot));
        il.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, index));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ARGS, "get", "(I)Ljava/lang/Object;", false));
        String box = boxOf(type);
        il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, box == null ? type.getInternalName() : box));
        if (box != null) il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, box, type.getClassName() + "Value", "()" + type.getDescriptor(), false));
    }

    private static void box(InsnList il, Type type) {
        String box = boxOf(type);
        if (box != null) il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, box, "valueOf", "(" + type.getDescriptor() + ")L" + box + ";", false));
    }

    private static String boxOf(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.CHAR -> "java/lang/Character";
            case Type.BYTE -> "java/lang/Byte";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.FLOAT -> "java/lang/Float";
            case Type.LONG -> "java/lang/Long";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }

    /** A {@code @ModifyArgs} of the old call: a wrapper of the new call hands the handler the old arguments ({@code OldArgs1201.of}). */
    private static boolean wrapModifyArgs(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldDesc, Row row) {
        if (!handler.desc.startsWith("(L" + ARGS + ";") || !handler.desc.endsWith(")V") || oldDesc.startsWith(":") || !row.ordinals().isEmpty()) return false;
        Type[] oldArgs = Type.getArgumentTypes(oldDesc);
        Type[] newArgs = Type.getArgumentTypes(row.newDesc());
        int receiver = row.newStatic() ? 0 : 1;
        int first = firstArgument(row, oldArgs);
        if (first < 0) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        String name = handler.name + "$mcc1201args";
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int args = isStatic ? 0 : 1;
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, handler.desc, null, null);
        InsnList made = new InsnList(), back = new InsnList();
        Type[] params = Type.getArgumentTypes(handler.desc);
        int old = args;
        for (Type t : params) old += t.getSize();
        StringBuilder places = new StringBuilder();
        for (int p = 0; p < oldArgs.length; p++) {
            String tok = row.operands().get(p + first).trim();
            int at = tok.indexOf('@');
            int place = -1;
            if (at < 0) {
                if (!tok.matches("\\d+")) return false;
                place = Integer.parseInt(tok) - receiver;
                if (place < 0 || place >= newArgs.length || !newArgs[place].equals(oldArgs[p])) return false;
            } else {
                // made from an argument of the new call, or from nothing
                made.add(new InsnNode(Opcodes.DUP));
                made.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, p));
                String from = "";
                if (at < tok.length() - 1) {
                    if (!tok.substring(at + 1).matches("\\d+")) return false;
                    int source = Integer.parseInt(tok.substring(at + 1)) - receiver;
                    if (source < 0 || source >= newArgs.length) return false;
                    argument(made, args, source, newArgs[source]);
                    from = newArgs[source].getDescriptor();
                    String put = row.argBack().get(p);
                    if (put != null) {
                        // what the handler left in the old argument goes back into the new one
                        back.add(new VarInsnNode(Opcodes.ALOAD, args));
                        back.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, source));
                        argument(back, args, source, newArgs[source]);
                        argument(back, old, p, oldArgs[p]);
                        back.add(helper(put, "(" + from + oldArgs[p].getDescriptor() + ")" + from));
                        box(back, newArgs[source]);
                        back.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ARGS, "set", "(ILjava/lang/Object;)V", false));
                    }
                }
                made.add(helper(tok.substring(0, at), "(" + from + ")" + oldArgs[p].getDescriptor()));
                box(made, oldArgs[p]);
                made.add(new InsnNode(Opcodes.AASTORE));
            }
            places.append(p == 0 ? "" : ",").append(place);
        }
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.instructions.add(new VarInsnNode(Opcodes.ALOAD, args));
        w.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(places.toString()));
        w.instructions.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, oldArgs.length));
        w.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        w.instructions.add(made);
        w.instructions.add(helper("OldArgs1201.of", "(L" + ARGS + ";Ljava/lang/String;[Ljava/lang/Object;)L" + ARGS + ";"));
        w.instructions.add(new InsnNode(Opcodes.DUP));
        w.instructions.add(new VarInsnNode(Opcodes.ASTORE, old));
        for (int p = 1, slot = args + 1; p < params.length; slot += params[p++].getSize()) w.instructions.add(new VarInsnNode(params[p].getOpcode(Opcodes.ILOAD), slot));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        w.instructions.add(back);
        w.instructions.add(new InsnNode(Opcodes.RETURN));
        w.maxLocals = old + 1;
        w.maxStack = old + 11;
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        if (params.length > 1) TargetRemap.moveSugar(handler, 0, w, 1);
        TargetRemap.retire(handler);
        setTarget(annotation, row.target());
        w.visibleAnnotations = new ArrayList<>(List.of(annotation));
        node.methods.add(w);
        return true;
    }

    /** The operand of the old call's first argument: after the receiver's, or the first one of a static call ({@code oldStatic}); -1 when the row does not fit. */
    private static int firstArgument(Row row, Type[] oldArgs) {
        int first = row.operands().size() - oldArgs.length;
        return first == 1 || first == 0 && row.oldStatic() ? first : -1;
    }

    /** The place of the only argument of type {@code wanted}, which Mixin takes for a {@code @ModifyArg} without {@code index}; -1 when there is none or more than one. */
    private static int onlyArgument(Type[] args, Type wanted) {
        int found = -1;
        for (int i = 0; i < args.length; i++) {
            if (!args[i].equals(wanted)) continue;
            if (found >= 0) return -1;
            found = i;
        }
        return found;
    }

    /**
     * A {@code @ModifyArg} (its {@code index}, or the only argument of the handler's type) of the old call: it modifies the new call's
     * argument that the row's operand map makes the old one from (a plain new operand, or {@code Helper.method@N} of one). A wrapper takes the new argument (or all new arguments, for a handler that takes all
     * old ones), makes the old value(s), asks the handler and converts its answer to the new argument's type: the same type, or a primitive number cast
     * (1.19.2 {@code font.drawShadow(poseStack, text, float x, float y, color)}, 1.21.1 {@code graphics.drawString(font, text, int x, int y, color)}).
     * In the all-arguments form an old argument the new arguments cannot make (one made from the new receiver) is passed as null or zero, and only
     * when the handler never reads it. MixinExtras sugar after the arguments moves to the wrapper.
     */
    private static boolean wrapModifyArg(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldDesc, Row row) {
        Object idxValue = null;
        for (int i = 0; annotation.values != null && i + 1 < annotation.values.size(); i += 2) if ("index".equals(annotation.values.get(i))) idxValue = annotation.values.get(i + 1);
        Type[] oldArgs = Type.getArgumentTypes(oldDesc);
        int index = idxValue instanceof Integer i ? i : onlyArgument(oldArgs, Type.getReturnType(handler.desc));
        Type[] newArgs = Type.getArgumentTypes(row.newDesc());
        int recv = row.newStatic() ? 0 : 1;
        int first = firstArgument(row, oldArgs);
        if (first < 0 || index < 0 || index >= oldArgs.length) return false;
        // the new argument the old one is made from
        String tok = row.operands().get(index + first).trim();
        int at = tok.indexOf('@');
        if (at == tok.length() - 1 || !tok.substring(at + 1).trim().matches("[0-9+ ]+")) return false;
        int from = Integer.parseInt(at < 0 ? tok : tok.substring(at + 1).split("\\+")[0].trim()) - recv;
        if (at >= 0 && tok.substring(at + 1).contains("+") || from < 0 || from >= newArgs.length) return false;
        Type oldT = oldArgs[index], newT = newArgs[from];
        String argBack = row.argBack().get(index);
        // an argument of another type follows when helpers make the old one and turn the answer back
        if (!oldT.equals(newT) && !(numeric(oldT) && numeric(newT)) && (at < 0 || argBack == null)) return false;
        // several old arguments made from this new one: each is a part of it, and a part cast to its type is not the whole
        if (argBack == null && row.operands().stream().map(String::trim).filter(o -> List.of(o.substring(o.indexOf('@') + 1).split("\\+")).contains(String.valueOf(from + recv))).count() > 1) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (!Type.getReturnType(handler.desc).equals(oldT)) return false;
        boolean single = ha.length >= 1 && ha[0].equals(oldT) && !(ha.length >= oldArgs.length && List.of(ha).subList(0, oldArgs.length).equals(List.of(oldArgs)));
        int lead = single ? 1 : oldArgs.length;
        if (!single && (ha.length < oldArgs.length || !List.of(ha).subList(0, oldArgs.length).equals(List.of(oldArgs)))) return false;
        if (ha.length > lead && !TargetRemap.sugarOnly(handler, lead - 1, ha.length)) return false;
        List<Type> trailing = List.of(ha).subList(lead, ha.length);
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        List<Type> wrapperArgs = new ArrayList<>(single ? List.of(newT) : List.of(newArgs));
        wrapperArgs.addAll(trailing);
        String desc = Type.getMethodDescriptor(newT, wrapperArgs.toArray(new Type[0]));
        String name = handler.name + "$mcc1201arg";
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int[] slots = new int[wrapperArgs.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < wrapperArgs.size(); i++) {
            slots[i] = slot;
            slot += wrapperArgs.get(i).getSize();
        }
        int[] handlerSlots = new int[ha.length];
        int hs = isStatic ? 0 : 1;
        for (int i = 0; i < ha.length; i++) {
            handlerSlots[i] = hs;
            hs += ha[i].getSize();
        }
        InsnList il = new InsnList();
        if (argBack != null) il.add(new VarInsnNode(newT.getOpcode(Opcodes.ILOAD), slots[single ? 0 : from]));
        if (!isStatic) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        if (single) {
            if (!loadOld(il, tok, oldT, recv, newArgs, slots, 0)) return false;
        } else {
            for (int k = 0; k < oldArgs.length; k++) {
                if (loadOld(il, row.operands().get(k + first).trim(), oldArgs[k], recv, newArgs, slots, -1)) continue;
                if (reads(handler, handlerSlots[k])) return false;
                il.add(defaultValue(oldArgs[k]));
            }
        }
        int base = single ? 1 : newArgs.length;
        for (int i = 0; i < trailing.size(); i++) il.add(new VarInsnNode(trailing.get(i).getOpcode(Opcodes.ILOAD), slots[base + i]));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        il.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        if (argBack != null) il.add(helper(argBack, "(" + newT.getDescriptor() + oldT.getDescriptor() + ")" + newT.getDescriptor()));
        else cast(il, oldT, newT);
        il.add(new InsnNode(newT.getOpcode(Opcodes.IRETURN)));
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        w.instructions = il;
        w.maxLocals = slot;
        w.maxStack = hs + 6;
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        if (!trailing.isEmpty()) TargetRemap.moveSugar(handler, lead - 1, w, base);
        TargetRemap.retire(handler);
        setTarget(annotation, row);
        set(annotation, "index", from);
        if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
        w.visibleAnnotations.add(annotation);
        node.methods.add(w);
        return true;
    }

    /**
     * Loads old argument of type {@code want} from the operand token: a plain new operand (cast when both are numbers) or {@code Helper.method@N}.
     * {@code only}: the single wrapper parameter (slot index 0) stands for the token's operand. False when the token names the new receiver.
     */
    private static boolean loadOld(InsnList il, String tok, Type want, int recv, Type[] newArgs, int[] slots, int only) {
        // "-": the new call has nothing the old argument could be made from
        if (tok.equals("-")) return false;
        int at = tok.indexOf('@');
        if (at == tok.length() - 1) {
            il.add(helper(tok.substring(0, at), "()" + want.getDescriptor()));
            return true;
        }
        String[] parts = (at < 0 ? tok : tok.substring(at + 1)).split("\\+");
        for (String part : parts) {
            int i = Integer.parseInt(part.trim()) - recv;
            if (i < 0 || i >= newArgs.length) return false;
        }
        StringBuilder d = new StringBuilder("(");
        for (String part : parts) {
            int i = Integer.parseInt(part.trim()) - recv;
            if (i < 0 || i >= newArgs.length) return false;
            il.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[only >= 0 ? only : i]));
            d.append(newArgs[i].getDescriptor());
            if (at < 0) {
                if (!newArgs[i].equals(want) && !(numeric(newArgs[i]) && numeric(want))) return false;
                cast(il, newArgs[i], want);
                return true;
            }
        }
        il.add(helper(tok.substring(0, at), d.append(')').append(want.getDescriptor()).toString()));
        return true;
    }

    private static boolean numeric(Type t) {
        int s = t.getSort();
        return s == Type.INT || s == Type.FLOAT || s == Type.DOUBLE || s == Type.LONG || s == Type.SHORT || s == Type.BYTE || s == Type.CHAR;
    }

    /** A primitive cast from {@code from} to {@code to} (nothing when equal). */
    private static void cast(InsnList il, Type from, Type to) {
        if (from.equals(to)) return;
        Type f = from.getSize() == 2 ? from : from.getSort() == Type.FLOAT ? Type.FLOAT_TYPE : Type.INT_TYPE;
        Type t = to.getSort() == Type.FLOAT || to.getSort() == Type.DOUBLE || to.getSort() == Type.LONG ? to : Type.INT_TYPE;
        if (!f.equals(t)) il.add(new InsnNode(switch (f.getSort() * 16 + t.getSort()) {
            case Type.INT * 16 + Type.FLOAT -> Opcodes.I2F;
            case Type.INT * 16 + Type.DOUBLE -> Opcodes.I2D;
            case Type.INT * 16 + Type.LONG -> Opcodes.I2L;
            case Type.FLOAT * 16 + Type.INT -> Opcodes.F2I;
            case Type.FLOAT * 16 + Type.DOUBLE -> Opcodes.F2D;
            case Type.FLOAT * 16 + Type.LONG -> Opcodes.F2L;
            case Type.DOUBLE * 16 + Type.INT -> Opcodes.D2I;
            case Type.DOUBLE * 16 + Type.FLOAT -> Opcodes.D2F;
            case Type.DOUBLE * 16 + Type.LONG -> Opcodes.D2L;
            case Type.LONG * 16 + Type.INT -> Opcodes.L2I;
            case Type.LONG * 16 + Type.FLOAT -> Opcodes.L2F;
            default -> Opcodes.L2D;
        }));
        if (to.getSort() == Type.SHORT) il.add(new InsnNode(Opcodes.I2S));
        else if (to.getSort() == Type.BYTE) il.add(new InsnNode(Opcodes.I2B));
        else if (to.getSort() == Type.CHAR) il.add(new InsnNode(Opcodes.I2C));
    }

    private static AbstractInsnNode defaultValue(Type t) {
        return new InsnNode(switch (t.getSort()) {
            case Type.FLOAT -> Opcodes.FCONST_0;
            case Type.DOUBLE -> Opcodes.DCONST_0;
            case Type.LONG -> Opcodes.LCONST_0;
            case Type.OBJECT, Type.ARRAY -> Opcodes.ACONST_NULL;
            default -> Opcodes.ICONST_0;
        });
    }

    /** True when the method loads or changes local slot {@code slot}. */
    private static boolean reads(MethodNode m, int slot) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof VarInsnNode v && v.var == slot) return true;
            if (in instanceof org.objectweb.asm.tree.IincInsnNode i && i.var == slot) return true;
        }
        return false;
    }

    static InsnList helper(String token, String desc) {
        int dot = token.lastIndexOf('.');
        String cls = token.substring(0, dot);
        if (!cls.contains("/")) cls = HELPER_PACKAGE + cls;
        InsnList il = new InsnList();
        if (!cls.equals(HELPER_PACKAGE + "HeldCalls1201") || token.endsWith(".operation")) {
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1), desc, false));
            return il;
        }
        // these take every kind of game object
        StringBuilder any = new StringBuilder("(");
        for (Type t : Type.getArgumentTypes(desc)) any.append(t.equals(HOLDER) ? t.getDescriptor() : "Ljava/lang/Object;");
        Type ret = Type.getReturnType(desc);
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1), any.append(')').append(ret.equals(HOLDER) ? ret.getDescriptor() : "Ljava/lang/Object;").toString(), false));
        if (!ret.equals(HOLDER)) il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        return il;
    }

    /** Aims the annotation's {@code @At}(s) at the row's new call. */
    private static void setTarget(AnnotationNode injector, Row row) {
        setTarget(injector, row.target());
        if (row.ordinal() != null) for (AnnotationNode at : ats(injector)) set(at, "ordinal", row.ordinal());
    }

    /** Sets {@code target} of the annotation's {@code @At}(s); one that named a field read becomes an {@code INVOKE} when the target is a call. */
    static void setTarget(AnnotationNode injector, String target) {
        boolean call = target.indexOf('(') >= 0;
        for (AnnotationNode at : ats(injector)) {
            if (at.values == null) continue;
            for (int j = at.values.size() - 2; j >= 0; j -= 2) {
                if ("target".equals(at.values.get(j))) at.values.set(j + 1, target);
                if (!call) continue;
                if ("value".equals(at.values.get(j)) && "FIELD".equals(at.values.get(j + 1))) at.values.set(j + 1, "INVOKE");
                if ("opcode".equals(at.values.get(j))) at.values.subList(j, j + 2).clear();
            }
        }
    }
}
