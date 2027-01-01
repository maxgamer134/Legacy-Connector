package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Run-time code that uses data generation classes of the game keeps what 1.21.1 still does or the layer translates. */
class DatagenCounterparts1201Test implements Opcodes {
    private static final String LOOT = "net/minecraft/data/loot/BlockLootSubProvider", VANILLA = "net/minecraft/data/loot/packs/VanillaBlockLoot";
    private static final String TABLE = "Lnet/minecraft/world/level/storage/loot/LootTable$Builder;", BLOCK = "Lnet/minecraft/world/level/block/Block;";
    private static final String ENTRY = "Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;";
    private static final String SPECIAL = "net/minecraft/data/recipes/SpecialRecipeBuilder", SERIALIZER = "Lnet/minecraft/world/item/crafting/RecipeSerializer;";

    private static final Mc1201Hierarchy GAME = new Mc1201Hierarchy();
    private static final DatagenCounterparts1201 NOW = new DatagenCounterparts1201(Mc1201Tables.get(), GAME::minecraftAncestors);

    private static MethodInsnNode call(int op, String owner, String name, String desc) {
        return new MethodInsnNode(op, owner, name, desc, false);
    }

    private static Datagen1201.Stats apply(ClassNode... jar) {
        return Datagen1201.apply(List.of(jar), s -> false, s -> false, s -> false, s -> false, NOW::has);
    }

    private static ClassNode cls(String name) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static MethodNode method(ClassNode n, String desc, int stack, AbstractInsnNode... code) {
        MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "m" + n.methods.size(), desc, null, null);
        for (AbstractInsnNode in : code) m.instructions.add(in);
        m.maxStack = stack;
        m.maxLocals = 4;
        n.methods.add(m);
        return m;
    }

    @Test
    void whatTheTablesOrTheGameHave() {
        assertTrue(NOW.has(call(INVOKESPECIAL, VANILLA, "<init>", "()V")));
        assertTrue(NOW.has(new TypeInsnNode(NEW, VANILLA)));
        assertTrue(NOW.has(call(INVOKESTATIC, LOOT, "createSilkTouchDispatchTable", "(" + BLOCK + ENTRY + ")" + TABLE)));
        assertTrue(NOW.has(call(INVOKESTATIC, VANILLA, "createSilkTouchDispatchTable", "(" + BLOCK + ENTRY + ")" + TABLE)), "through the subclass");
        assertTrue(NOW.has(call(INVOKEVIRTUAL, VANILLA, "createSingleItemTable", "(Lnet/minecraft/world/level/ItemLike;)" + TABLE)));
        assertTrue(NOW.has(new FieldInsnNode(GETSTATIC, LOOT, "HAS_NO_SILK_TOUCH", "Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition$Builder;")));
        assertTrue(NOW.has(call(INVOKESTATIC, SPECIAL, "special", "(" + SERIALIZER + ")L" + SPECIAL + ";")));
        assertTrue(NOW.has(call(INVOKEVIRTUAL, SPECIAL, "save", "(Ljava/util/function/Consumer;Ljava/lang/String;)V")));
    }

    @Test
    void whatNeitherHas() {
        assertFalse(NOW.has(call(INVOKESTATIC, LOOT, "createGrassDrops", "(" + BLOCK + ")" + TABLE)), "it belongs to an object");
        assertFalse(NOW.has(call(INVOKEVIRTUAL, SPECIAL, "save", "(Ljava/util/function/Consumer;)V")));
        assertFalse(NOW.has(call(INVOKESPECIAL, LOOT, "<init>", "()V")));
        assertFalse(NOW.has(new TypeInsnNode(NEW, "net/minecraft/data/NoSuchProvider")));
        assertFalse(NOW.has(call(INVOKESTATIC, "m/data/MyProvider", "make", "()V")), "not the game's");
    }

    /** The drops of an ore, built at each loot load with a helper object the class keeps. */
    @Test
    void aBlocksDropsBuiltInTheGameStay() {
        ClassNode n = cls("m/core/Helpers");
        MethodInsnNode table = call(INVOKESTATIC, LOOT, "createSilkTouchDispatchTable", "(" + BLOCK + ENTRY + ")" + TABLE);
        MethodNode ore = method(n, "(" + BLOCK + ENTRY + ")" + TABLE, 2, new VarInsnNode(ALOAD, 0), new VarInsnNode(ALOAD, 1), table, new InsnNode(ARETURN));
        Datagen1201.Stats stats = apply(n);
        assertTrue(ore.instructions.contains(table));
        assertEquals(0, stats.methods);
        assertTrue(stats.lost.isEmpty(), stats.lost.toString());
    }

    /** A recipe loader: everything it can still make is made, what it cannot is named. */
    @Test
    void aLoaderLosesOnlyWhatCannotBeMade() {
        ClassNode n = cls("m/recipe/Loader");
        MethodInsnNode save = call(INVOKEVIRTUAL, SPECIAL, "save", "(Ljava/util/function/Consumer;Ljava/lang/String;)V");
        MethodInsnNode own = call(INVOKESTATIC, "m/recipe/Loader", "shaped", "(Ljava/util/function/Consumer;)V");
        MethodInsnNode lost = call(INVOKESTATIC, "net/minecraft/data/recipes/NoSuchRecipeBuilder", "make", "(Ljava/util/function/Consumer;)V");
        MethodNode init = method(n, "(Ljava/util/function/Consumer;)V", 3,
                new InsnNode(ACONST_NULL), call(INVOKESTATIC, SPECIAL, "special", "(" + SERIALIZER + ")L" + SPECIAL + ";"), new VarInsnNode(ALOAD, 0),
                new org.objectweb.asm.tree.LdcInsnNode("m:copy"), save, new VarInsnNode(ALOAD, 0), own, new VarInsnNode(ALOAD, 0), lost, new InsnNode(RETURN));
        Datagen1201.Stats stats = apply(n);
        assertTrue(init.instructions.contains(save));
        assertTrue(init.instructions.contains(own));
        assertFalse(init.instructions.contains(lost));
        assertEquals("{m/recipe/Loader=[m0 (only without: NoSuchRecipeBuilder.make)]}", stats.lost.toString());
        assertTrue(stats.reframed.contains("m/recipe/Loader"));
    }

    private static org.objectweb.asm.tree.InvokeDynamicInsnNode reference(int tag, String owner, String name, String desc) {
        return new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "()Ljava/util/function/Consumer;", new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC,
                "java/lang/invoke/LambdaMetafactory", "metafactory", "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                org.objectweb.asm.Type.getType("(Ljava/lang/Object;)V"), new org.objectweb.asm.Handle(tag, owner, name, desc, false), org.objectweb.asm.Type.getType("(Ljava/lang/Object;)V"));
    }

    /** In a method that is cut, a reference to a missing member takes its statement along; one to a member of the game or of the mod stays. */
    @Test
    void aReferenceToWhatIsGoneGoesWithItsStatement() {
        ClassNode n = cls("m/recipe/Loader");
        var gone = reference(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "net/minecraft/data/recipes/NoSuchRecipeBuilder", "make", "(Ljava/lang/Object;)V");
        var there = reference(org.objectweb.asm.Opcodes.H_INVOKESTATIC, SPECIAL, "special", "(" + SERIALIZER + ")L" + SPECIAL + ";");
        var mine = reference(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "m/recipe/Loader", "one", "(Ljava/lang/Object;)V");
        MethodInsnNode[] each = new MethodInsnNode[3];
        for (int i = 0; i < 3; i++) each[i] = call(INVOKESTATIC, "m/recipe/Loader", "each", "(Ljava/util/function/Consumer;)V");
        MethodNode init = method(n, "()V", 1, there, each[0], gone, each[1], mine, each[2],
                new InsnNode(ACONST_NULL), call(INVOKESTATIC, "net/minecraft/data/recipes/NoSuchRecipeBuilder", "direct", "(Ljava/lang/Object;)V"), new InsnNode(RETURN));
        MethodNode only = method(n, "()V", 1, reference(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "net/minecraft/data/recipes/NoSuchRecipeBuilder", "make", "(Ljava/lang/Object;)V"),
                call(INVOKESTATIC, "m/recipe/Loader", "each", "(Ljava/util/function/Consumer;)V"), new InsnNode(RETURN));
        Datagen1201.Stats stats = apply(n);
        assertFalse(init.instructions.contains(gone));
        assertFalse(init.instructions.contains(each[1]));
        assertTrue(init.instructions.contains(there) && init.instructions.contains(mine));
        assertEquals(3, only.instructions.size(), "nothing to cut: created, and it fails only when called");
        assertEquals("{m/recipe/Loader=[m0 (only without: NoSuchRecipeBuilder.direct, NoSuchRecipeBuilder.make, with Loader.each)]}", stats.lost.toString());
    }

    /** The same call in a provider of the mod is data generation, as before. */
    @Test
    void aProviderIsStillAShell() {
        ClassNode n = cls("m/data/MyLoot");
        n.superName = LOOT;
        MethodNode add = method(n, "()V", 2, new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                call(INVOKESTATIC, LOOT, "createSilkTouchDispatchTable", "(" + BLOCK + ENTRY + ")" + TABLE), new InsnNode(POP), new InsnNode(RETURN));
        apply(n);
        assertEquals("java/lang/Object", n.superName);
        for (AbstractInsnNode in : add.instructions) assertFalse(in instanceof MethodInsnNode);
    }
}
