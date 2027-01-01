package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.gear.ICustomModule;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import mekanism.api.gear.ModuleData;
import mekanism.api.gear.config.ModuleConfig;
import mekanism.api.text.IHasTextComponent;
import mekanism.api.text.ILangEntry;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Mekanism 10.4's {@code Module}: a module together with the item it is in. 10.7's module is a value of the item's data without the item; this one holds
 * both, and follows the item when a setting is changed. 10.7's own members answer as 10.7's module does.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ModuleView implements IModule, ModuleConfigItemCreator {
    private IModule<?> current;
    private final ItemStack stack;
    private ICustomModule custom;
    private final List<ModuleSetting<?>> settings = new ArrayList<>();

    ModuleView(IModule<?> module, ItemStack stack) {
        this.current = module;
        this.stack = stack;
    }

    static ModuleView of(IModule module, ItemStack stack) {
        return module instanceof ModuleView view ? view : new ModuleView(module, stack);
    }

    /** For a question 10.7 asks without the item: a worn or held one has this very module. */
    static ModuleView of(IModule module) {
        return module instanceof ModuleView view ? view : new ModuleView(module, WornModules.stackOf(module));
    }

    /** 10.7's own module. */
    IModule<?> module() {
        return current;
    }

    List<ModuleSetting<?>> settings() {
        return settings;
    }

    // ---- 10.4

    public ItemStack getContainer() {
        return stack;
    }

    public IEnergyContainer getEnergyContainer() {
        return StorageUtils.getEnergyContainer(stack, 0);
    }

    public FloatingLong getContainerEnergy() {
        IEnergyContainer energy = getEnergyContainer();
        return energy == null ? FloatingLong.ZERO : FloatingLong.create(energy.getEnergy());
    }

    public boolean hasEnoughEnergy(FloatingLongSupplier energy) {
        return hasEnoughEnergy(energy.get());
    }

    public boolean hasEnoughEnergy(FloatingLong energy) {
        return energy.isZero() || getContainerEnergy().greaterOrEqual(energy);
    }

    public boolean canUseEnergy(LivingEntity wearer, FloatingLong energy) {
        return EnergyCompat.canUseEnergy(this, wearer, energy);
    }

    public boolean canUseEnergy(LivingEntity wearer, FloatingLong energy, boolean ignoreCreative) {
        return EnergyCompat.canUseEnergy(this, wearer, energy, ignoreCreative);
    }

    public boolean canUseEnergy(LivingEntity wearer, IEnergyContainer container, FloatingLong energy, boolean ignoreCreative) {
        return current.canUseEnergy(wearer, container, EnergyCompat.up(energy), ignoreCreative);
    }

    public FloatingLong useEnergy(LivingEntity wearer, FloatingLong energy) {
        return EnergyCompat.useEnergy(this, wearer, energy);
    }

    public FloatingLong useEnergy(LivingEntity wearer, FloatingLong energy, boolean freeCreative) {
        return EnergyCompat.useEnergy(this, wearer, energy, freeCreative);
    }

    public FloatingLong useEnergy(LivingEntity wearer, IEnergyContainer container, FloatingLong energy, boolean freeCreative) {
        return EnergyCompat.extract(energy, whole -> current.useEnergy(wearer, container, whole, freeCreative));
    }

    public boolean renderHUD() {
        return current.getBooleanConfigOrFalse(ModuleConfig.RENDER_HUD_KEY);
    }

    public void toggleEnabled(Player player, Component modeName) {
        IModuleContainer container = container();
        if (container == null) return;
        current.toggleEnabled(container, stack, player, modeName);
        refresh();
    }

    // ---- settings

    @Override
    public <TYPE> IModuleConfigItem<TYPE> createConfigItem(String name, ILangEntry description, ModuleConfigData<TYPE> data) {
        return add(new ModuleSetting<>(this, id(name, description), name, data, null));
    }

    @Override
    public IModuleConfigItem<Boolean> createDisableableConfigItem(String name, ILangEntry description, boolean def, BooleanSupplier isConfigEnabled) {
        return add(new ModuleSetting<>(this, id(name, description), name, new ModuleBooleanData(def), Objects.requireNonNull(isConfigEnabled)));
    }

    private <TYPE> IModuleConfigItem<TYPE> add(ModuleSetting<TYPE> setting) {
        settings.add(setting);
        return setting;
    }

    /** 10.7 makes a setting's text out of its id ({@code module.<namespace>.<path>}); 10.4 was given the text, so the id is read from there. */
    private ResourceLocation id(String name, ILangEntry description) {
        String key = description.getTranslationKey();
        if (key != null && key.startsWith("module.")) {
            int dot = key.indexOf('.', 7);
            ResourceLocation id = dot < 0 ? null : ResourceLocation.tryBuild(key.substring(7, dot), key.substring(dot + 1));
            if (id != null) return id(id.getNamespace(), id.getPath());
        }
        String path = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        ICustomModule own = current.getCustomInstance();
        return id(own instanceof ModuleAdapter adapter ? adapter.namespace : "mekanism", path);
    }

    /** 10.7 reads a setting saved under {@code minecraft} as one of {@code mekanism}: there it would no longer be this one. */
    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace.equals("minecraft") ? "mekanism" : namespace, path);
    }

    private IModuleContainer container() {
        return stack.isEmpty() ? null : IModuleHelper.INSTANCE.getModuleContainer(stack);
    }

    /** What the item holds now; the last known module when it is no longer in there. */
    private IModuleContainer refresh() {
        IModuleContainer container = container();
        IModule<?> there = container == null ? null : container.get(current.getDataHolder());
        if (there == null) return null;
        current = there;
        return container;
    }

    /** The stored value of a setting, null when the item has none. */
    <T> ModuleConfig<T> stored(ResourceLocation id) {
        return current.getConfig(id);
    }

    <T> void store(ResourceLocation id, T value) {
        IModuleContainer container = refresh();
        if (container == null) return;
        ModuleConfig<T> config = current.getConfig(id);
        if (config == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Module setting {} is not stored: {} was registered without it", id, current.getDataHolder());
            return;
        }
        Holder<ModuleData<?>> type = current.getDataHolder();
        container.replaceModuleConfig(MigrateContext.registries(), stack, type, config.with(value));
        refresh();
    }

    // ---- 10.7

    /** The add-on's instance for this item, with its settings made; 10.7's instance for a module of 10.7. */
    @Override
    public ICustomModule getCustomInstance() {
        if (custom == null) {
            custom = current.getCustomInstance();
            if (custom instanceof ModuleAdapter adapter) {
                LegacyModule made = adapter.create();
                custom = made;
                made.init(this, this);
            }
        }
        return custom;
    }

    @Override
    public ModuleData getUntypedData() {
        return current.getUntypedData();
    }

    @Override
    public Holder getDataHolder() {
        return current.getDataHolder();
    }

    @Override
    public ModuleConfig getConfig(ResourceLocation name) {
        return current.getConfig(name);
    }

    @Override
    public int getInstalledCount() {
        return current.getInstalledCount();
    }

    @Override
    public boolean isEnabled() {
        return current.isEnabled();
    }

    @Override
    public boolean handlesModeChange() {
        return current.handlesModeChange();
    }

    @Override
    public boolean handlesRadialModeChange() {
        return current.handlesRadialModeChange();
    }

    @Override
    public boolean handlesAnyModeChange() {
        return current.handlesAnyModeChange();
    }

    @Override
    public void displayModeChange(Player player, Component modeName, IHasTextComponent mode) {
        current.displayModeChange(player, modeName, mode);
    }

    @Override
    public void toggleEnabled(IModuleContainer container, ItemStack item, Player player, Component modeName) {
        current.toggleEnabled(container, item, player, modeName);
        refresh();
    }

    @Override
    public IEnergyContainer getEnergyContainer(ItemStack item) {
        return current.getEnergyContainer(item);
    }

    @Override
    public long getContainerEnergy(ItemStack item) {
        return current.getContainerEnergy(item);
    }

    @Override
    public boolean hasEnoughEnergy(ItemStack item, LongSupplier energy) {
        return current.hasEnoughEnergy(item, energy);
    }

    @Override
    public boolean hasEnoughEnergy(ItemStack item, long energy) {
        return current.hasEnoughEnergy(item, energy);
    }

    @Override
    public boolean canUseEnergy(LivingEntity wearer, ItemStack item, long energy) {
        return current.canUseEnergy(wearer, item, energy);
    }

    @Override
    public boolean canUseEnergy(LivingEntity wearer, ItemStack item, long energy, boolean ignoreCreative) {
        return current.canUseEnergy(wearer, item, energy, ignoreCreative);
    }

    @Override
    public boolean canUseEnergy(LivingEntity wearer, IEnergyContainer container, long energy, boolean ignoreCreative) {
        return current.canUseEnergy(wearer, container, energy, ignoreCreative);
    }

    @Override
    public long useEnergy(LivingEntity wearer, ItemStack item, long energy) {
        return current.useEnergy(wearer, item, energy);
    }

    @Override
    public long useEnergy(LivingEntity wearer, ItemStack item, long energy, boolean freeCreative) {
        return current.useEnergy(wearer, item, energy, freeCreative);
    }

    @Override
    public long useEnergy(LivingEntity wearer, IEnergyContainer container, long energy, boolean freeCreative) {
        return current.useEnergy(wearer, container, energy, freeCreative);
    }
}
