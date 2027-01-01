package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.NonNullSupplier;
import mekanism.api.gear.ICustomModule;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.radial.RadialData;
import mekanism.api.radial.mode.IRadialMode;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.ItemAbility;

/**
 * A 1.20.1 add-on's module as 10.7 sees it. 10.4 read an item's modules anew for every tick and every question, with a new instance of the add-on's class
 * that then made its settings; so does this one, for the item 10.7 passes.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
final class ModuleAdapter implements ICustomModule {
    private final NonNullSupplier<?> factory;
    /** The add-on's id, for a setting whose text does not tell one. */
    final String namespace;

    ModuleAdapter(NonNullSupplier<?> factory, String namespace) {
        this.factory = factory;
        this.namespace = namespace;
    }

    LegacyModule create() {
        return (LegacyModule) factory.get();
    }

    private static LegacyModule of(ModuleView view) {
        return (LegacyModule) view.getCustomInstance();
    }

    @Override
    public void tickServer(IModule module, IModuleContainer container, ItemStack stack, Player player) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).tickServer(view, player);
    }

    @Override
    public void tickClient(IModule module, IModuleContainer container, ItemStack stack, Player player) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).tickClient(view, player);
    }

    @Override
    public void addHUDStrings(IModule module, IModuleContainer container, ItemStack stack, Player player, Consumer adder) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).addHUDStrings(view, player, adder);
    }

    @Override
    public void addHUDElements(IModule module, IModuleContainer container, ItemStack stack, Player player, Consumer adder) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).addHUDElements(view, player, adder);
    }

    @Override
    public boolean canChangeModeWhenDisabled(IModule module) {
        ModuleView view = ModuleView.of(module);
        return of(view).canChangeModeWhenDisabled(view);
    }

    @Override
    public boolean canChangeRadialModeWhenDisabled(IModule module) {
        ModuleView view = ModuleView.of(module);
        return of(view).canChangeRadialModeWhenDisabled(view);
    }

    @Override
    public Component getModeScrollComponent(IModule module, ItemStack stack) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).getModeScrollComponent(view, stack);
    }

    @Override
    public void changeMode(IModule module, Player player, IModuleContainer container, ItemStack stack, int shift, boolean displayChangeMessage) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).changeMode(view, player, stack, shift, displayChangeMessage);
    }

    @Override
    public void addRadialModes(IModule module, ItemStack stack, Consumer adder) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).addRadialModes(view, stack, adder);
    }

    @Override
    public IRadialMode getMode(IModule module, ItemStack stack, RadialData radialData) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).getMode(view, stack, radialData);
    }

    @Override
    public boolean setMode(IModule module, Player player, IModuleContainer container, ItemStack stack, RadialData radialData, IRadialMode mode) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).setMode(view, player, stack, radialData, mode);
    }

    @Override
    public void onAdded(IModule module, IModuleContainer container, ItemStack stack, boolean first) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).onAdded(view, first);
    }

    @Override
    public void onRemoved(IModule module, IModuleContainer container, ItemStack stack, boolean last) {
        ModuleView view = ModuleView.of(module, stack);
        of(view).onRemoved(view, last);
    }

    @Override
    public ModuleDamageAbsorbInfo getDamageAbsorbInfo(IModule module, DamageSource damageSource) {
        ModuleView view = ModuleView.of(module);
        return of(view).getDamageAbsorbInfo(view, damageSource);
    }

    @Override
    public InteractionResult onItemUse(IModule module, UseOnContext context) {
        ModuleView view = ModuleView.of(module, context.getItemInHand());
        return of(view).onItemUse(view, context);
    }

    @Override
    public boolean canPerformAction(IModule module, IModuleContainer container, ItemStack stack, ItemAbility action) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).canPerformAction(view, action);
    }

    @Override
    public InteractionResult onInteract(IModule module, Player player, LivingEntity entity, InteractionHand hand, IModuleContainer container, ItemStack stack) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).onInteract(view, player, entity, hand);
    }

    @Override
    public ModuleDispenseResult onDispense(IModule module, IModuleContainer container, ItemStack stack, BlockSource source) {
        ModuleView view = ModuleView.of(module, stack);
        return of(view).onDispense(view, source);
    }
}
