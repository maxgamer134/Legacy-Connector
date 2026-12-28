package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What the machine audit reads from the data at hand: which of a category's recipes a machine accepts (its own slots and tanks are asked), and what
 * it needs that no recipe names (a slot or tank that takes only a few things names them itself: a capacitor, a grinding ball, liquid experience).
 */
final class MachineRecipes {
    /** Recipes asked of one machine: categories may list thousands. */
    private static final int ASKED = 400;

    private MachineRecipes() {}

    /** The recipes with inputs and outputs; when there are none those with outputs only (made from power alone), then those with inputs only. */
    static List<NeiBridge.Recipe> usable(List<NeiBridge.Recipe> all) {
        List<NeiBridge.Recipe> both = new ArrayList<>(), outputs = new ArrayList<>(), inputs = new ArrayList<>();
        for (var r : all) {
            boolean in = filled(r.inputs()), out = filled(r.outputs());
            if (in && out) both.add(r);
            else if (out) outputs.add(r);
            else if (in) inputs.add(r);
        }
        return !both.isEmpty() ? both : !outputs.isEmpty() ? outputs : inputs;
    }

    /** A category of fuels, coolants or grinding balls: nothing it lists has an output. */
    static boolean inputsOnly(List<NeiBridge.Recipe> recipes) {
        return recipes.stream().noneMatch(r -> filled(r.outputs()));
    }

    private static boolean filled(List<NeiBridge.Slot> slots) {
        return slots.stream().anyMatch(s -> !s.stacks().isEmpty() || !s.fluids().isEmpty());
    }

    /**
     * The recipe of try {@code turn} (0 the first): of those whose every input the empty machine takes, one from another part of the list each time.
     * Each input is narrowed to the alternative the machine takes. When it takes none completely, the one it takes the most of.
     */
    static NeiBridge.Recipe choose(ServerLevel level, BlockPos at, List<NeiBridge.Recipe> recipes, int turn, int turns) {
        List<IItemHandler> items = MachineAudit.items(level, at);
        List<IFluidHandler> tanks = fluidHandlers(level, at);
        List<NeiBridge.Recipe> whole = new ArrayList<>();
        NeiBridge.Recipe closest = null;
        double most = -1;
        int step = Math.max(1, recipes.size() / ASKED);
        for (int i = 0; i < recipes.size(); i += step) {
            var r = recipes.get(i);
            int wanted = 0, taken = 0;
            List<NeiBridge.Slot> inputs = new ArrayList<>();
            for (var slot : r.inputs()) {
                if (slot.stacks().isEmpty() && slot.fluids().isEmpty()) continue;
                wanted++;
                var got = narrowed(slot, items, tanks);
                if (got != null) taken++;
                inputs.add(got != null ? got : slot);
            }
            var narrowed = new NeiBridge.Recipe(inputs, r.outputs(), r.others(), r.handler(), r.index(), r.id());
            if (taken == wanted) whole.add(narrowed);
            double part = wanted == 0 ? 1 : (double) taken / wanted;
            if (part > most) {
                most = part;
                closest = narrowed;
            }
        }
        if (whole.isEmpty()) return closest;
        return whole.get(turn == 0 ? 0 : (int) ((long) turn * (whole.size() - 1) / Math.max(1, turns - 1)));
    }

    /** The slot with the alternative the machine takes in full; null when it takes none. */
    private static NeiBridge.Slot narrowed(NeiBridge.Slot slot, List<IItemHandler> items, List<IFluidHandler> tanks) {
        for (ItemStack s : slot.stacks()) {
            if (s.isEmpty()) continue;
            for (IItemHandler h : items) {
                ItemStack left = s.copy();
                for (int i = 0; i < h.getSlots() && !left.isEmpty(); i++) left = h.insertItem(i, left, true);
                if (left.isEmpty()) return new NeiBridge.Slot(slot.x(), slot.y(), List.of(s.copy()), List.of());
            }
        }
        for (FluidStack f : slot.fluids()) {
            if (f.isEmpty()) continue;
            for (IFluidHandler h : tanks) {
                if (h.fill(f.copy(), IFluidHandler.FluidAction.SIMULATE) > 0) return new NeiBridge.Slot(slot.x(), slot.y(), List.of(), List.of(f.copy()));
            }
        }
        return null;
    }

    /**
     * Gives the machine what it asks for besides the recipe: into each empty slot of its screen that refuses a cobblestone (outputs refuse
     * everything), what its supply categories list, else the first item of its own mod the slot takes; into a tank the recipe leaves empty, the
     * fluid it is made for (one that takes at most four of all fluids). Returns what was given, null for nothing.
     */
    static String supply(ServerLevel level, BlockPos at, ServerPlayer sp, ItemStack machine, List<NeiBridge.Recipe> supplies, NeiBridge.Recipe recipe) {
        List<String> given = new ArrayList<>();
        if (sp != null) {
            List<ItemStack> offers = new ArrayList<>();
            for (var r : supplies) {
                for (var slot : r.inputs()) offers.addAll(slot.stacks());
            }
            String mod = BuiltInRegistries.ITEM.getKey(machine.getItem()).getNamespace();
            List<ItemStack> own = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(mod)) own.add(new ItemStack(item));
            }
            sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var before = sp.containerMenu;
            sp.gameMode.useItemOn(sp, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.WEST, at, false));
            var menu = sp.containerMenu;
            if (menu != before && menu != sp.inventoryMenu) {
                ItemStack anything = new ItemStack(Items.COBBLESTONE);
                for (Slot s : List.copyOf(menu.slots)) {
                    if (s.container == sp.getInventory() || s.hasItem() || s.mayPlace(anything)) continue;
                    ItemStack offer = first(s, offers, recipe);
                    if (offer.isEmpty()) offer = first(s, own, recipe);
                    if (offer.isEmpty()) continue;
                    int count = Math.min(16, Math.min(offer.getMaxStackSize(), Math.max(1, s.getMaxStackSize(offer))));
                    ItemStack left = s.safeInsert(offer.copyWithCount(count));
                    if (left.getCount() < count) given.add(offer.typeHolder().getRegisteredName());
                }
                menu.broadcastChanges();
                sp.closeContainer();
            }
        }
        for (IFluidHandler h : fluidHandlers(level, at)) {
            if (h.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.SIMULATE) > 0) continue; // a tank for water gets water with the power
            Fluid only = null;
            int takes = 0;
            for (Fluid f : BuiltInRegistries.FLUID) {
                if (f == Fluids.EMPTY || !f.isSource(f.defaultFluidState())) continue;
                if (h.fill(new FluidStack(f, 1000), IFluidHandler.FluidAction.SIMULATE) <= 0) continue;
                if (only == null) only = f;
                takes++;
            }
            if (takes == 0 || takes > 4) continue;
            if (h.fill(new FluidStack(only, 16000), IFluidHandler.FluidAction.EXECUTE) > 0) given.add(String.valueOf(BuiltInRegistries.FLUID.getKey(only)));
        }
        return given.isEmpty() ? null : "besides the recipe: " + String.join(" + ", given);
    }

    /** The first offer the slot takes that is no input of the recipe (a second input slot is not a supply). */
    private static ItemStack first(Slot slot, List<ItemStack> offers, NeiBridge.Recipe recipe) {
        for (ItemStack o : offers) {
            if (o.isEmpty() || recipe.inputs().stream().anyMatch(i -> i.stacks().stream().anyMatch(s -> s.is(o.getItem())))) continue;
            try {
                if (slot.mayPlace(o)) return o;
            } catch (RuntimeException | LinkageError e) {
                // a slot that expects data this stack does not have
            }
        }
        return ItemStack.EMPTY;
    }

    static List<IFluidHandler> fluidHandlers(ServerLevel level, BlockPos at) {
        Map<IFluidHandler, Boolean> seen = new IdentityHashMap<>();
        List<IFluidHandler> out = new ArrayList<>();
        for (Direction d : MachineAudit.sides()) {
            IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, at, d);
            if (h != null && seen.put(h, Boolean.TRUE) == null) out.add(h);
        }
        return out;
    }

    /** The amount of each fluid in the machine: the most any side shows, since the sides may show the same tank. */
    static Map<Fluid, Integer> fluids(ServerLevel level, BlockPos at) {
        Map<Fluid, Integer> out = new HashMap<>();
        for (IFluidHandler h : fluidHandlers(level, at)) {
            Map<Fluid, Integer> here = new HashMap<>();
            for (int t = 0; t < h.getTanks(); t++) {
                FluidStack f = h.getFluidInTank(t);
                if (!f.isEmpty()) here.merge(f.getFluid(), f.getAmount(), Integer::sum);
            }
            here.forEach((f, n) -> out.merge(f, n, Math::max));
        }
        return out;
    }

    /** The energy a generator holds; 0 for a machine that can be given energy (the audit fills it). */
    static long madeEnergy(ServerLevel level, BlockPos at) {
        long most = 0;
        for (Direction d : MachineAudit.sides()) {
            IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, at, d);
            if (e == null) continue;
            if (e.canReceive()) return 0;
            most = Math.max(most, e.getEnergyStored());
        }
        return most;
    }

    static String text(NeiBridge.Recipe r) {
        return text(r.inputs()) + " -> " + text(r.outputs());
    }

    private static String text(List<NeiBridge.Slot> slots) {
        String out = slots.stream().filter(s -> !s.stacks().isEmpty() || !s.fluids().isEmpty()).limit(9)
                .map(s -> !s.stacks().isEmpty() ? s.stacks().get(0).toString() : s.fluids().get(0).getAmount() + " mB " + BuiltInRegistries.FLUID.getKey(s.fluids().get(0).getFluid()))
                .collect(Collectors.joining(" + "));
        return out.isEmpty() ? "?" : out;
    }
}
