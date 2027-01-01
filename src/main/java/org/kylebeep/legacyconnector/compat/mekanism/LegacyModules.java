package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.NonNullSupplier;
import mekanism.api.MekanismAPI;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.gear.ICustomModule;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import mekanism.api.gear.ModuleData;
import mekanism.api.gear.ModuleData.ModuleDataBuilder;
import mekanism.api.providers.IItemProvider;
import mekanism.api.providers.IModuleDataProvider;
import mekanism.common.config.MekanismConfig;
import mekanism.common.content.gear.ModuleContainer;
import mekanism.common.content.gear.mekasuit.ModuleJetpackUnit;
import mekanism.common.content.gear.shared.ModuleEnergyUnit;
import mekanism.common.item.ItemModule;
import mekanism.common.item.gear.ItemJetpack;
import mekanism.common.item.gear.ItemMekaSuitArmor;
import mekanism.common.item.interfaces.IJetpackItem.JetpackMode;
import mekanism.common.registration.impl.ItemDeferredRegister;
import mekanism.common.registration.impl.ItemRegistryObject;
import mekanism.common.registration.impl.ModuleDeferredRegister;
import mekanism.common.registration.impl.ModuleRegistryObject;
import mekanism.common.registries.MekanismModules;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.neoforged.fml.ModLoadingContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Mekanism 10.4's modules for the MekaSuit and the Meka-Tool on 10.7's (rows of {@code lib-calls.tsv}): how an add-on registers a module of its own, and
 * how it reads and changes the modules of an item.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class LegacyModules {
    private LegacyModules() {}

    // ---- registration

    /** What 10.4's builder knew and 10.7's does not tell or take. */
    private static final class Made {
        ModuleAdapter adapter;
        Rarity rarity = Rarity.COMMON;
        int max = 1;
        boolean finished;
    }

    private static final Map<ModuleDataBuilder, Made> MADE = Collections.synchronizedMap(new WeakHashMap<>());
    /** The rarity was the module's in 10.4; 10.7 takes it with the module's item. */
    private static final Map<ResourceKey<?>, Rarity> RARITIES = new ConcurrentHashMap<>();

    private static Made made(ModuleDataBuilder builder) {
        return MADE.computeIfAbsent(builder, b -> new Made());
    }

    /** {@code ModuleDataBuilder.custom(supplier, item)}. */
    public static ModuleDataBuilder custom(NonNullSupplier<?> factory, IItemProvider item) {
        return custom(ModLoadingContext.get().getActiveNamespace(), factory, item);
    }

    private static ModuleDataBuilder custom(String namespace, NonNullSupplier<?> factory, IItemProvider item) {
        ModuleAdapter adapter = new ModuleAdapter(Objects.requireNonNull(factory, "Supplier cannot be null."), namespace);
        ModuleDataBuilder builder = ModuleDataBuilder.custom((Function) (module -> adapter), item);
        made(builder).adapter = adapter;
        return builder;
    }

    public static ModuleDataBuilder rarity(ModuleDataBuilder builder, Rarity rarity) {
        made(builder).rarity = Objects.requireNonNull(rarity, "Rarity cannot be null.");
        return builder;
    }

    public static ModuleDataBuilder maxStackSize(ModuleDataBuilder builder, int max) {
        builder.maxStackSize(max);
        made(builder).max = max;
        return builder;
    }

    /** {@code new ModuleData(builder)}: 10.7 wants the settings of the module by then. */
    public static ModuleDataBuilder finish(ModuleDataBuilder builder) {
        Made made = MADE.get(builder);
        if (made == null || made.adapter == null || made.finished) return builder;
        made.finished = true;
        Map<ResourceLocation, ModuleConfigs.Native[]> settings = new LinkedHashMap<>();
        for (int installed = 1; installed <= made.max; installed++) {
            for (ModuleSetting<?> setting : new ModuleProbe(made.adapter, installed).ask()) {
                settings.computeIfAbsent(setting.id, id -> new ModuleConfigs.Native[made.max + 1])[installed] = ModuleConfigs.of(setting);
            }
        }
        for (ModuleConfigs.Native[] by : settings.values()) {
            if (made.max == 1) {
                builder.addConfig(by[1].config(), by[1].codec(), by[1].streamCodec());
            } else {
                builder.addInstalledCountConfig(n -> by[n] != null, n -> by[n].config(), n -> by[n].codec(), n -> by[n].streamCodec());
            }
        }
        return builder;
    }

    private static ModuleDataBuilder apply(UnaryOperator operator, ModuleDataBuilder builder) {
        return operator == null ? builder : (ModuleDataBuilder) operator.apply(builder);
    }

    public static ModuleRegistryObject register(ModuleDeferredRegister register, String name, NonNullSupplier<?> factory, IItemProvider item) {
        return register(register, name, factory, item, null);
    }

    public static ModuleRegistryObject register(ModuleDeferredRegister register, String name, NonNullSupplier<?> factory, IItemProvider item, UnaryOperator operator) {
        String namespace = register.getNamespace();
        // the module's item is registered with the rarity, which only the add-on's own changes to a builder tell
        Rarity rarity = made(apply(operator, custom(namespace, factory, () -> Items.AIR))).rarity;
        return remember(register.registerBuilder(name, (Supplier) () -> finish(apply(operator, custom(namespace, factory, item)))), rarity);
    }

    public static ModuleRegistryObject register(ModuleDeferredRegister register, String name, ModuleDataBuilder builder) {
        return remember(register.registerBuilder(name, (Supplier) () -> finish(builder)), made(builder).rarity);
    }

    public static ModuleRegistryObject registerMarker(ModuleDeferredRegister register, String name, IItemProvider item, UnaryOperator operator) {
        Rarity rarity = made(apply(operator, ModuleDataBuilder.marker((IItemProvider) () -> Items.AIR))).rarity;
        return remember(register.registerBuilder(name, (Supplier) () -> apply(operator, ModuleDataBuilder.marker(item))), rarity);
    }

    private static ModuleRegistryObject remember(ModuleRegistryObject module, Rarity rarity) {
        RARITIES.put(module.getKey(), rarity);
        return module;
    }

    /** {@code ItemDeferredRegister.registerModule(module)}. */
    public static ItemRegistryObject<ItemModule> registerModule(ItemDeferredRegister items, ModuleRegistryObject module) {
        return items.registerModule(module, RARITIES.getOrDefault(module.getKey(), Rarity.COMMON));
    }

    /** {@code ItemDeferredRegister.getAllItems()}. */
    public static List<?> getAllItems(ItemDeferredRegister items) {
        return new ArrayList<>(items.getEntries());
    }

    // ---- the modules of an item

    private static Holder<ModuleData<?>> holder(ModuleData<?> data) {
        return MekanismAPI.MODULE_REGISTRY.wrapAsHolder(data);
    }

    private static IModuleContainer container(ItemStack stack) {
        return stack.isEmpty() ? null : IModuleHelper.INSTANCE.getModuleContainer(stack);
    }

    /** {@code IModuleHelper.load}: a module as it is in the item now, null when it has none. */
    public static ModuleView load(IModuleHelper helper, ItemStack stack, IModuleDataProvider type) {
        IModuleContainer container = container(stack);
        IModule<?> module = container == null ? null : container.get(holder(type.getModuleData()));
        return module == null ? null : new ModuleView(module, stack);
    }

    public static List<ModuleView> loadAll(IModuleHelper helper, ItemStack stack) {
        List<ModuleView> all = new ArrayList<>();
        IModuleContainer container = container(stack);
        if (container != null) for (IModule<?> module : container.modules()) all.add(new ModuleView(module, stack));
        return all;
    }

    public static List<ModuleView> loadAll(IModuleHelper helper, ItemStack stack, Class<?> moduleClass) {
        List<ModuleView> all = loadAll(helper, stack);
        all.removeIf(module -> !moduleClass.isInstance(module.getCustomInstance()));
        return all;
    }

    public static List<ModuleData<?>> loadAllTypes(IModuleHelper helper, ItemStack stack) {
        IModuleContainer container = container(stack);
        return container == null ? new ArrayList<>() : new ArrayList<>(container.moduleTypes());
    }

    public static Set<ModuleData<?>> getSupported(IModuleHelper helper, ItemStack stack) {
        return helper.getSupported(stack.getItem());
    }

    public static List<ModuleView> getModules(Object item, ItemStack stack) {
        return loadAll(IModuleHelper.INSTANCE, stack);
    }

    public static ModuleView getModule(Object item, ItemStack stack, IModuleDataProvider type) {
        return load(IModuleHelper.INSTANCE, stack, type);
    }

    public static boolean supportsModule(Object item, ItemStack stack, IModuleDataProvider type) {
        return IModuleHelper.INSTANCE.getSupported(stack.getItem()).contains(type.getModuleData());
    }

    public static boolean hasModule(Object item, ItemStack stack, IModuleDataProvider type) {
        return getModule(item, stack, type) != null;
    }

    public static boolean isModuleEnabled(Object item, ItemStack stack, IModuleDataProvider type) {
        ModuleView module = getModule(item, stack, type);
        return module != null && module.isEnabled();
    }

    public static void addModule(Object item, ItemStack stack, ModuleData type) {
        if (container(stack) instanceof ModuleContainer container) container.addModule(MigrateContext.registries(), stack, holder(type), 1);
    }

    public static void removeModule(Object item, ItemStack stack, ModuleData type) {
        if (container(stack) instanceof ModuleContainer container) container.removeModule(MigrateContext.registries(), stack, holder(type), 1);
    }

    // ---- a module

    public static ICustomModule getCustomInstance(IModule module) {
        ICustomModule own = module.getCustomInstance();
        return own instanceof ModuleAdapter ? ModuleView.of(module).getCustomInstance() : own;
    }

    public static ItemStack getContainer(IModule module) {
        return ModuleView.of(module).getContainer();
    }

    public static IEnergyContainer getEnergyContainer(IModule module) {
        return ModuleView.of(module).getEnergyContainer();
    }

    public static FloatingLong getContainerEnergy(IModule module) {
        return ModuleView.of(module).getContainerEnergy();
    }

    public static boolean hasEnoughEnergy(IModule module, FloatingLongSupplier energy) {
        return ModuleView.of(module).hasEnoughEnergy(energy);
    }

    public static boolean hasEnoughEnergy(IModule module, FloatingLong energy) {
        return ModuleView.of(module).hasEnoughEnergy(energy);
    }

    public static boolean canUseEnergy(IModule module, LivingEntity wearer, IEnergyContainer container, FloatingLong energy, boolean ignoreCreative) {
        return ModuleView.of(module, ItemStack.EMPTY).canUseEnergy(wearer, container, energy, ignoreCreative);
    }

    public static FloatingLong useEnergy(IModule module, LivingEntity wearer, IEnergyContainer container, FloatingLong energy, boolean freeCreative) {
        return ModuleView.of(module, ItemStack.EMPTY).useEnergy(wearer, container, energy, freeCreative);
    }

    public static boolean renderHUD(IModule module) {
        return ModuleView.of(module, ItemStack.EMPTY).renderHUD();
    }

    public static void toggleEnabled(IModule module, Player player, Component modeName) {
        ModuleView.of(module).toggleEnabled(player, modeName);
    }

    // ---- modules and items of Mekanism itself

    public static void changeMode(ModuleJetpackUnit unit, IModule module, Player player, ItemStack stack, int shift, boolean displayChangeMessage) {
        IModuleContainer container = container(stack);
        IModule own = ModuleView.of(module, stack).module();
        if (container != null) unit.changeMode(own, player, container, stack, shift, displayChangeMessage);
    }

    /** {@code ItemJetpack.setMode}. */
    public static void setMode(ItemJetpack item, ItemStack stack, JetpackMode mode) {
        stack.set(item.getModeDataType(), mode);
    }

    private static FloatingLong grown(IModule module, java.util.function.LongSupplier suit, java.util.function.LongSupplier tool) {
        ModuleView view = ModuleView.of(module);
        long base = (view.getContainer().getItem() instanceof ItemMekaSuitArmor ? suit : tool).getAsLong();
        return FloatingLong.create(base).multiply(Math.pow(2, view.getInstalledCount()));
    }

    public static FloatingLong getEnergyCapacity(ModuleEnergyUnit unit, IModule module) {
        return grown(module, MekanismConfig.gear.mekaSuitBaseEnergyCapacity, MekanismConfig.gear.mekaToolBaseEnergyCapacity);
    }

    public static FloatingLong getChargeRate(ModuleEnergyUnit unit, IModule module) {
        return grown(module, MekanismConfig.gear.mekaSuitBaseChargeRate, MekanismConfig.gear.mekaToolBaseChargeRate);
    }

    /** {@code CommonPlayerTickHandler.isGravitationalModulationReady}. */
    public static boolean isGravitationalModulationReady(Player player) {
        if (!MekanismUtils.isPlayingMode(player)) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        IModule<?> module = IModuleHelper.INSTANCE.getIfEnabled(chest, MekanismModules.GRAVITATIONAL_MODULATING_UNIT);
        return module != null && module.hasEnoughEnergy(chest, MekanismConfig.gear.mekaSuitEnergyUsageGravitationalModulation);
    }

    /** {@code MekanismUtils.getFluidsIn(player, change of the bounding box)}. */
    public static Map<?, ?> getFluidsIn(Player player, UnaryOperator<net.minecraft.world.phys.AABB> modifyBoundingBox) {
        return MekanismUtils.getFluidsIn(player, 0, (box, data) -> modifyBoundingBox.apply(box));
    }
}
