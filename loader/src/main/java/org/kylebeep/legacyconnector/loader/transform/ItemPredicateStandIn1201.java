package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * The base class of a 1.20.1 mod's subclasses of {@code ItemPredicate}, written into the translated jar. In 1.21.1 {@code ItemPredicate} is a record: javac refuses
 * to compile a class that extends it (so the layer cannot ship this class as source), but the JVM accepts the subclass once the access transformer has taken
 * {@code final} off, and 1.20.1 code extended it (Mekanism's {@code CustomItemPredicate}, Apotheosis, Forbidden Arcanus, Railcraft, Slashblade).
 * <pre>
 * public class $LegacyItemPredicate extends ItemPredicate {
 *     public $LegacyItemPredicate() { super(Optional.empty(), MinMaxBounds.Ints.ANY, DataComponentPredicate.EMPTY, Map.of()); }  // 1.20.1: new ItemPredicate() matched anything
 *     public $LegacyItemPredicate(eight parts) { ... }               // 1.20.1's and 1.16/1.17's part constructors, see partsConstructor
 *     public boolean test(ItemStack s) { return matches(s); }       // 1.21.1 callers ask test; the mod overrides matches
 *     public boolean matches(ItemStack s) { return super.test(s); } // 1.20.1's default
 *     public JsonElement serializeToJson() { return JsonNull.INSTANCE; }
 * }
 * </pre>
 */
final class ItemPredicateStandIn1201 {
    private static final String PRED = "net/minecraft/advancements/critereon/ItemPredicate";
    private static final String STACK = "net/minecraft/world/item/ItemStack";

    private ItemPredicateStandIn1201() {}

    /**
     * Whether a super call found at {@code ancestor} is {@code super.matches(stack)}. It keeps that name: the stand-in has the method, and its {@code test}, the
     * name any other call gets, asks the mod's {@code matches} again and never returns.
     */
    static boolean keepsSuperCall(String ancestor, MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESPECIAL && ancestor.equals(PRED) && call.name.equals("matches") && call.desc.equals("(L" + STACK + ";)Z");
    }

    /**
     * Hands a call of a direct subclass's super class to the stand-in: the constructor, and {@code super.matches(stack)}, which the renaming of the names before
     * this step has turned into {@code test} already where the call names {@code ItemPredicate} itself (1.20.1's had no {@code test}, so it is no other call).
     */
    static void retarget(MethodInsnNode call, String standIn) {
        if (call.getOpcode() != Opcodes.INVOKESPECIAL || !call.owner.equals(PRED)) return;
        if (call.desc.equals("(L" + STACK + ";)Z") && (call.name.equals("test") || call.name.equals("matches"))) call.name = "matches";
        else if (!call.name.equals("<init>")) return;
        call.owner = standIn;
    }

    static byte[] generate(String name) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, PRED, null);

        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Optional", "empty", "()Ljava/util/Optional;", false);
        m.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/advancements/critereon/MinMaxBounds$Ints", "ANY", "Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;");
        m.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/core/component/DataComponentPredicate", "EMPTY", "Lnet/minecraft/core/component/DataComponentPredicate;");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Map", "of", "()Ljava/util/Map;", true);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, PRED, "<init>",
                "(Ljava/util/Optional;Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;Lnet/minecraft/core/component/DataComponentPredicate;Ljava/util/Map;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        partsConstructor(cw, "Lnet/minecraft/tags/TagKey;Ljava/util/Set;", "org/kylebeep/legacyconnector/v1_20_1/migrate/PredicateCompat");
        partsConstructor(cw, "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171;Lnet/minecraft/world/item/Item;",
                "org/kylebeep/legacyconnector/v1_17_1/migrate/Tags1171");

        m = cw.visitMethod(Opcodes.ACC_PUBLIC, "test", "(L" + STACK + ";)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, name, "matches", "(L" + STACK + ";)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        m = cw.visitMethod(Opcodes.ACC_PUBLIC, "matches", "(L" + STACK + ";)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, PRED, "test", "(L" + STACK + ";)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        m = cw.visitMethod(Opcodes.ACC_PUBLIC, "serializeToJson", "()Lcom/google/gson/JsonElement;", null, null);
        m.visitCode();
        m.visitFieldInsn(Opcodes.GETSTATIC, "com/google/gson/JsonNull", "INSTANCE", "Lcom/google/gson/JsonNull;");
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static final String PARTS_TAIL = "Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;"
            + "[Lnet/minecraft/advancements/critereon/EnchantmentPredicate;[Lnet/minecraft/advancements/critereon/EnchantmentPredicate;"
            + "Lnet/minecraft/world/item/alchemy/Potion;Lnet/minecraft/advancements/critereon/NbtPredicate;";

    /**
     * The eight-part constructor ({@code head} is the item part: 1.20.1's tag key and item set, 1.16/1.17's tag and item): {@code helper.newItemPredicate}
     * builds the 1.21.1 predicate of the parts, whose four components go to the record's constructor.
     * <pre>
     * public $LegacyItemPredicate(head..., Ints count, Ints durability, EnchantmentPredicate[] e, EnchantmentPredicate[] s, Potion p, NbtPredicate n) {
     *     ItemPredicate q = helper.newItemPredicate(head..., count, durability, e, s, p, n);
     *     super(q.items(), q.count(), q.components(), q.subPredicates());
     * }
     * </pre>
     */
    private static void partsConstructor(ClassWriter cw, String head, String helper) {
        String parts = "(" + head + PARTS_TAIL + ")";
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", parts + "V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 1; i <= 8; i++) m.visitVarInsn(Opcodes.ALOAD, i);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "newItemPredicate", parts + "L" + PRED + ";", false);
        m.visitVarInsn(Opcodes.ASTORE, 9);
        m.visitVarInsn(Opcodes.ALOAD, 9);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PRED, "items", "()Ljava/util/Optional;", false);
        m.visitVarInsn(Opcodes.ALOAD, 9);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PRED, "count", "()Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;", false);
        m.visitVarInsn(Opcodes.ALOAD, 9);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PRED, "components", "()Lnet/minecraft/core/component/DataComponentPredicate;", false);
        m.visitVarInsn(Opcodes.ALOAD, 9);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PRED, "subPredicates", "()Ljava/util/Map;", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, PRED, "<init>",
                "(Ljava/util/Optional;Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;Lnet/minecraft/core/component/DataComponentPredicate;Ljava/util/Map;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
