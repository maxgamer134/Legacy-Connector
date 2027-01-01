package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What an add-on's old call of a library becomes on the library's 1.21.1 build: the member it names is one the build has. */
class LibraryGaps1201Test implements Opcodes {
    private static final String LAYER = "org/kylebeep/legacyconnector/v1_20_1/", RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String CHANNEL = "legacyconnector/v1_20_1/net/minecraftforge/network/simple/";
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";

    /** The members a method touches after the migration, when it hands its own parameters to one call. */
    private static List<String> after(int opcode, String owner, String name, String desc) {
        boolean make = name.equals("<init>"), instance = opcode != INVOKESTATIC && !make;
        Type self = Type.getObjectType(owner), result = make ? self : Type.getReturnType(desc);
        List<Type> params = new ArrayList<>(List.of(Type.getArgumentTypes(desc)));
        if (instance) params.add(0, self);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", Type.getMethodDescriptor(result, params.toArray(Type[]::new)), null, null);
        if (make) {
            m.instructions.add(new TypeInsnNode(NEW, owner));
            m.instructions.add(new InsnNode(DUP));
        }
        int slot = 0;
        for (Type t : params) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(make ? INVOKESPECIAL : opcode, owner, name, desc, opcode == INVOKEINTERFACE));
        m.instructions.add(new InsnNode(result.getOpcode(IRETURN)));
        m.maxLocals = slot;
        m.maxStack = slot + 2;
        return members(m);
    }

    private static List<String> members(MethodNode m) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "addon/Thing";
        n.superName = "java/lang/Object";
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
            if (in instanceof FieldInsnNode f) out.add(f.owner + "." + f.name);
            if (in instanceof TypeInsnNode t && t.getOpcode() == NEW) out.add("new " + t.desc);
        }
        return out;
    }

    private static List<String> read(String owner, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "()" + desc, null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, owner, name, desc));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        return members(m);
    }

    @Test
    void recipesOfATypeComeFromTheManager() {
        assertEquals(List.of(LAYER + "migrate/LegacyRecipeMaps.recipeMap(Lnet/minecraft/world/item/crafting/RecipeManager;Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/Map;"),
                after(INVOKEINTERFACE, "net/minecraft/world/item/crafting/RecipeManager", "getRecipeMap", "(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/Map;"));
    }

    @Test
    void aCuttingRecipeIsMadeWithoutItsId() {
        String recipe = "vectorwing/farmersdelight/common/crafting/CuttingBoardRecipe", parts = "Lnet/minecraft/world/item/crafting/Ingredient;".repeat(2) + "Lnet/minecraft/core/NonNullList;";
        assertEquals(List.of("new " + recipe, LAYER + "migrate/FarmersDelightCompat.sound(Ljava/lang/String;)Ljava/util/Optional;",
                recipe + ".<init>(Ljava/lang/String;" + parts + "Ljava/util/Optional;)V"), after(0, recipe, "<init>", "(" + RL + "Ljava/lang/String;" + parts + "Ljava/lang/String;)V"));
        String wrapper = "Lnet/neoforged/neoforge/items/wrapper/RecipeWrapper;", random = "Lnet/minecraft/util/RandomSource;";
        assertEquals(List.of(LAYER + "migrate/FarmersDelightCompat.noInventory()" + wrapper, recipe + ".rollResults(" + random + "I" + wrapper + ")Ljava/util/List;"),
                after(INVOKEVIRTUAL, recipe, "rollResults", "(" + random + "I)Ljava/util/List;"));
        assertEquals(List.of(recipe + ".getSoundEvent()Ljava/util/Optional;", LAYER + "migrate/FarmersDelightCompat.soundId(Ljava/util/Optional;)Ljava/lang/Object;"),
                after(INVOKEVIRTUAL, recipe, "getSoundEventID", "()Ljava/lang/String;"));
    }

    @Test
    void spellContainersAndTheStaffPose() {
        String container = "io/redspace/ironsspellbooks/api/spells/ISpellContainer", spell = "Lio/redspace/ironsspellbooks/api/spells/AbstractSpell;", compat = LAYER + "compat/ironsspells/";
        assertEquals(List.of(container + ".isSpellWheel()Z"), after(INVOKEINTERFACE, container, "spellWheel", "()Z"));
        assertEquals(List.of(compat + "IronsSpellsCompat.addSpellAtIndex(L" + container + ";" + spell + "IIZ" + STACK + ")Z"),
                after(INVOKEINTERFACE, container, "addSpellAtIndex", "(" + spell + "IIZ" + STACK + ")Z"));
        String data = "[Lio/redspace/ironsspellbooks/api/spells/SpellData;";
        assertEquals(List.of(compat + "IronsSpellsCompat.allSpells(L" + container + ";)" + data), after(INVOKEINTERFACE, container, "getAllSpells", "()" + data));
        String pose = "io/redspace/ironsspellbooks/render/StaffArmPose";
        assertEquals(List.of(compat + "StaffPoseClient.initializeClientHelper(Ljava/util/function/Consumer;)V"),
                after(INVOKESTATIC, pose, "initializeClientHelper", "(Ljava/util/function/Consumer;)V"));
        assertEquals(List.of(compat + "StaffPoseClient.pose()Lnet/minecraft/client/model/HumanoidModel$ArmPose;"),
                read(pose, "STAFF_ARM_POS", "Lnet/minecraft/client/model/HumanoidModel$ArmPose;"));
    }

    @Test
    void aBooksTextAndARenderButtonKeepTheArgumentsTheBuildReads() {
        String text = "vazkii/patchouli/client/book/gui/BookTextRenderer", graphics = "Lnet/minecraft/client/gui/GuiGraphics;";
        assertEquals(List.of(text + ".render(" + graphics + "IIF)V"), after(INVOKEVIRTUAL, text, "render", "(" + graphics + "II)V"));
        String button = "top/theillusivec4/curios/client/gui/RenderButton", slot = "Ltop/theillusivec4/curios/common/inventory/CurioSlot;", press = "Lnet/minecraft/client/gui/components/Button$OnPress;";
        assertEquals(List.of("new " + button, button + ".<init>(" + slot + "IIIIII" + RL + press + ")V"), after(0, button, "<init>", "(" + slot + "IIIIIII" + RL + press + ")V"));
    }

    @Test
    void aLibrarysChannelIsTheSharedOne() {
        String shared = CHANNEL + "LibraryChannel.shared()L" + CHANNEL + "SimpleChannel;";
        assertEquals(List.of(shared), read("top/theillusivec4/curios/common/network/NetworkHandler", "INSTANCE", "L" + CHANNEL + "SimpleChannel;"));
        assertEquals(List.of(shared), after(INVOKESTATIC, "com/simibubi/create/AllPackets", "getChannel", "()L" + CHANNEL + "SimpleChannel;"));
    }

    @Test
    void createsAirAndPackets() {
        String tank = "com/simibubi/create/content/equipment/armor/BacktankUtil", compat = LAYER + "compat/create/";
        assertEquals(List.of(compat + "BacktankAir1201.getAir(" + STACK + ")F"), after(INVOKESTATIC, tank, "getAir", "(" + STACK + ")F"));
        String consume = "(Lnet/minecraft/world/entity/LivingEntity;" + STACK + "F)V";
        assertEquals(List.of(compat + "BacktankAir1201.consumeAir" + consume), after(INVOKESTATIC, tank, "consumeAir", consume));
        String edit = "(Ljava/util/UUID;Ljava/lang/String;" + RL + "I)";
        List<String> made = after(0, "com/simibubi/create/content/trains/station/TrainEditPacket", "<init>", edit + "V");
        assertEquals(List.of(compat + "CreatePackets1201.trainEdit" + edit + "L" + compat + "SimplePacketBase;"), made);
    }
}
