package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Consumer;
import mekanism.api.gear.ICustomModule;
import mekanism.api.gear.IModule;
import mekanism.api.radial.RadialData;
import mekanism.api.radial.mode.IRadialMode;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbility;

/**
 * Mekanism 10.4's {@code ICustomModule} (1.20.1), which add-ons implement: a module knew its item and made its settings in {@link #init}. 10.7 passes the
 * item and its container with every call and keeps the settings in the module's data; {@link ModuleAdapter} is what it sees. The methods that kept their
 * shape are 10.7's own.
 */
@SuppressWarnings("rawtypes")
public interface LegacyModule extends ICustomModule {
    default void init(IModule module, ModuleConfigItemCreator configItemCreator) {
    }

    default void tickServer(IModule module, Player player) {
    }

    default void tickClient(IModule module, Player player) {
    }

    default void addHUDStrings(IModule module, Player player, Consumer hudStringAdder) {
    }

    default void addHUDElements(IModule module, Player player, Consumer hudElementAdder) {
    }

    default void changeMode(IModule module, Player player, ItemStack stack, int shift, boolean displayChangeMessage) {
    }

    default boolean setMode(IModule module, Player player, ItemStack stack, RadialData radialData, IRadialMode mode) {
        return false;
    }

    default void onAdded(IModule module, boolean first) {
    }

    default void onRemoved(IModule module, boolean last) {
    }

    /** 10.7 has no such moment: never called. */
    default void onEnabledStateChange(IModule module) {
    }

    default boolean canPerformAction(IModule module, ItemAbility action) {
        return false;
    }

    default InteractionResult onInteract(IModule module, Player player, LivingEntity entity, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    default ModuleDispenseResult onDispense(IModule module, BlockSource source) {
        return ModuleDispenseResult.DEFAULT;
    }
}
