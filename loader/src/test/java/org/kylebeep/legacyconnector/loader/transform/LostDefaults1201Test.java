package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The 1.20.1 rows of methods whose default 1.21.1 changed or dropped: repair ratio, a container's unsided handler, a bucket's own block check. */
class LostDefaults1201Test implements Opcodes {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/OldAnswers1201";
    private static final String CAPS = "legacyconnector/v1_20_1/Caps1201";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String ITEM = "net/minecraft/world/item/Item";
    private static final String BUCKET = "net/minecraft/world/item/BucketItem";
    private static final String CONTAINER = "net/minecraft/world/level/block/entity/BaseContainerBlockEntity";
    private static final String HANDLER = "()Lnet/neoforged/neoforge/items/IItemHandler;";
    private static final String RATIO = "(L" + STACK + ";)F";
    private static final String OLD = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z";
    private static final String NEW = "(Lnet/minecraft/world/entity/player/Player;" + OLD.substring(1);
    private static final String CAN = "canBlockContainFluid";

    private static ClassNode cls(String name, String sup) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = name;
        c.superName = sup;
        c.interfaces = new ArrayList<>();
        return c;
    }

    /** A method that passes its receiver (and parameters) to one call and returns what it gets. */
    private static MethodNode calling(ClassNode c, String name, String desc, int opcode, String owner, String called, String calledDesc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        int slot = 0;
        if (!owner.equals(STACK) && !owner.equals(ITEM) || opcode == INVOKESPECIAL) m.visitVarInsn(ALOAD, slot);
        for (Type p : Type.getArgumentTypes(desc)) m.visitVarInsn(p.getOpcode(ILOAD), ++slot);
        m.visitMethodInsn(opcode, owner, called, calledDesc, false);
        m.visitInsn(Type.getReturnType(desc).getOpcode(IRETURN));
        m.maxStack = m.maxLocals = 8;
        c.methods.add(m);
        return m;
    }

    private static void migrate(ClassNode... classes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode c : classes) h.add(c);
        for (ClassNode c : classes) Mc1201Migration.apply(c, h);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.getOpcode() + " " + c.owner + "." + c.name + c.desc);
        }
        return out;
    }

    private static List<String> helper(String name, String desc) {
        return List.of(INVOKESTATIC + " " + HELPER + "." + name + desc);
    }

    /** The super call became the one helper call (beside the marks every redirected super call of an override gets). */
    private static void assertAsks(String name, String desc, MethodNode m) {
        List<String> calls = calls(m);
        assertTrue(calls.contains(helper(name, desc).get(0)), calls.toString());
        assertTrue(calls.stream().noneMatch(c -> c.startsWith(INVOKESPECIAL + " ")), calls.toString());
    }

    @Test
    void theRepairRatioIsReadAndInheritedThroughTheHelper() {
        ClassNode reader = cls("test/Repairer", "java/lang/Object");
        MethodNode ofStack = calling(reader, "ofStack", "(L" + STACK + ";)F", INVOKEVIRTUAL, STACK, "getXpRepairRatio", "()F");
        MethodNode ofItem = calling(reader, "ofItem", "(L" + ITEM + ";L" + STACK + ";)F", INVOKEVIRTUAL, ITEM, "getXpRepairRatio", RATIO);
        ClassNode wand = cls("test/Wand", ITEM), pick = cls("test/Pick", "net/minecraft/world/item/PickaxeItem");
        MethodNode inWand = calling(wand, "getXpRepairRatio", RATIO, INVOKESPECIAL, ITEM, "getXpRepairRatio", RATIO);
        MethodNode inPick = calling(pick, "getXpRepairRatio", RATIO, INVOKESPECIAL, pick.superName, "getXpRepairRatio", RATIO);

        migrate(reader, wand, pick);

        assertEquals(helper("repairRatio", "(L" + STACK + ";)F"), calls(ofStack));
        assertEquals(helper("repairRatio", "(L" + ITEM + ";L" + STACK + ";)F"), calls(ofItem));
        String superRatio = "(L" + ITEM + ";L" + STACK + ";)F";
        assertAsks("superRepairRatio", superRatio, inWand);
        assertAsks("superRepairRatio", superRatio, inPick); // a super call to a game subclass of Item
    }

    @Test
    void aSuperCallForTheUnsidedHandlerAsksTheDefault() {
        ClassNode box = cls("test/Box", CONTAINER), chest = cls("test/Crate", "net/minecraft/world/level/block/entity/ChestBlockEntity");
        MethodNode inBox = calling(box, "createUnSidedHandler", HANDLER, INVOKESPECIAL, CONTAINER, "createUnSidedHandler", HANDLER);
        MethodNode inChest = calling(chest, "createUnSidedHandler", HANDLER, INVOKESPECIAL, chest.superName, "createUnSidedHandler", HANDLER);

        migrate(box, chest);

        String desc = "(Ljava/lang/Object;)Lnet/neoforged/neoforge/items/IItemHandler;";
        for (MethodNode m : List.of(inBox, inChest)) {
            assertTrue(calls(m).contains(INVOKESTATIC + " " + CAPS + ".defaultUnSidedHandler" + desc), calls(m).toString());
            assertTrue(calls(m).stream().noneMatch(c -> c.startsWith(INVOKESPECIAL + " ")), calls(m).toString());
        }
    }

    private static MethodNode declared(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    /** The game asks with the player first: the bridge calls the mod's three-argument method, whose super call must not come back through the bridge. */
    @Test
    void aBucketsOwnBlockCheckIsBridgedWithoutRecursion() {
        ClassNode bucket = cls("test/Bucket", BUCKET), child = cls("test/BigBucket", "test/Bucket");
        MethodNode own = calling(bucket, CAN, OLD, INVOKESPECIAL, BUCKET, CAN, OLD);

        migrate(bucket, child);

        MethodNode bridge = declared(bucket, CAN, NEW);
        assertNotNull(bridge, "the form the game calls");
        List<String> bridged = calls(bridge);
        assertEquals(INVOKEVIRTUAL + " test/Bucket." + CAN + OLD, bridged.get(bridged.size() - 1));
        // super.canBlockContainFluid reaches the game's own class, not the bridge again (INVOKESPECIAL) nor a method 1.21.1 lacks
        List<String> up = calls(own).stream().filter(c -> c.contains("." + CAN + "(")).toList();
        assertEquals(List.of(INVOKESPECIAL + " " + BUCKET + "." + CAN + NEW), up);
        assertNull(declared(child, CAN, NEW), "it inherits its parent's bridge");
    }

    /** A call from outside asks the container's own override; only a super call takes the plain view. */
    @Test
    void aCallOfAContainersUnsidedHandlerReachesItsOverride() {
        ClassNode chest = cls("test/Chest", CONTAINER), reader = cls("test/Reader", "java/lang/Object");
        MethodNode ofContainer = calling(reader, "ofContainer", "(L" + CONTAINER + ";)Lnet/neoforged/neoforge/items/IItemHandler;", INVOKEVIRTUAL, CONTAINER,
                "createUnSidedHandler", HANDLER);
        MethodNode inherited = calling(reader, "inherited", "(Ltest/Chest;)Lnet/neoforged/neoforge/items/IItemHandler;", INVOKEVIRTUAL, chest.name,
                "createUnSidedHandler", HANDLER);

        migrate(chest, reader);

        assertTrue(calls(ofContainer).toString().contains(CAPS + ".unSidedHandler("), calls(ofContainer).toString());
        assertTrue(calls(inherited).toString().contains(CAPS + ".unSidedHandler("), calls(inherited).toString());
    }
}
