package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Members a 1.16.5 mod reaches in play that failed when reached: a class of that version comes out with the helper's call. */
class RareCallRows1165Test implements Opcodes {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/RareCalls1165.", CRIT = "net/minecraft/advancements/critereon/";
    private static final String TAG = "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171;";

    private static List<String> after(AbstractInsnNode... body) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "test/Caller";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, "test", "()V", null, null);
        for (AbstractInsnNode in : body) m.instructions.add(in);
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 30;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.loadChain(ForwardStage.chainFrom("1.16.5")));
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode call) out.add(call.owner + "." + call.name + call.desc);
            if (in instanceof TypeInsnNode t) out.add((t.getOpcode() == NEW ? "new " : "cast ") + t.desc);
        }
        return out;
    }

    private static void made(String type, String desc, String helper) {
        List<AbstractInsnNode> body = new ArrayList<>(List.of(new TypeInsnNode(NEW, type), new InsnNode(DUP)));
        for (var arg : org.objectweb.asm.Type.getArgumentTypes(desc)) body.add(new InsnNode(arg.getSort() < org.objectweb.asm.Type.ARRAY ? ICONST_0 : ACONST_NULL));
        body.add(new MethodInsnNode(INVOKESPECIAL, type, "<init>", desc, false));
        List<String> calls = after(body.toArray(AbstractInsnNode[]::new));
        assertTrue(calls.stream().anyMatch(c -> c.startsWith(helper)), helper + " in " + calls);
        assertTrue(calls.stream().noneMatch(c -> c.startsWith("new ")), "nothing is made without its constructor: " + calls);
    }

    private static void goes(int opcode, String owner, String name, String desc, String helper) {
        List<String> calls = after(new MethodInsnNode(opcode, owner, name, desc, opcode == INVOKEINTERFACE));
        assertTrue(calls.stream().anyMatch(c -> c.startsWith(helper)), helper + " in " + calls);
    }

    @Test
    void predicatesMadeWhole() {
        String state = "L" + CRIT + "StatePropertiesPredicate;", item = "L" + CRIT + "ItemPredicate;", flag = "Ljava/lang/Boolean;", entity = "L" + CRIT + "EntityPredicate;";
        made(CRIT + "BlockPredicate", "(" + TAG + "Lnet/minecraft/world/level/block/Block;" + state + "L" + CRIT + "NbtPredicate;)V", HELPER + "newBlock(");
        made(CRIT + "FluidPredicate", "(" + TAG + "Lnet/minecraft/world/level/material/Fluid;" + state + ")V", HELPER + "newFluid(");
        made(CRIT + "DamageSourcePredicate", "(" + flag.repeat(8) + entity.repeat(2) + ")V", HELPER + "newDamageSource(");
        made(CRIT + "EntityEquipmentPredicate", "(" + item.repeat(6) + ")V", HELPER + "newEquipment(");
    }

    @Test
    void answersOf1165() {
        String misc = "org/kylebeep/legacyconnector/v1_16_5/migrate/Misc1165.", name = "net/minecraft/resources/ResourceLocation", box = "(Lnet/minecraft/world/phys/AABB;)";
        List<String> calls = after(new TypeInsnNode(NEW, name), new InsnNode(DUP), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKESPECIAL, name, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V", false));
        assertTrue(calls.contains(misc + "namespace(Ljava/lang/String;)Ljava/lang/String;"), calls.toString());
        assertTrue(calls.contains(name + ".<init>(Ljava/lang/String;Ljava/lang/String;)V"), calls.toString());
        goes(INVOKESTATIC, "net/minecraft/util/Mth", "clamp", "(III)I", misc + "clamp(");
        goes(INVOKESTATIC, "net/minecraft/world/phys/shapes/Shapes", "create", box + "Lnet/minecraft/world/phys/shapes/VoxelShape;", misc + "shape(");
        String nbt = "Lnet/minecraft/nbt/CompoundTag;", update = "(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/util/datafix/DataFixTypes;" + nbt + "II)" + nbt;
        goes(INVOKESTATIC, "net/minecraft/nbt/NbtUtils", "update", update, "org/kylebeep/legacyconnector/v1_16_5/migrate/NbtDisplay1165.update(");
        goes(INVOKEVIRTUAL, "net/minecraft/world/item/ItemStack", "getHoverName", "()Lnet/minecraft/network/chat/Component;", "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat.getHoverName(");
    }

    /** Names that are only in a registry today. */
    @Test
    void namesAreAskedOfTheRegistry() {
        String to = "org/kylebeep/legacyconnector/v1_20_1/migrate/GameObjectCompat.", event = "net/minecraft/world/level/gameevent/GameEvent", part = "net/minecraft/data/BlockFamily$Variant";
        goes(INVOKEVIRTUAL, event, "getName", "()Ljava/lang/String;", to + "gameEventName(");
        goes(INVOKEVIRTUAL, part, "getName", "()Ljava/lang/String;", part + ".getRecipeGroup(");
        String hover = "net/minecraft/network/chat/HoverEvent$Action";
        goes(INVOKEVIRTUAL, hover, "getName", "()Ljava/lang/String;", hover + ".getSerializedName(");
        goes(INVOKEINTERFACE, "net/neoforged/neoforge/common/conditions/ICondition", "getID", "()Lnet/minecraft/resources/ResourceLocation;", to + "conditionId(");
    }

    /** The id a mod gave its own kind of cooking recipe is the one the recipe says later. */
    @Test
    void aCookingRecipeKeepsItsId() {
        String recipe = "net/minecraft/world/item/crafting/AbstractCookingRecipe", key = "Lnet/minecraft/resources/ResourceLocation;", food = "Lnet/minecraft/world/item/crafting/CookingBookCategory;";
        List<String> calls = after(new TypeInsnNode(NEW, recipe), new InsnNode(DUP), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(FCONST_0), new InsnNode(ICONST_0), new MethodInsnNode(INVOKESPECIAL, recipe, "<init>", "(Lnet/minecraft/world/item/crafting/RecipeType;"
                + key + "Ljava/lang/String;" + food + "Lnet/minecraft/world/item/crafting/Ingredient;Lnet/minecraft/world/item/ItemStack;FI)V", false));
        assertTrue(calls.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecipeIds.group(" + key + "Ljava/lang/String;)Ljava/lang/String;"), calls.toString());
        goes(INVOKEVIRTUAL, "net/minecraft/advancements/critereon/NbtPredicate", "matches", "(Lnet/minecraft/nbt/Tag;)Z", "org/kylebeep/legacyconnector/v1_20_1/migrate/PredicateCompat.nbtMatches(");
    }

    @Test
    void linesOfAnObjFile() {
        made("net/neoforged/neoforge/client/model/obj/ObjTokenizer", "(Lnet/minecraft/server/packs/resources/Resource;)V",
                "org/kylebeep/legacyconnector/v1_16_5/client/model/obj/ObjReader1165.reader(");
    }

    /** The style adapter comes from one row, the read from another: together they say the same type. */
    @Test
    void aStyleIsReadByTheAdapterTheConstructorMade() {
        String serializer = "net/minecraft/network/chat/Style$Serializer";
        List<String> calls = after(new TypeInsnNode(NEW, serializer), new InsnNode(DUP), new MethodInsnNode(INVOKESPECIAL, serializer, "<init>", "()V", false),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKEVIRTUAL, serializer, "deserialize",
                        "(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lnet/minecraft/network/chat/Style;", false), new InsnNode(POP));
        assertTrue(calls.stream().anyMatch(c -> c.startsWith(HELPER + "readStyle(Ljava/lang/Object;")), calls.toString());
        assertTrue(calls.stream().noneMatch(c -> c.contains(serializer)), "1.21.1's class of that name is no adapter: " + calls);
    }

    @Test
    void eventsAndLoot() {
        String context = "net/minecraft/world/level/storage/loot/LootContext", entity = "net/minecraft/world/entity/";
        goes(INVOKEVIRTUAL, context, "addVisitedCondition", "(Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition;)Z", HELPER + "addVisited(");
        goes(INVOKEVIRTUAL, context, "removeVisitedTable", "(Lnet/minecraft/world/level/storage/loot/LootTable;)V", HELPER + "removeVisited(");
        goes(INVOKEINTERFACE, "net/neoforged/neoforge/common/loot/IGlobalLootModifier", "apply", "(Ljava/util/List;L" + context + ";)Ljava/util/List;", HELPER + "applyModifier(");
        goes(INVOKESTATIC, "net/neoforged/neoforge/event/EventHooks", "getEntitySizeForge", "(L" + entity + "Entity;L" + entity + "Pose;L" + entity
                + "EntityDimensions;F)Lnet/neoforged/neoforge/event/entity/EntityEvent$Size;", HELPER + "entitySize(");
        goes(INVOKESTATIC, "net/neoforged/neoforge/event/EventHooks", "canCreateFluidSource",
                "(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z", HELPER + "canCreateFluidSource(");
        // 1.17 to 1.20.1: the same with a level, and the caller's own answer kept
        goes(INVOKESTATIC, "net/neoforged/neoforge/event/EventHooks", "canCreateFluidSource",
                "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z",
                "org/kylebeep/legacyconnector/v1_20_1/migrate/ApiCompat.canCreateFluidSource(");
        goes(INVOKEVIRTUAL, entity + "player/Player", "drop", "(Z)Z", "org/kylebeep/legacyconnector/v1_15_2/migrate/Wrappers1152.dropSelected(");
    }

    /** A registry says its lifecycle whichever class it is known as (new SimpleRegistry(key, other.getLifecycle())). */
    @Test
    void registriesSayTheirLifecycle() {
        for (String registry : new String[] {"net/minecraft/core/Registry", "net/minecraft/core/DefaultedRegistry"}) {
            goes(INVOKEVIRTUAL, registry, "elementsLifecycle", "()Lcom/mojang/serialization/Lifecycle;", registry + ".registryLifecycle(");
        }
    }
}
