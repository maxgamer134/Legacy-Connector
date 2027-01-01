package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Forge 25 teleporters: the class says which old method it has, and the travel calls go to the helper that calls it. */
class Teleporters1132Test {
    private static final String MC = "net/minecraft/", ENTITY = MC + "world/entity/Entity", HELPER = "org/kylebeep/legacyconnector/v1_13_2/migrate/Teleporters1132";
    private static final String TELEPORTER = "legacyconnector/v1_20_1/net/minecraftforge/common/util/ITeleporter";
    private static final String TYPE = "org/kylebeep/legacyconnector/v1_15_2/migrate/LegacyDimensionType1152";

    private static ClassNode migrate(String source, String superName, List<String> interfaces, MethodNode m) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Own";
        node.superName = superName;
        node.interfaces.addAll(interfaces);
        m.maxStack = 12;
        m.maxLocals = 12;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
        return node;
    }

    private static MethodNode method(String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        return m;
    }

    @Test
    void aTeleporterIsMarked() {
        String desc = "(L" + MC + "world/level/Level;L" + ENTITY + ";F)V";
        ClassNode node = migrate("1.13.2", "java/lang/Object", List.of(TELEPORTER), method("placeEntity", desc));
        assertTrue(node.interfaces.contains(HELPER + "$Placer"), node.interfaces.toString());
        assertEquals(List.of(TELEPORTER), migrate("1.14.4", "java/lang/Object", List.of(TELEPORTER), method("placeEntity", desc)).interfaces);
        node = migrate("1.13.2", MC + "world/level/portal/PortalForcer", List.of(), method("func_180266_a", "(L" + ENTITY + ";F)V"));
        assertTrue(node.interfaces.contains(HELPER + "$PortalPlacer"), node.interfaces.toString());
    }

    /** A bow that says itself what it shoots is asked by the game's search for ammunition. */
    @Test
    void aBowsOwnAmmunition() {
        MethodNode own = new MethodNode(Opcodes.ACC_PROTECTED, "func_185058_h_", "(L" + MC + "world/item/ItemStack;)Z", null, null);
        own.instructions.add(new InsnNode(Opcodes.ICONST_0));
        own.instructions.add(new InsnNode(Opcodes.IRETURN));
        ClassNode node = migrate("1.13.2", MC + "world/item/BowItem", List.of(), own);
        String items = "org/kylebeep/legacyconnector/v1_13_2/migrate/Items1132";
        assertTrue(node.interfaces.contains(items + "$Ammo"), node.interfaces.toString());
        var search = node.methods.stream().filter(m -> m.name.equals("getAllSupportedProjectiles") && m.desc.equals("()Ljava/util/function/Predicate;")).toList();
        assertEquals(1, search.size());
        assertTrue(owners(search.get(0)).contains(items), owners(search.get(0)).toString());
    }

    /** A task's bits and the old path searches; the call names the mod's own task class, which inherits the method. */
    @Test
    void aTasksBitsAndPaths() {
        String goals = "org/kylebeep/legacyconnector/v1_13_2/migrate/Goals1132", nav = MC + "world/entity/ai/navigation/PathNavigation";
        String path = ")L" + MC + "world/level/pathfinder/Path;";
        MethodNode m = method("f", "()V");
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Own", "func_75248_a", "(I)V", false));
        migrate("1.13.2", MC + "world/entity/ai/goal/Goal", List.of(), m);
        assertEquals(List.of(goals), owners(m));
        for (String call : List.of("func_75488_a(DDD", "createPath(L" + MC + "core/BlockPos;")) {
            m = method("f", "()V");
            int at = call.indexOf('(');
            m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, nav, call.substring(0, at), call.substring(at) + path, false));
            migrate("1.13.2", "java/lang/Object", List.of(), m);
            assertEquals(List.of(goals), owners(m), call);
        }
        for (String call : List.of("moveTo(DDDD)Z", "moveTo(L" + ENTITY + ";D)Z")) {
            for (String source : List.of("1.13.2", "1.14.4")) {
                m = method("f", "()V");
                int at = call.indexOf('(');
                m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, nav, call.substring(0, at), call.substring(at), false));
                migrate(source, "java/lang/Object", List.of(), m);
                assertEquals(List.of(source.equals("1.13.2") ? goals : nav), owners(m), source + " " + call);
            }
        }
    }

    @Test
    void theTravelCalls() {
        String player = MC + "server/level/ServerPlayer";
        for (String source : List.of("1.13.2", "1.14.4")) {
            MethodNode m = method("f", "()V");
            m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, player, "changeDimension", "(L" + TYPE + ";L" + TELEPORTER + ";)L" + ENTITY + ";", false));
            migrate(source, "java/lang/Object", List.of(), m);
            assertEquals(List.of(source.equals("1.13.2") ? HELPER : "org/kylebeep/legacyconnector/v1_15_2/migrate/Dims1152"), owners(m));
        }
        MethodNode m = method("f", "()V");
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MC + "server/players/PlayerList", "changePlayerDimension",
                "(L" + player + ";L" + TYPE + ";L" + TELEPORTER + ";)V", false));
        migrate("1.13.2", "java/lang/Object", List.of(), m);
        assertEquals(List.of(HELPER), owners(m));
    }

    /** Methods 1.14 gave another shape: the mod's own is asked under the new one. */
    @Test
    void theOldShapesAreAsked() {
        String mob = MC + "world/entity/Mob", vec = "L" + MC + "world/phys/Vec3;", mover = "L" + MC + "world/entity/MoverType;";
        for (String[] c : new String[][] {{mob, "func_70692_ba", "()Z", "removeWhenFarAway(D)Z"}, {ENTITY, "func_70091_d", "(" + mover + "DDD)V", "move(" + mover + vec + ")V"},
                {MC + "world/entity/LivingEntity", "func_191986_a", "(FFF)V", "travel(" + vec + ")V"},
                {MC + "world/entity/projectile/AbstractArrow", "func_203046_b", "(L" + MC + "world/phys/HitResult;)V", "onHitEntity(L" + MC + "world/phys/EntityHitResult;)V"}}) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, c[1], c[2], null, null);
            if (c[2].endsWith("Z")) m.instructions.add(new InsnNode(Opcodes.ICONST_0));
            m.instructions.add(new InsnNode(c[2].endsWith("Z") ? Opcodes.IRETURN : Opcodes.RETURN));
            ClassNode node = migrate("1.13.2", c[0], List.of(), m);
            assertTrue(node.methods.stream().anyMatch(n -> (n.name + n.desc).equals(c[3])), c[3] + " in " + node.methods.stream().map(n -> n.name + n.desc).toList());
        }
    }

    /** What a 1.13 effect says of itself, called on the mod's own class: setBeneficial, isBadEffect, an attribute modifier with a numbered operation. */
    @Test
    void whatAnEffectSaysOfItself() {
        String effect = MC + "world/effect/MobEffect", v = "org/kylebeep/legacyconnector/v1_13_2/migrate/Entity1132";
        for (String call : List.of("func_188413_j()L" + effect + ";", "func_76398_f()Z",
                "func_111184_a(L" + MC + "world/entity/ai/attributes/Attribute;Ljava/lang/String;DI)L" + effect + ";")) {
            MethodNode m = method("f", "()V");
            int at = call.indexOf('(');
            m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "mod/Own", call.substring(0, at), call.substring(at), false));
            migrate("1.13.2", effect, List.of(), m);
            assertEquals(List.of(v), owners(m), call);
        }
    }

    /** 1.13's getAllInBox gave a new position per step, its mutable sister one moving position: only the second is today's betweenClosed. */
    @Test
    void thePositionsOfABox() {
        String pos = MC + "core/BlockPos", pair = "(L" + pos + ";L" + pos + ";)Ljava/lang/Iterable;", ints = "(IIIIII)Ljava/lang/Iterable;";
        MethodNode m = method("f", "()V");
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, pos, "func_191532_a", ints, false));
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, pos, "func_177980_a", pair, false));
        migrate("1.13.2", "java/lang/Object", List.of(), m);
        List<String> out = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).name + ((MethodInsnNode) i).desc).toList();
        assertEquals(List.of("allInBox" + pair, "allInBox" + ints), out);
        Mcp1165Names names = Mcp1165Names.get("1.13.2");
        org.junit.jupiter.api.Assumptions.assumeTrue(names.available(), "no 1.13.2 name table");
        assertEquals("betweenClosed", names.memberName("func_177975_b"));
        org.junit.jupiter.api.Assertions.assertNotEquals("betweenClosed", names.memberName("func_177980_a"));
    }

    /** Members a grave's search for a place asks: each goes to its replacement, none stays under its old id. */
    @Test
    void placesAndGear() {
        String state = "L" + MC + "world/level/block/state/BlockState;", v = "org/kylebeep/legacyconnector/v1_13_2/migrate/";
        MethodNode m = method("f", "()V");
        String[][] calls = {{MC + "core/BlockPos", "func_177954_c", "(DDD)D"}, {MC + "core/BlockPos", "func_177957_d", "(DDD)D"},
                {MC + "core/BlockPos", "func_185332_f", "(III)D"}, {MC + "server/level/ServerLevel", "func_175664_x", "(L" + MC + "core/BlockPos;)Z"},
                {"org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment", "func_185260_a", "(L" + MC + "world/entity/LivingEntity;)Ljava/util/List;"},
                {MC + "world/level/block/Block", "func_149637_q", "(" + state + ")Z"}, {MC + "world/level/block/state/BlockState", "func_185898_k", "()Z"},
                {MC + "world/level/block/state/BlockState", "func_185915_l", "()Z"}};
        for (int i = calls.length - 1; i >= 0; i--) m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, calls[i][0], calls[i][1], calls[i][2], false));
        migrate("1.13.2", "java/lang/Object", List.of(), m);
        List<String> out = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).name).toList();
        assertEquals(List.of("distToLowCornerSqr", "distToCenterSqr", "distance", "checkLight", "enchantedGear", "isBlockNormalCube", "isSolidCube", "isNormalCube"), out);
        assertEquals(List.of(v + "World1132", v + "World1132", v + "Entity1132", v + "BlockQueries1132", v + "Blocks1132", v + "Blocks1132"), owners(m).subList(2, 8));
    }

    /** A block class that answers for its cubes itself is marked, and its super calls go to 1.13's own answer. */
    @Test
    void aBlocksOwnCubes() {
        String state = "L" + MC + "world/level/block/state/BlockState;", block = MC + "world/level/block/Block", v = "org/kylebeep/legacyconnector/v1_13_2/migrate/";
        for (String[] c : new String[][] {{"func_149637_q", "SolidCube", "plainBlockNormalCube"}, {"func_149721_r", "NormalCube", "plainNormalCube"}}) {
            MethodNode m = method(c[0], "(" + state + ")Z");
            m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESPECIAL, block, c[0], "(" + state + ")Z", false));
            ClassNode node = migrate("1.13.2", block, List.of(), m);
            assertTrue(node.interfaces.contains(v + "Blocks1132$" + c[1]), node.interfaces.toString());
            // the guard every such super call gets (SuperCalls) is around it: the calls of the helper class are what counts
            assertEquals(List.of(c[2]), Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode call && call.owner.equals(v + "BlockQueries1132"))
                    .map(i -> ((MethodInsnNode) i).name).toList());
        }
    }

    /** Forge 25's own data of an entity had the name 1.14 gave to the data manager: told apart by what they answer. */
    @Test
    void anEntitysOwnData() {
        String nbt = "()L" + MC + "nbt/CompoundTag;", synced = "()L" + MC + "network/syncher/SynchedEntityData;";
        MethodNode m = method("f", "()V");
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MC + "server/level/ServerPlayer", "getEntityData", nbt, false));
        m.instructions.insert(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ENTITY, "getEntityData", synced, false));
        migrate("1.13.2", "java/lang/Object", List.of(), m);
        assertEquals(List.of("getEntityData(L" + ENTITY + ";)L" + MC + "network/syncher/SynchedEntityData;", "getPersistentData" + nbt),
                Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).name + ((MethodInsnNode) i).desc).toList());
    }

    private static List<String> owners(MethodNode m) {
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).owner).toList();
    }
}
