package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

class ForwardCallsTest {
    private static final String P = "legacyconnector/v1_7_10/";

    private static Hierarchy hierarchy() {
        return new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_6_4);
    }

    /** A class with one method whose body is the given instructions. */
    private static ClassNode with(AbstractInsnNode... insns) {
        ClassNode node = new ClassNode();
        node.name = "my/Mod";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        for (AbstractInsnNode i : insns) m.instructions.add(i);
        node.methods.add(m);
        return node;
    }

    private static List<String> body(ClassNode node) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i = node.methods.get(0).instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode m) out.add(m.getOpcode() + " " + m.owner + "." + m.name + m.desc);
            else if (i instanceof FieldInsnNode f) out.add(f.getOpcode() + " " + f.owner + "." + f.name + ":" + f.desc);
            else if (i instanceof TypeInsnNode t) out.add(t.getOpcode() + " " + t.desc);
            else out.add("op" + i.getOpcode());
        }
        return out;
    }

    @Test
    void getTagListBecomesAHelperCallWithTheReceiverFirst() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/nbt/NBTTagCompound", "getTagList",
                "(Ljava/lang/String;)L" + P + "net/minecraft/nbt/NBTTagList;"));
        assertEquals(1, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        assertEquals(List.of("184 legacyconnector/v1_6_4/forward/Forward164.getTagList(L" + P + "net/minecraft/nbt/NBTTagCompound;Ljava/lang/String;)L"
                + P + "net/minecraft/nbt/NBTTagList;"), body(node));
    }

    /** Forge 1.4.7, 1.5.2 and 1.6.4: getInt() is getInt(-1). A mod that made the setting with a decimal default (1.4.7 MiscPeripherals: -1.0) got -1, where 1.7's throws. */
    @Test
    void aSettingThatIsNoWholeNumberIsAskedInTheOldWay() {
        for (LegacyVersion version : List.of(LegacyVersion.V1_4_7, LegacyVersion.V1_5_2, LegacyVersion.V1_6_4)) {
            ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraftforge/common/config/Property", "getInt", "()I"),
                    new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraftforge/common/config/Property", "getInt", "(I)I"));
            assertEquals(1, ForwardCalls.apply(node, new Hierarchy(ShimIndex.empty(), null, Map.of(), version), version), version.id());
            assertEquals(List.of("184 legacyconnector/v1_6_4/forward/Forward164.settingNumber(L" + P + "net/minecraftforge/common/config/Property;)I",
                    "182 " + P + "net/minecraftforge/common/config/Property.getInt(I)I"), body(node), version.id());
        }
    }

    @Test
    void addChatMessageWrapsTheStringAndFindsTheRuleOnASuperclass() {
        // the call goes through a subclass the rule does not name
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/entity/player/EntityPlayer", "addChatMessage", "(Ljava/lang/String;)V"));
        assertEquals(1, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        List<String> b = body(node);
        assertEquals(List.of("187 " + P + "net/minecraft/util/ChatComponentText", "op90", "op95",
                "183 " + P + "net/minecraft/util/ChatComponentText.<init>(Ljava/lang/String;)V",
                "182 " + P + "net/minecraft/entity/player/EntityPlayer.addChatMessage(L" + P + "net/minecraft/util/IChatComponent;)V"), b);
    }

    @Test
    void usernameFieldBecomesAGetterOnTheModsOwnPlayerSubclass() {
        Hierarchy h = hierarchy();
        h.addLocal(new ClassInfo("my/Player", P + "net/minecraft/entity/player/EntityPlayer", List.of(), Opcodes.ACC_PUBLIC));
        ClassNode node = with(new FieldInsnNode(Opcodes.GETFIELD, "my/Player", "username", "Ljava/lang/String;"));
        assertEquals(1, ForwardCalls.apply(node, h, LegacyVersion.V1_6_4));
        assertEquals(List.of("182 my/Player.getCommandSenderName()Ljava/lang/String;"), body(node));
    }

    @Test
    void aStaticOriginalOfAReceiverFirstHelperGetsANullReceiverUnderItsArguments() {
        // 1.5.2's BlockFlowerPot.getMetaForPlant(stack) is static: nothing is on the stack for the helper's receiver parameter
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESTATIC, P + "net/minecraft/block/BlockFlowerPot", "getMetaForPlant",
                "(L" + P + "net/minecraft/item/ItemStack;)I"));
        assertEquals(1, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_5_2));
        List<String> b = body(node);
        assertEquals(List.of("op58", "op1", "op25",
                "184 legacyconnector/v1_6_4/forward/Forward152Calls.getMetaForPlant(L" + P + "net/minecraft/block/BlockFlowerPot;L" + P + "net/minecraft/item/ItemStack;)I"), b);
        assertTrue(node.methods.get(0).maxLocals >= 1);
    }

    @Test
    void everyForwardTableParsesAndEveryFieldWriteHelperNamesAClass() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            var rules = org.kylebeep.legacyconnector.loader.mapping.ForwardMembers.forVersion(v).fieldSetRules();
            for (String[] rule : rules.values()) assertTrue(rule[4].contains("/"), v + ": field write helper owner " + rule[4]);
        }
    }

    @Test
    void blockMaterialIsReadFromTheBlock() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEINTERFACE, P + "net/minecraft/world/IBlockAccess", "getBlockMaterial", "(III)L" + P + "net/minecraft/block/material/Material;", true));
        assertEquals(1, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        assertEquals(List.of("185 " + P + "net/minecraft/world/IBlockAccess.getBlock(III)L" + P + "net/minecraft/block/Block;",
                "182 " + P + "net/minecraft/block/Block.getMaterial()L" + P + "net/minecraft/block/material/Material;"), body(node));
    }

    @Test
    void railLogicOf147IsBuiltAsTheShimsInnerRail() {
        // new RailLogic(rail, world, x, y, z) after the class rename: the rail block becomes the outer BlockRailBase of BlockRailBase.Rail
        String rail = P + "net/minecraft/block/BlockRailBase$Rail";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, rail, "<init>",
                "(L" + P + "net/minecraft/block/BlockRail;L" + P + "net/minecraft/world/World;III)V"));
        assertEquals(1, ForwardCalls.apply(node, new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_4_7), LegacyVersion.V1_4_7));
        List<String> out = body(node);
        assertEquals("183 " + rail + ".<init>(L" + P + "net/minecraft/block/BlockRailBase;L" + P + "net/minecraft/world/World;III)V", out.get(out.size() - 1));
    }

    /** new WorldGenSand(7, 12) of 1.6.4 and older (radius, id): the two change places once, and the descriptor the id pass reads is the same. */
    @Test
    void theNumbersOfASandDiscChangePlacesOnce() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, P + "net/minecraft/world/gen/feature/WorldGenSand", "<init>", "(II)V"));
            assertEquals(1, ForwardCalls.apply(node, new Hierarchy(ShimIndex.empty(), null, Map.of(), v), v), v.toString());
            List<Integer> slots = new ArrayList<>();
            for (AbstractInsnNode i = node.methods.get(0).instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof org.objectweb.asm.tree.VarInsnNode var) slots.add(var.var);
            }
            assertEquals(4, slots.size(), v.toString());
            assertEquals(slots.get(0), slots.get(2), v + ": the last argument, stored first, is loaded first");
            assertEquals(slots.get(1), slots.get(3), v.toString());
            assertEquals("183 " + P + "net/minecraft/world/gen/feature/WorldGenSand.<init>(II)V", body(node).get(4));
        }
    }

    @Test
    void unnamedTagConstructorsDropTheName() {
        // new NBTTagString("n", "v"): [name, value] -> [value]
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKESPECIAL, P + "net/minecraft/nbt/NBTTagString", "<init>", "(Ljava/lang/String;Ljava/lang/String;)V"),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, P + "net/minecraft/nbt/NBTTagDouble", "<init>", "(Ljava/lang/String;D)V"),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, P + "net/minecraft/nbt/NBTTagCompound", "<init>", "(Ljava/lang/String;)V"));
        assertEquals(3, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        assertEquals(List.of("op95", "op87", "183 " + P + "net/minecraft/nbt/NBTTagString.<init>(Ljava/lang/String;)V",
                "op93", "op88", "op87", "183 " + P + "net/minecraft/nbt/NBTTagDouble.<init>(D)V",
                "op87", "183 " + P + "net/minecraft/nbt/NBTTagCompound.<init>()V"), body(node));
        // the dup2_x1 that drops the name under a double needs two stack slots the method may not have had (VerifyError "Operand stack overflow")
        assertEquals(2, node.methods.get(0).maxStack);
    }

    @Test
    void argumentAndResultAdaptations() {
        ClassNode node = with(
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/item/ItemStack", "setItemName", "(Ljava/lang/String;)V"),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/entity/player/EntityPlayer", "getCurrentPlayerStrVsBlock",
                        "(L" + P + "net/minecraft/block/Block;ZI)F"),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/entity/player/EntityPlayer", "dropPlayerItem",
                        "(L" + P + "net/minecraft/item/ItemStack;)L" + P + "net/minecraft/entity/item/EntityItem;"));
        assertEquals(3, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        String item = "L" + P + "net/minecraft/item/ItemStack;";
        assertEquals(List.of("182 " + P + "net/minecraft/item/ItemStack.setStackDisplayName(Ljava/lang/String;)" + item, "op87",
                "op87", "182 " + P + "net/minecraft/entity/player/EntityPlayer.getCurrentPlayerStrVsBlock(L" + P + "net/minecraft/block/Block;Z)F",
                "op3", "182 " + P + "net/minecraft/entity/player/EntityPlayer.dropPlayerItemWithRandomChoice(" + item + "Z)L" + P + "net/minecraft/entity/item/EntityItem;"),
                body(node));
    }

    @Test
    void otherVersionsAndUnrelatedCallsAreUntouched() {
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "my/Other", "getTagList", "(Ljava/lang/String;)V"));
        assertEquals(0, ForwardCalls.apply(node, hierarchy(), LegacyVersion.V1_6_4));
        ClassNode same = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, P + "net/minecraft/nbt/NBTTagCompound", "getTagList", "(Ljava/lang/String;)V"));
        assertEquals(0, ForwardCalls.apply(same, new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_7_10), LegacyVersion.V1_7_10));
        assertTrue(new InsnNode(Opcodes.NOP).getOpcode() == Opcodes.NOP);
    }

    @Test
    void theVillageStartsBiomeProviderIsReadThroughTheModsOwnStart() {
        String s = "legacyconnector/v1_12_2/";
        String start = s + "net/minecraft/world/gen/structure/StructureVillagePieces$Start", provider = s + "net/minecraft/world/biome/BiomeProvider";
        for (LegacyVersion v : List.of(LegacyVersion.V1_9_4, LegacyVersion.V1_8_9)) {
            Hierarchy h = new Hierarchy(ShimIndex.empty(), null, Map.of(), v);
            h.addLocal(new ClassInfo("my/Start", start, List.of(), Opcodes.ACC_PUBLIC));
            for (String owner : List.of("my/Start", start)) {
                ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "getBiomeProvider", "()L" + provider + ";"));
                assertEquals(1, ForwardCalls.apply(node, h, v), v.id());
                assertEquals(List.of("184 org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194.villageBiomeProvider(L" + start + ";)L" + provider + ";"), body(node));
            }
        }
    }

    @Test
    void anItemHandlersSlotsWereAnArrayUpTo1102() {
        String s = "legacyconnector/v1_12_2/", helper = "184 org/kylebeep/legacyconnector/v1_10_2/bridge/Redirects1102.";
        String handler = s + "net/minecraftforge/items/ItemStackHandler", array = "[L" + s + "net/minecraft/item/ItemStack;", list = "L" + s + "net/minecraft/util/NonNullList;";
        for (LegacyVersion v : List.of(LegacyVersion.V1_10_2, LegacyVersion.V1_9_4, LegacyVersion.V1_8_9)) {
            Hierarchy h = new Hierarchy(ShimIndex.empty(), null, Map.of(), v);
            h.addLocal(new ClassInfo("my/Handler", handler, List.of(), Opcodes.ACC_PUBLIC));
            ClassNode node = with(new FieldInsnNode(Opcodes.GETFIELD, "my/Handler", "stacks", array), new FieldInsnNode(Opcodes.PUTFIELD, "my/Handler", "stacks", array),
                    new FieldInsnNode(Opcodes.GETFIELD, "my/Handler", "stacks", list));
            assertEquals(2, ForwardCalls.apply(node, h, v), v.id());
            assertEquals(List.of(helper + "handlerStacks(L" + handler + ";)" + array, helper + "setHandlerStacks(L" + handler + ";" + array + ")V", "180 my/Handler.stacks:" + list), body(node));
        }
    }

    @Test
    void aStackReadBy18KnowsNumericIds() {
        String s = "legacyconnector/v1_12_2/", stack = s + "net/minecraft/item/ItemStack", desc = "(L" + s + "net/minecraft/nbt/NBTTagCompound;)V";
        ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, stack, "readFromNBT", desc));
        assertEquals(1, ForwardCalls.apply(node, new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_8_9), LegacyVersion.V1_8_9));
        assertEquals(List.of("184 org/kylebeep/legacyconnector/v1_8_9/bridge/Redirects189.readFromNBT(L" + stack + ";" + desc.substring(1)), body(node));
        ClassNode later = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, stack, "readFromNBT", desc));
        assertEquals(0, ForwardCalls.apply(later, new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_9_4), LegacyVersion.V1_9_4));
    }

    @Test
    void aContainersListOfStacksWasAPlainListUpTo1102() {
        String s = "legacyconnector/v1_12_2/", container = s + "net/minecraft/inventory/Container", list = "()Ljava/util/List;", now = "()L" + s + "net/minecraft/util/NonNullList;";
        for (LegacyVersion v : List.of(LegacyVersion.V1_10_2, LegacyVersion.V1_9_4, LegacyVersion.V1_8_9)) {
            Hierarchy h = new Hierarchy(ShimIndex.empty(), null, Map.of(), v);
            h.addLocal(new ClassInfo("my/Case", container, List.of(), Opcodes.ACC_PUBLIC));
            for (String owner : List.of("my/Case", container)) {
                ClassNode node = with(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "getInventory", list), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "getInventory", now));
                assertEquals(1, ForwardCalls.apply(node, h, v), v.id());
                assertEquals(List.of("184 org/kylebeep/legacyconnector/v1_10_2/bridge/Redirects1102.containerInventory(L" + container + ";)Ljava/util/List;",
                        "182 " + owner + ".getInventory" + now), body(node));
            }
        }
    }

    /** A static that moved to another game class is read from the shim's copy of that class, not from the modern game's package. */
    @Test
    void aStaticOfAnotherGameClassIsReadFromTheShim() {
        ClassNode node = with(new FieldInsnNode(Opcodes.GETSTATIC, P + "net/minecraft/block/BlockLog", "woodType", "[Ljava/lang/String;"));
        assertEquals(1, ForwardCalls.apply(node, new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_5_2), LegacyVersion.V1_5_2));
        assertEquals(1, body(node).size());
        assertEquals(true, body(node).get(0).matches("178 legacyconnector\\S*/net/minecraft/block/BlockOldLog\\.field_150168_M:.*"), body(node).toString());
    }
}
