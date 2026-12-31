package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The keys that hooks at the start and the end of often patched 1.12.2 methods get, with the instructions those methods begin and end with. The places ask for
 * these keys ({@code CoremodPlaces1122Test} in the layer's own tests).
 */
class CoremodPlaceKeys1122Test {
    private static final String MC = "net/minecraft/", POS = "L" + MC + "util/math/BlockPos;", STATE = "L" + MC + "block/state/IBlockState;";
    private static final String BIPED = MC + "client/model/ModelBiped", PART = MC + "client/model/ModelRenderer", PLAYER = MC + "entity/player/EntityPlayer";

    private static void key(String expected, String owner, String name, String desc, Consumer<MethodNode> start, Consumer<MethodNode> hook, Consumer<MethodNode> rest) {
        List<CoremodHookDiscovery.Hook> hooks = CoremodHookDiscovery.hooks(node(owner, name, desc, start.andThen(rest)), node(owner, name, desc, start.andThen(hook).andThen(rest)));
        assertEquals(1, hooks.size(), hooks.toString());
        assertEquals(owner + "." + name + desc + "#" + expected, hooks.getFirst().site());
    }

    private static ClassNode node(String owner, String name, String desc, Consumer<MethodNode> body) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        body.accept((MethodNode) n.visitMethod(Opcodes.ACC_PUBLIC, name, desc, null, null));
        return n;
    }

    private static void load(MethodNode m, int... vars) {
        for (int v : vars) m.visitVarInsn(Opcodes.ALOAD, v);
    }

    private static void hook(MethodNode m, String desc) {
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "hook", desc, false);
    }

    private static final Consumer<MethodNode> NOTHING = m -> {};

    @Test
    void theStartOfSetBlockState() {
        String desc = "(" + POS + STATE + "I)Z";
        key("after:aload 1", MC + "world/World", "func_180501_a", desc, NOTHING, m -> {
            load(m, 0, 1, 2);
            m.visitVarInsn(Opcodes.ILOAD, 3);
            hook(m, "(L" + MC + "world/World;" + POS + STATE + "I)V");
        }, m -> {
            load(m, 0, 1);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, MC + "world/World", "func_189509_E", "(" + POS + ")Z", false);
            m.visitInsn(Opcodes.IRETURN);
        });
    }

    /** Hooks that keep a slot locked: the key of the click's start, and whether the click goes on when the hook answers true. */
    @Test
    void theStartOfAClickAndOfADrop() {
        String box = MC + "inventory/Container", stack = "L" + MC + "item/ItemStack;", click = "(IIL" + MC + "inventory/ClickType;L" + PLAYER + ";)" + stack;
        Consumer<MethodNode> empty = m -> m.visitFieldInsn(Opcodes.GETSTATIC, MC + "item/ItemStack", "field_190927_a", stack);
        for (int jump : new int[] {Opcodes.IFEQ, Opcodes.IFNE}) {
            Consumer<MethodNode> locked = m -> {
                load(m, 0);
                m.visitVarInsn(Opcodes.ILOAD, 1);
                load(m, 4);
                hook(m, "(L" + box + ";IL" + PLAYER + ";)Z");
                Label on = new Label();
                m.visitJumpInsn(jump, on);
                empty.accept(m);
                m.visitInsn(Opcodes.ARETURN);
                m.visitLabel(on);
            };
            Consumer<MethodNode> rest = m -> {
                empty.accept(m);
                m.visitVarInsn(Opcodes.ASTORE, 5);
                load(m, 4);
                m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "field_71071_by", "L" + MC + "entity/player/InventoryPlayer;");
                m.visitVarInsn(Opcodes.ASTORE, 6);
                load(m, 5);
                m.visitInsn(Opcodes.ARETURN);
            };
            key("head", box, "func_184996_a", click, NOTHING, locked, rest);
            var hooks = CoremodHookDiscovery.hooks(node(box, "func_184996_a", click, rest), node(box, "func_184996_a", click, locked.andThen(rest)));
            assertEquals(jump == Opcodes.IFNE ? CoremodHookDiscovery.RETURNS_ON_FALSE : "", hooks.getFirst().combineOp());
        }
        key("after:aload 0", PLAYER, "func_71040_bB", "(Z)L" + MC + "entity/item/EntityItem;", NOTHING, m -> {
            load(m, 0);
            m.visitVarInsn(Opcodes.ILOAD, 1);
            hook(m, "(L" + PLAYER + ";Z)Z");
            Label on = new Label();
            m.visitJumpInsn(Opcodes.IFEQ, on);
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
            m.visitLabel(on);
        }, m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "field_71071_by", "L" + MC + "entity/player/InventoryPlayer;");
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ARETURN);
        });
    }

    @Test
    void theStartOfAnItemEntitysDamage() {
        key("after:aload 0", MC + "entity/item/EntityItem", "func_70097_a", "(L" + MC + "util/DamageSource;F)Z", NOTHING, m -> {
            load(m, 0, 1);
            m.visitVarInsn(Opcodes.FLOAD, 2);
            hook(m, "(L" + MC + "entity/item/EntityItem;L" + MC + "util/DamageSource;F)Z");
            Label on = new Label();
            m.visitJumpInsn(Opcodes.IFEQ, on);
            m.visitInsn(Opcodes.ICONST_0);
            m.visitInsn(Opcodes.IRETURN);
            m.visitLabel(on);
        }, m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, MC + "entity/item/EntityItem", "field_70170_p", "L" + MC + "world/World;");
            m.visitFieldInsn(Opcodes.GETFIELD, MC + "world/World", "field_72995_K", "Z");
            m.visitInsn(Opcodes.IRETURN);
        });
    }

    @Test
    void theStartAndTheEndOfAPlayersTick() {
        Consumer<MethodNode> hook = m -> {
            load(m, 0);
            hook(m, "(L" + PLAYER + ";)V");
        };
        Consumer<MethodNode> body = m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraftforge/fml/common/FMLCommonHandler", "instance", "()Lnet/minecraftforge/fml/common/FMLCommonHandler;", false);
            m.visitInsn(Opcodes.POP);
            load(m, 0);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PLAYER, "func_184808_cD", "()V", false);
        };
        key("head", PLAYER, "func_70071_h_", "()V", NOTHING, hook, body.andThen(m -> m.visitInsn(Opcodes.RETURN)));
        key("tail", PLAYER, "func_70071_h_", "()V", body, hook, m -> m.visitInsn(Opcodes.RETURN));
    }

    @Test
    void theStartAndTheEndOfAPlayersEyeHeight() {
        key("after:aload 0", PLAYER, "func_70047_e", "()F", NOTHING, m -> {
            load(m, 0);
            hook(m, "(L" + PLAYER + ";)Ljava/lang/Float;");
            m.visitInsn(Opcodes.DUP);
            Label none = new Label();
            m.visitJumpInsn(Opcodes.IFNULL, none);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Float", "floatValue", "()F", false);
            m.visitInsn(Opcodes.FRETURN);
            m.visitLabel(none);
            m.visitInsn(Opcodes.POP);
        }, CoremodPlaceKeys1122Test::eyes);
        key("tail", PLAYER, "func_70047_e", "()F", m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "eyeHeight", "F");
        }, m -> {
            load(m, 0);
            hook(m, "(FL" + PLAYER + ";)F");
        }, m -> m.visitInsn(Opcodes.FRETURN));
    }

    private static void eyes(MethodNode m) {
        load(m, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, PLAYER, "eyeHeight", "F");
        m.visitInsn(Opcodes.FRETURN);
    }

    @Test
    void theLastStatementOfABipedsPose() {
        String desc = "(FFFFFFL" + MC + "entity/Entity;)V";
        Consumer<MethodNode> pose = m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, BIPED, "field_178724_i", "L" + PART + ";");
            m.visitInsn(Opcodes.FCONST_0);
            m.visitFieldInsn(Opcodes.PUTFIELD, PART, "field_78795_f", "F");
        };
        Consumer<MethodNode> loads = m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, BIPED, "field_78116_c", "L" + PART + ";");
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, BIPED, "field_178720_f", "L" + PART + ";");
        };
        Consumer<MethodNode> copy = m -> {
            m.visitMethodInsn(Opcodes.INVOKESTATIC, MC + "client/model/ModelBase", "func_178685_a", "(L" + PART + ";L" + PART + ";)V", false);
            m.visitInsn(Opcodes.RETURN);
        };
        key("after:putfield " + PART + ".field_78795_f F", BIPED, "func_78087_a", desc, pose, m -> {
            load(m, 0, 7);
            hook(m, "(L" + BIPED + ";L" + MC + "entity/Entity;)V");
        }, loads.andThen(copy));
        key("after:getfield " + BIPED + ".field_178720_f L" + PART + ";", BIPED, "func_78087_a", desc, pose.andThen(loads), m -> {
            load(m, 0);
            hook(m, "(L" + BIPED + ";)V");
        }, copy);
    }

    /** A hook at the start that begins with what the method begins with is keyed after that load, any other at the head. */
    @Test
    void theStartAndTheEndOfAnAnswer() {
        String biome = MC + "world/biome/Biome", bench = MC + "inventory/ContainerWorkbench", cow = MC + "client/renderer/entity/RenderCow";
        Consumer<MethodNode> enter = m -> {
            m.visitIntInsn(Opcodes.BIPUSH, 7);
            hook(m, "(I)V");
        };
        Consumer<MethodNode> height = m -> {
            load(m, 1);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, MC + "util/math/BlockPos", "func_177956_o", "()I", false);
            m.visitInsn(Opcodes.I2F);
        };
        key("head", biome, "func_180626_a", "(" + POS + ")F", NOTHING, enter, height.andThen(m -> m.visitInsn(Opcodes.FRETURN)));
        key("tail", biome, "func_180626_a", "(" + POS + ")F", height, m -> {
            m.visitIntInsn(Opcodes.BIPUSH, 7);
            hook(m, "(FI)F");
        }, m -> m.visitInsn(Opcodes.FRETURN));
        key("after:aload 0", bench, "func_75145_c", "(L" + PLAYER + ";)Z", NOTHING, m -> {
            load(m, 0, 1);
            hook(m, "(L" + bench + ";L" + PLAYER + ";)V");
        }, m -> {
            load(m, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, bench, "field_75161_g", "L" + MC + "world/World;");
            m.visitInsn(Opcodes.POP);
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
        });
        Consumer<MethodNode> texture = m -> m.visitFieldInsn(Opcodes.GETSTATIC, cow, "field_110833_a", "L" + MC + "util/ResourceLocation;");
        key("tail", cow, "func_110775_a", "(L" + MC + "entity/passive/EntityCow;)L" + MC + "util/ResourceLocation;", texture, m -> {
            load(m, 0, 1);
            hook(m, "(L" + MC + "util/ResourceLocation;L" + cow + ";L" + MC + "entity/Entity;)L" + MC + "util/ResourceLocation;");
        }, m -> m.visitInsn(Opcodes.ARETURN));
    }
}
