package legacyconnector.v1_7_10.mcp.mobius.waila.api.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaBlockDecorator;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaRegistrar;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;

/**
 * Waila's own registrar ({@code ModuleRegistrar.instance()}), which some mods call directly instead of waiting for the registrar Waila hands
 * to their callback. Everything goes to the Waila -> Jade bridge, the same registrar the callbacks get.
 */
public class ModuleRegistrar implements IWailaRegistrar, IWailaConfigHandler {
    private static final ModuleRegistrar INSTANCE = new ModuleRegistrar();

    // Waila's own tables, which mods read and change
    public final LinkedHashMap<Class<?>, ArrayList<IWailaDataProvider>> headBlockProviders = b().head.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaDataProvider>> bodyBlockProviders = b().body.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaDataProvider>> tailBlockProviders = b().tail.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaDataProvider>> stackBlockProviders = b().stack.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaDataProvider>> NBTDataProviders = b().nbt.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaBlockDecorator>> blockClassDecorators = b().decorators.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaEntityProvider>> headEntityProviders = b().entityHead.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaEntityProvider>> bodyEntityProviders = b().entityBody.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaEntityProvider>> tailEntityProviders = b().entityTail.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaEntityProvider>> overrideEntityProviders = b().entityOverride.byClass;
    public final LinkedHashMap<Class<?>, ArrayList<IWailaEntityProvider>> NBTEntityProviders = b().entityNbt.byClass;

    public Map<Integer, List<IWailaDataProvider>> getHeadProviders(Object block) { return b().head.of(block); }
    public Map<Integer, List<IWailaDataProvider>> getBodyProviders(Object block) { return b().body.of(block); }
    public Map<Integer, List<IWailaDataProvider>> getTailProviders(Object block) { return b().tail.of(block); }
    public Map<Integer, List<IWailaDataProvider>> getStackProviders(Object block) { return b().stack.of(block); }
    public Map<Integer, List<IWailaDataProvider>> getNBTProviders(Object target) { return b().nbt.of(target); }
    public Map<Integer, List<IWailaEntityProvider>> getHeadEntityProviders(Object target) { return b().entityHead.of(target); }
    public Map<Integer, List<IWailaEntityProvider>> getBodyEntityProviders(Object target) { return b().entityBody.of(target); }
    public Map<Integer, List<IWailaEntityProvider>> getTailEntityProviders(Object target) { return b().entityTail.of(target); }
    public Map<Integer, List<IWailaEntityProvider>> getOverrideEntityProviders(Object target) { return b().entityOverride.of(target); }
    public Map<Integer, List<IWailaEntityProvider>> getNBTEntityProviders(Object target) { return b().entityNbt.of(target); }
    public Map<Integer, List<IWailaBlockDecorator>> getBlockDecorators(Object target) { return b().decorators.of(target); }
    public boolean hasHeadProviders(Object target) { return !b().head.of(target).isEmpty(); }
    public boolean hasBodyProviders(Object target) { return !b().body.of(target).isEmpty(); }
    public boolean hasTailProviders(Object target) { return !b().tail.of(target).isEmpty(); }
    public boolean hasStackProviders(Object target) { return !b().stack.of(target).isEmpty(); }
    public boolean hasNBTProviders(Object target) { return !b().nbt.of(target).isEmpty(); }
    public boolean hasHeadEntityProviders(Object target) { return !b().entityHead.of(target).isEmpty(); }
    public boolean hasBodyEntityProviders(Object target) { return !b().entityBody.of(target).isEmpty(); }
    public boolean hasTailEntityProviders(Object target) { return !b().entityTail.of(target).isEmpty(); }
    public boolean hasOverrideEntityProviders(Object target) { return !b().entityOverride.of(target).isEmpty(); }
    public boolean hasNBTEntityProviders(Object target) { return !b().entityNbt.of(target).isEmpty(); }
    public boolean hasBlockDecorator(Object target) { return !b().decorators.of(target).isEmpty(); }
    public IWailaTooltipRenderer getTooltipRenderer(String name) { return b().tooltipRenderer(name); }

    public static ModuleRegistrar instance() {
        return INSTANCE;
    }

    private static WailaBridge b() {
        return WailaBridge.INSTANCE;
    }

    @Override public void addConfig(String modName, String key, String configtext) { b().addConfig(modName, key, configtext); }
    @Override public void addConfig(String modName, String key, String configtext, boolean defaultValue) { b().addConfig(modName, key, configtext, defaultValue); }
    @Override public void addConfigRemote(String modName, String key, String configtext) { b().addConfigRemote(modName, key, configtext); }
    @Override public void addConfigRemote(String modName, String key, String configtext, boolean defaultValue) { b().addConfigRemote(modName, key, configtext, defaultValue); }
    @Override public void addConfig(String modName, String key) { b().addConfig(modName, key); }
    @Override public void addConfig(String modName, String key, boolean defaultValue) { b().addConfig(modName, key, defaultValue); }
    @Override public void addConfigRemote(String modName, String key) { b().addConfigRemote(modName, key); }
    @Override public void addConfigRemote(String modName, String key, boolean defaultValue) { b().addConfigRemote(modName, key, defaultValue); }
    @Override public void registerStackProvider(IWailaDataProvider provider, Class<?> block) { b().registerStackProvider(provider, block); }
    @Override public void registerHeadProvider(IWailaDataProvider provider, Class<?> block) { b().registerHeadProvider(provider, block); }
    @Override public void registerBodyProvider(IWailaDataProvider provider, Class<?> block) { b().registerBodyProvider(provider, block); }
    @Override public void registerTailProvider(IWailaDataProvider provider, Class<?> block) { b().registerTailProvider(provider, block); }
    @Override public void registerNBTProvider(IWailaDataProvider provider, Class<?> block) { b().registerNBTProvider(provider, block); }
    @Override public void registerHeadProvider(IWailaEntityProvider provider, Class<?> entity) { b().registerHeadProvider(provider, entity); }
    @Override public void registerBodyProvider(IWailaEntityProvider provider, Class<?> entity) { b().registerBodyProvider(provider, entity); }
    @Override public void registerTailProvider(IWailaEntityProvider provider, Class<?> entity) { b().registerTailProvider(provider, entity); }
    @Override public void registerOverrideEntityProvider(IWailaEntityProvider provider, Class<?> entity) { b().registerOverrideEntityProvider(provider, entity); }
    @Override public void registerNBTProvider(IWailaEntityProvider provider, Class<?> entity) { b().registerNBTProvider(provider, entity); }
    @Override public void registerDecorator(IWailaBlockDecorator decorator, Class<?> block) { b().registerDecorator(decorator, block); }
    @Override public void registerTooltipRenderer(String name, IWailaTooltipRenderer renderer) { b().registerTooltipRenderer(name, renderer); }
    @Override public void registerSyncedNBTKey(String key, Class<?> target) { b().registerSyncedNBTKey(key, target); }

    @Override public Set<String> getModuleNames() { return b().getModuleNames(); }
    @Override public HashMap<String, String> getConfigKeys(String module) { return b().getConfigKeys(module); }
    @Override public boolean getConfig(String key, boolean defaultValue) { return b().getConfig(key, defaultValue); }
    @Override public boolean getConfig(String key) { return b().getConfig(key); }
}
