package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: RotaryCraft (Reika, 1.7.10). */
final class RotaryCraftFixes {
    private static final String P = "Reika/RotaryCraft/";
    private static final String HOOKS = "RotaryCraftHooks";
    /** LC's interface for a legacy recipe's extra remaining items ({@code v1_7_10/adapter/LegacyRecipeRemainder}). */
    private static final String REMAINDER = "org/kylepitcock/legacyconnector/v1_7_10/adapter/LegacyRecipeRemainder";
    private static final String REMAINDER_METHOD = "mcc$remainingItems";

    private RotaryCraftFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.add(PortFix.of(P + "Auxiliary/FindMachinesCommand", "/findmachines counts each world's own machines (the list was never cleared between worlds)", (c, a) -> {
            MethodNode m = a.method("processCommand");
            AbstractInsnNode[] list = one(m, type(Opcodes.NEW, "java/util/ArrayList"), op(Opcodes.DUP), call("<init>", "()V"), op(Opcodes.ASTORE));
            AbstractInsnNode[] world = one(m, call("next"), type(Opcodes.CHECKCAST, "net/minecraft/world/World"), op(Opcodes.ASTORE));
            if (list == null || world == null) return false;
            after(m, world[2], aload(((VarInsnNode) list[3]).var), new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/Collection", "clear", "()V", true));
            grow(m, 1, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Items/Placers/ItemEnginePlacer", "Engine placers show \"Damage\" only when damaged (any data showed \"Damage: 0.0%\")", (c, a) -> {
            MethodNode m = a.method("addInformation");
            AbstractInsnNode[] dmg = one(m, ldc("damage"), call("getInteger"), op(Opcodes.ISTORE));
            AbstractInsnNode[] line = one(m, ldc("Damage: %.1f%s"));
            if (dmg == null || line == null) return false;
            AbstractInsnNode add = line[0];
            while (add != null && !(add instanceof MethodInsnNode c2 && c2.name.equals("add") && c2.owner.equals("java/util/List"))) add = add.getNext();
            if (add == null) return false;
            before(m, add, iload(((VarInsnNode) dmg[2]).var));
            replace(m, add, hook(HOOKS, "damageLine", "(Ljava/util/List;Ljava/lang/Object;I)Z"));
            grow(m, 1, 0);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/TileEntityVacuum", "The vacuum pumps out liquid XP in whole points only (the fraction of a point was given away)", (c, a) -> {
            String fluidStack = a.mcDesc("net/minecraftforge/fluids/FluidStack");
            MethodNode m = a.method("drain", "(" + a.mcDesc("net/minecraftforge/common/util/ForgeDirection") + "IZ)" + fluidStack);
            if (m == null) return false;
            List<AbstractInsnNode[]> r = find(m, load(Opcodes.ALOAD, 4), field(Opcodes.GETFIELD, "amount"), call("getXPForAmount"), op(Opcodes.IFGT));
            if (r.size() != 1) return false;
            FieldInsnNode amount = (FieldInsnNode) r.get(0)[1];
            MethodInsnNode toXp = (MethodInsnNode) r.get(0)[2];
            before(m, r.get(0)[0], aload(4), aload(4), new FieldInsnNode(Opcodes.GETFIELD, amount.owner, amount.name, amount.desc),
                    new MethodInsnNode(Opcodes.INVOKESTATIC, toXp.owner, toXp.name, toXp.desc, false),
                    new MethodInsnNode(Opcodes.INVOKESTATIC, toXp.owner, "getFluid", "(I)" + fluidStack, false),
                    new FieldInsnNode(Opcodes.GETFIELD, amount.owner, amount.name, amount.desc),
                    new FieldInsnNode(Opcodes.PUTFIELD, amount.owner, amount.name, amount.desc));
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Base/ItemMulti", "A belt or chain used on no hub clears only the stored hub (it cleared all of the item's data)", (c, a) -> {
            MethodNode m = a.method("onItemUse");
            AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 1), op(Opcodes.ACONST_NULL), field(Opcodes.PUTFIELD, "stackTagCompound"));
            if (r == null) return false;
            remove(m, r[1]);
            replace(m, r[2], hook(HOOKS, "clearHub", "(" + a.mcDesc("net/minecraft/item/ItemStack") + ")V"));
            return true;
        }));
        all.add(PortFix.of(P + "RotaryEventManager", "A meat grinder grinds sheep into mutton (1.7.10 had no mutton: sheep gave nothing)", (c, a) -> {
            MethodNode m = a.method("meatGrinding");
            AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 1), field(Opcodes.GETFIELD, "entityLiving"), call("getFoodItem"));
            if (r == null) return false;
            FieldInsnNode living = (FieldInsnNode) r[1];
            after(m, r[2], aload(1), new FieldInsnNode(Opcodes.GETFIELD, living.owner, living.name, living.desc),
                    hook(HOOKS, "foodItem", "(" + a.mcDesc("net/minecraft/item/ItemStack") + "Ljava/lang/Object;)" + a.mcDesc("net/minecraft/item/ItemStack")));
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/ReservoirComboRecipe", "Combining two reservoirs leaves the second one, empty, in the grid as the recipe's remainder, also in automated crafting (it was tagged on the result and handed back from ItemCraftedEvent)", (c, a) -> {
            String grid = a.mcDesc("net/minecraft/inventory/InventoryCrafting");
            String stack = a.mcDesc("net/minecraft/item/ItemStack");
            MethodNode result = a.method("getCraftingResult", "(" + grid + ")" + stack);
            AbstractInsnNode[] tag = one(result, ldc("reservoir_combine"), op(Opcodes.ICONST_1), call("setBoolean", "(Ljava/lang/String;Z)V"));
            boolean basic = c.fields.stream().anyMatch(f -> f.name.equals("basicItem") && f.desc.equals(stack));
            if (tag == null || !basic || a.method(REMAINDER_METHOD) != null || c.interfaces.contains(REMAINDER)) return false;
            // no tag on the result, so the ItemCraftedEvent handler no longer gives a second reservoir back or leaves the tag behind
            remove(result, tag[0], tag[1]);
            replace(result, tag[2], insn(Opcodes.POP));
            c.interfaces.add(REMAINDER);
            MethodNode left = new MethodNode(Opcodes.ACC_PUBLIC, REMAINDER_METHOD, "(" + grid + ")[" + stack, null, null);
            left.instructions.add(aload(0));
            left.instructions.add(aload(1));
            left.instructions.add(hook(HOOKS, "reservoirRemainder", "(Ljava/lang/Object;" + grid + ")[" + stack));
            left.instructions.add(insn(Opcodes.ARETURN));
            left.maxStack = 2;
            left.maxLocals = 2;
            c.methods.add(left);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/Production/TileEntityWorktable", "Uncrafting a gearbox without a valid bearing tag compares with the gearbox's own type (valueOf(\"\") crashed; BUGS.md #3456)", (c, a) -> {
            MethodNode m = a.method("isNotUncraftable");
            AbstractInsnNode[] r = one(m, ldc("bearing"), op(Opcodes.INVOKEVIRTUAL), callOn("Registry/GearboxTypes", "valueOf"));
            AbstractInsnNode[] own = one(m, op(Opcodes.ALOAD), callOn("Registry/GearboxTypes", "getMaterialFromGearboxItem"));
            if (r == null || own == null) return false;
            MethodInsnNode valueOf = (MethodInsnNode) r[2], fromItem = (MethodInsnNode) own[1];
            String types = valueOf.owner;
            before(m, valueOf, new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) own[0]).var),
                    new MethodInsnNode(Opcodes.INVOKESTATIC, fromItem.owner, fromItem.name, fromItem.desc, false));
            replace(m, valueOf, hook(HOOKS, "bearing", "(Ljava/lang/String;Ljava/lang/Enum;)Ljava/lang/Enum;"), new TypeInsnNode(Opcodes.CHECKCAST, types));
            grow(m, 1, 0);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/Processing/TileEntityPulseFurnace", "The pulse jet furnace takes liquid oxygen of other mods as accelerant, as its handbook entry says (BUGS.md #3449)", (c, a) -> {
            int done = 0;
            for (MethodNode m : c.methods) {
                if (!m.name.equals("fill") && !m.name.equals("canFill")) continue;
                AbstractInsnNode[] r = one(m, ldc("oxygen"), call("getFluid"), call("equals", "(Ljava/lang/Object;)Z"));
                if (r == null) return false;
                replace(m, r[2], hook(HOOKS, "oxygen", "(Ljava/lang/Object;Ljava/lang/Object;)Z"));
                done++;
            }
            return done == 2;
        }));
        all.add(PortFix.of(P + "Containers/ContainerCraftingPattern", "A double-click in the crafting pattern screen collects from the player's inventory only, not the ghost grid (BUGS.md #3408)", (c, a) -> {
            String desc = "(" + a.mcDesc("net/minecraft/item/ItemStack") + a.mcDesc("net/minecraft/inventory/Slot") + ")Z";
            if (a.method("func_94530_a") != null) return false;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "func_94530_a", desc, null, null);
            m.instructions.add(aload(2));
            m.instructions.add(hook(HOOKS, "patternMerge", "(" + a.mcDesc("net/minecraft/inventory/Slot") + ")Z"));
            m.instructions.add(insn(Opcodes.IRETURN));
            m.maxStack = 1;
            m.maxLocals = 3;
            c.methods.add(m);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/Processing/TileEntityAutoCrafter", "The autocrafter counts every ingredient again after crafting intermediates and keeps intermediates of a failed cycle (BUGS.md #3406, #3407)", (c, a) -> {
            String stack = a.mcDesc("net/minecraft/item/ItemStack");
            MethodNode m = a.method("tryCrafting", "(I" + stack + "[" + stack + "I)Z");
            if (m == null || one(m, call("tryCraftIntermediates")) == null || one(m, call("craft")) == null) return false;
            delegate(m, HOOKS, "tryCraft", "(Ljava/lang/Object;I" + stack + "[" + stack + "I)Z");
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/Processing/TileEntityAutoCrafter", "Changing the autocrafter's mode is sent to the client (the button showed the old mode; BUGS.md #3268)", (c, a) -> {
            MethodNode m = a.method("incrementMode", "()V");
            if (m == null || one(m, field(Opcodes.PUTFIELD, "mode")) == null) return false;
            if (beforeReturns(m, () -> new AbstractInsnNode[] {aload(0), insn(Opcodes.ICONST_1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "syncAllData", "(Z)V", false)}) != 1) return false;
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "TileEntities/Transmission/TileEntityGearbox", "A running gearbox that generates heat does not cool in the same tick, so a hot gearbox heats up (BUGS.md #3280)", (c, a) -> {
            MethodNode m = a.method("updateTemperature");
            AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "omega"), op(Opcodes.IFNE), op(Opcodes.ICONST_2), op(Opcodes.GOTO), op(Opcodes.ICONST_1), op(Opcodes.ISUB), call("max", "(II)I"));
            AbstractInsnNode[] heat = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "type"), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "omega"), op(Opcodes.ILOAD), call("generatesHeat", "(II)Z"));
            if (r == null || heat == null) return false;
            FieldInsnNode omega = (FieldInsnNode) r[0], type = (FieldInsnNode) heat[1];
            MethodInsnNode gen = (MethodInsnNode) heat[5];
            before(m, r[5], aload(0), new FieldInsnNode(Opcodes.GETFIELD, omega.owner, omega.name, omega.desc),
                    aload(0), new FieldInsnNode(Opcodes.GETFIELD, type.owner, type.name, type.desc),
                    aload(0), new FieldInsnNode(Opcodes.GETFIELD, omega.owner, omega.name, omega.desc),
                    iload(((VarInsnNode) heat[4]).var), new MethodInsnNode(gen.getOpcode(), gen.owner, gen.name, gen.desc, gen.itf),
                    hook(HOOKS, "coolStep", "(IIZ)I"));
            grow(m, 4, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/RecipeManagers/RecipesBlastFurnace$BlastCrafting", "Items of a shapeless blast furnace recipe fit any slot (cadmium-indium-silver alloy could not be inserted; BUGS.md #3291)", (c, a) -> {
            MethodNode m = a.method("isValidInputForSlot");
            AbstractInsnNode[] r = one(m, call("getRecipeLocationIndices"), any(), any(), any(), call("valueOf"), call("contains", "(Ljava/lang/Object;)Z"));
            if (r == null || !m.desc.startsWith("(I")) return false;
            before(m, r[5], aload(0), aload(2));
            replace(m, r[5], hook(HOOKS, "blastSlot", "(Ljava/util/Collection;Ljava/lang/Object;Ljava/lang/Object;" + a.mcDesc("net/minecraft/item/ItemStack") + ")Z"));
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/RotaryAux", "A steel machine broken with the last durability of a pickaxe still drops (the tool was already gone when the drop was decided; BUGS.md #3289)", (c, a) -> {
            MethodNode m = a.method("canHarvestSteelMachine");
            String inv = a.mc("net/minecraft/entity/player/InventoryPlayer");
            AbstractInsnNode[] r = one(m, callOn("entity/player/InventoryPlayer", "getCurrentItem"));
            if (r == null) return false;
            replace(m, r[0], new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.HOOKS + "PortHooks", "heldOrBreaking", "(L" + inv + ";)" + a.mcDesc("net/minecraft/item/ItemStack"), false));
            return true;
        }));
        return all;
    }
}
