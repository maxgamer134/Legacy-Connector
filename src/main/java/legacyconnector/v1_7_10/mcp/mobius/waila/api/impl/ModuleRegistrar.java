package legacyconnector.v1_7_10.mcp.mobius.waila.api.impl;

import java.util.HashMap;
import java.util.Set;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaRegistrar;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;

/**
 * Waila's own registrar ({@code ModuleRegistrar.instance()}), which some mods call directly instead of waiting for the registrar Waila hands
 * to their callback. Everything goes to the Waila -> Jade bridge, the same registrar the callbacks get.
 */
public class ModuleRegistrar implements IWailaRegistrar, IWailaConfigHandler {
    private static final ModuleRegistrar INSTANCE = new ModuleRegistrar();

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
    @Override public void registerSyncedNBTKey(String key, Class<?> target) { b().registerSyncedNBTKey(key, target); }

    @Override public Set<String> getModuleNames() { return b().getModuleNames(); }
    @Override public HashMap<String, String> getConfigKeys(String module) { return b().getConfigKeys(module); }
    @Override public boolean getConfig(String key, boolean defaultValue) { return b().getConfig(key, defaultValue); }
    @Override public boolean getConfig(String key) { return b().getConfig(key); }
}
