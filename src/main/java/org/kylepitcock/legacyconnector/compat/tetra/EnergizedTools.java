package org.kylepitcock.legacyconnector.compat.tetra;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.kylepitcock.legacyconnector.compat.EnergyDurability;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tetra's {@code energized} effect, which the generated materials of energy metals carry (the flux and energy tool materials of other
 * mods, see {@link TetraTuning}): a modular item with it holds Forge Energy, {@value #CAPACITY_PER_LEVEL} FE per effect level (Tetra adds
 * the levels of every part), charges in any FE charger at {@value #RATE_PER_LEVEL} FE/t per level and spends {@value #COST} FE per point
 * of wear instead of durability while it has the energy (Redstone Arsenal's flux tools spent 200 RF a use). Empty, it wears as usual.
 * The charge lives in the stack's custom data. Tetra's classes are reached by name: this class loads with or without Tetra.
 */
public final class EnergizedTools {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tetra");
    static final String EFFECT = "energized";
    static final int CAPACITY_PER_LEVEL = 80_000;
    static final int RATE_PER_LEVEL = 1_000;
    static final int COST = 200;
    private static final String KEY = "legacyconnector_energy";

    private EnergizedTools() {}

    /** Capabilities, the wear hook, the tooltip and the other trait events ({@link TetraTraits}); nothing without Tetra. */
    public static void register(RegisterCapabilitiesEvent event) {
        if (!net.neoforged.fml.ModList.get().isLoaded("tetra") || !TetraTraits.resolve()) return;
        TetraTraits.install();
        List<Item> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) if (TetraTraits.modularItem(item)) items.add(item);
        if (items.isEmpty()) return;
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) -> {
            int level = level(stack);
            return level > 0 ? new Storage(stack, level) : null;
        }, items.toArray(new Item[0]));
        EnergyDurability.register(EnergizedTools::pay);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) NeoForge.EVENT_BUS.addListener(EnergizedTools::tooltip);
        LOG.info("Tetra traits: {} modular item type(s) can hold energy", items.size());
    }

    static int level(ItemStack stack) {
        return TetraTraits.level(stack, EFFECT);
    }

    private static boolean pay(ItemStack stack, int amount) {
        int level = level(stack);
        if (level <= 0) return false;
        int stored = stored(stack, level);
        long need = (long) amount * COST;
        if (stored < need) return false;
        set(stack, (int) (stored - need));
        return true;
    }

    private static int stored(ItemStack stack, int level) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        int stored = data == null ? 0 : data.copyTag().getInt(KEY);
        return Math.min(stored, level * CAPACITY_PER_LEVEL);
    }

    private static void set(ItemStack stack, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, Math.max(0, value)));
    }

    private static void tooltip(ItemTooltipEvent event) {
        int level = level(event.getItemStack());
        if (level <= 0) return;
        int stored = stored(event.getItemStack(), level);
        ChatFormatting color = stored >= COST ? ChatFormatting.AQUA : ChatFormatting.RED;
        event.getToolTip().add(1, Component.translatable("legacyconnector.tetra.energy",
                String.format("%,d", stored), String.format("%,d", level * CAPACITY_PER_LEVEL)).withStyle(color));
    }

    /** The tool's charge, read and written on the stack each call (stacks are copied freely). */
    private record Storage(ItemStack stack, int level) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int stored = stored(stack, level);
            int accepted = Math.max(0, Math.min(Math.min(amount, level * RATE_PER_LEVEL), level * CAPACITY_PER_LEVEL - stored));
            if (!simulate && accepted > 0) set(stack, stored + accepted);
            return accepted;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return stored(stack, level);
        }

        @Override
        public int getMaxEnergyStored() {
            return level * CAPACITY_PER_LEVEL;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
