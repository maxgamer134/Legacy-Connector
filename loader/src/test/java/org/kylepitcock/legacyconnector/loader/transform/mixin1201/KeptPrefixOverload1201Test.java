package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Value-modifying injectors that never see the parameters 1.21.1 changed follow the one overload; static handlers of instance targets become instance methods. */
class KeptPrefixOverload1201Test {
    private static final String CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";
    private static final String VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String CC = "Lnet/minecraft/world/inventory/CraftingContainer;";
    private static final String CI = "Lnet/minecraft/world/item/crafting/CraftingInput;";
    private static final String LV = "Lnet/minecraft/world/level/Level;";
    private static final String HP = "Lnet/minecraft/core/HolderLookup$Provider;";
    private static final String IS = "Lnet/minecraft/world/item/ItemStack;";

    private static final java.util.function.Function<String, List<String>> NO = t -> List.of();

    private static MethodNode handler(String desc) {
        return new MethodNode(Opcodes.ACC_PUBLIC, "h", desc, null, null);
    }

    private static AnnotationNode annotation(String desc, Object... kv) {
        AnnotationNode a = new AnnotationNode(desc);
        a.values = new ArrayList<>(List.of(kv));
        return a;
    }

    @Test
    void constantWithoutCapturesFollowsTheOverload() {
        AnnotationNode a = annotation(CONSTANT);
        assertEquals("(" + CI + LV + ")Z", InjectionRepair.keptPrefixOverload(CONSTANT, handler("(I)I"), a, "(" + CC + LV + ")Z", List.of("(" + CI + LV + ")Z"), NO));
        assertEquals("(" + CI + HP + ")" + IS, InjectionRepair.keptPrefixOverload(CONSTANT, handler("(I)I"), a, "(" + CC + ")" + IS,
                List.of("(" + CI + HP + ")" + IS), NO));
        // two overloads with the old return type: not one to follow
        assertNull(InjectionRepair.keptPrefixOverload(CONSTANT, handler("(I)I"), a, "(" + CC + LV + ")Z", List.of("(" + CI + LV + ")Z", "(" + CI + ")Z"), NO));
        // a captured parameter that changed
        assertNull(InjectionRepair.keptPrefixOverload(CONSTANT, handler("(I" + CC + ")I"), a, "(" + CC + LV + ")Z", List.of("(" + CI + LV + ")Z"), NO));
        // the generic bridge next to the real method is not a second choice
        String RI = "Lnet/minecraft/world/item/crafting/RecipeInput;";
        assertEquals("(" + CI + LV + ")Z", InjectionRepair.keptPrefixOverload(CONSTANT, handler("(I)I"), a, "(" + CC + LV + ")Z",
                List.of("(" + CI + LV + ")Z", "(" + RI + LV + ")Z"), t -> t.equals("net/minecraft/world/item/crafting/CraftingInput") ? List.of("net/minecraft/world/item/crafting/RecipeInput") : List.of()));
    }

    @Test
    void argsOnlyVariableByTypeFollowsWhenTheTypeStaysUnique() {
        String bs = "Lnet/minecraft/world/level/block/state/BlockState;";
        String sla = "Lnet/minecraft/world/level/ServerLevelAccessor;";
        String old = "(" + sla + "Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Lnet/minecraft/resources/ResourceLocation;" + bs + ")Z";
        String now = "(" + sla + "Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Lnet/minecraft/resources/ResourceKey;" + bs + ")Z";
        MethodNode h = handler("(" + bs + sla + ")" + bs);
        assertEquals(now, InjectionRepair.keptPrefixOverload(VARIABLE, h, annotation(VARIABLE, "argsOnly", Boolean.TRUE), old, List.of(now), NO));
        assertNull(InjectionRepair.keptPrefixOverload(VARIABLE, h, annotation(VARIABLE), old, List.of(now), NO));
        assertNull(InjectionRepair.keptPrefixOverload(VARIABLE, h, annotation(VARIABLE, "argsOnly", Boolean.TRUE, "ordinal", 0), old, List.of(now), NO));
    }

    @Test
    void staticHandlerBecomesAnInstanceMethod() {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "h", "(Ljava/lang/Object;Ljava/lang/Object;)V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ASTORE, 2));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxLocals = 3;
        InjectionRepair.makeInstance(m);
        assertFalse((m.access & Opcodes.ACC_STATIC) != 0);
        assertEquals(1, ((VarInsnNode) m.instructions.get(0)).var);
        assertEquals(3, ((VarInsnNode) m.instructions.get(1)).var);
        assertTrue(m.maxLocals == 4);
    }
}
