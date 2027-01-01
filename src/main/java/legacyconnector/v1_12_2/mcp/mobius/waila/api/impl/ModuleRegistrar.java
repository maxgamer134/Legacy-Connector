package legacyconnector.v1_12_2.mcp.mobius.waila.api.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaBlockDecorator;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaRegistrar;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaTooltipRenderer;

/**
 * Waila's registrar and option table for 1.12.2 mods. It only records what the mods register; the Jade half
 * ({@code compat.jade.LegacyConnectorJadePlugin}) runs the providers when the player looks at something.
 */
public class ModuleRegistrar implements IWailaRegistrar, IWailaConfigHandler {
    private static final ModuleRegistrar INSTANCE = new ModuleRegistrar();

    public static ModuleRegistrar instance() {
        return INSTANCE;
    }

    /** {@code by}: the mod whose plugin or message registered it, null when it came to the registrar in another way. */
    public record Registration<P>(P provider, Class<?> target, String by) {
        public Registration(P provider, Class<?> target) {
            this(provider, target, null);
        }
    }

    private String by;

    /** Names the mod the registrations that follow belong to; null for none. */
    public void mcc$by(String mod) {
        by = mod;
    }

    public final List<Registration<IWailaDataProvider>> stack = new ArrayList<>();
    public final List<Registration<IWailaDataProvider>> head = new ArrayList<>();
    public final List<Registration<IWailaDataProvider>> body = new ArrayList<>();
    public final List<Registration<IWailaDataProvider>> tail = new ArrayList<>();
    public final List<Registration<IWailaDataProvider>> nbt = new ArrayList<>();
    public final List<Registration<IWailaEntityProvider>> entityOverride = new ArrayList<>();
    public final List<Registration<IWailaEntityProvider>> entityHead = new ArrayList<>();
    public final List<Registration<IWailaEntityProvider>> entityBody = new ArrayList<>();
    public final List<Registration<IWailaEntityProvider>> entityTail = new ArrayList<>();
    public final List<Registration<IWailaEntityProvider>> entityNbt = new ArrayList<>();
    private final Map<String, IWailaTooltipRenderer> renderers = new HashMap<>();
    private final Map<Class<?>, List<IWailaBlockDecorator>> decorators = new java.util.LinkedHashMap<>();
    private Runnable whenDecorated;
    private legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaCommonAccessor looking;
    private final Map<String, Boolean> config = new HashMap<>();
    private final Map<String, HashMap<String, String>> modules = new HashMap<>();

    protected ModuleRegistrar() {
        config.put("general.showstates", false); // of Waila's own switches the only one that begins off
    }

    public boolean isEmpty() {
        return stack.isEmpty() && head.isEmpty() && body.isEmpty() && tail.isEmpty() && entityHead.isEmpty() && entityBody.isEmpty()
                && entityTail.isEmpty() && entityOverride.isEmpty();
    }

    @Override
    public void addConfig(String modName, String key, String text) {
        addConfig(modName, key, text, true);
    }

    @Override
    public void addConfig(String modName, String key, String text, boolean defaultValue) {
        config.putIfAbsent(key, defaultValue);
        modules.computeIfAbsent(modName, k -> new HashMap<>()).put(key, text);
    }

    @Override
    public void addConfigRemote(String modName, String key, String text) {
        addConfig(modName, key, text, true);
    }

    @Override
    public void addConfigRemote(String modName, String key, String text, boolean defaultValue) {
        addConfig(modName, key, text, defaultValue);
    }

    @Override
    public void addConfig(String modName, String key) {
        addConfig(modName, key, key, true);
    }

    @Override
    public void addConfig(String modName, String key, boolean defaultValue) {
        addConfig(modName, key, key, defaultValue);
    }

    @Override
    public void addConfigRemote(String modName, String key) {
        addConfig(modName, key, key, true);
    }

    @Override
    public void addConfigRemote(String modName, String key, boolean defaultValue) {
        addConfig(modName, key, key, defaultValue);
    }

    @Override
    public void registerStackProvider(IWailaDataProvider provider, Class<?> block) {
        stack.add(new Registration<>(provider, block, by));
    }

    @Override
    public void registerHeadProvider(IWailaDataProvider provider, Class<?> block) {
        head.add(new Registration<>(provider, block, by));
    }

    @Override
    public void registerBodyProvider(IWailaDataProvider provider, Class<?> block) {
        body.add(new Registration<>(provider, block, by));
    }

    @Override
    public void registerTailProvider(IWailaDataProvider provider, Class<?> block) {
        tail.add(new Registration<>(provider, block, by));
    }

    @Override
    public void registerNBTProvider(IWailaDataProvider provider, Class<?> block) {
        nbt.add(new Registration<>(provider, block, by));
    }

    @Override
    public void registerHeadProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityHead.add(new Registration<>(provider, entity, by));
    }

    @Override
    public void registerBodyProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityBody.add(new Registration<>(provider, entity, by));
    }

    @Override
    public void registerTailProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityTail.add(new Registration<>(provider, entity, by));
    }

    @Override
    public void registerOverrideEntityProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityOverride.add(new Registration<>(provider, entity, by));
    }

    /** The entity Waila showed for the one it hit: what the first override provider of its class says (null shows none), else that entity. */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$shownFor(legacyconnector.v1_12_2.net.minecraft.entity.Entity hit,
            legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaEntityAccessor accessor) {
        for (var r : entityOverride) if (r.target().isInstance(hit)) return r.provider().getWailaOverride(accessor, this);
        return hit;
    }

    @Override
    public void registerNBTProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityNbt.add(new Registration<>(provider, entity, by));
    }

    @Override
    public synchronized void registerDecorator(IWailaBlockDecorator decorator, Class<?> block) {
        if (decorator == null || block == null) return;
        var of = decorators.computeIfAbsent(block, k -> new ArrayList<>());
        if (of.contains(decorator)) return;
        of.add(decorator);
        if (whenDecorated != null) {
            whenDecorated.run();
            whenDecorated = null;
        }
    }

    /** Runs {@code start} now if a decorator is registered, else with the first one: without any, nothing is drawn or asked each frame. */
    public synchronized void mcc$whenDecorated(Runnable start) {
        if (decorators.isEmpty()) whenDecorated = start;
        else start.run();
    }

    /** The decorators of a block in Waila's order: by class as first registered, any class or interface the block is an instance of. */
    public synchronized List<IWailaBlockDecorator> mcc$decorators(Object block) {
        List<IWailaBlockDecorator> found = new ArrayList<>();
        decorators.forEach((target, of) -> {
            if (target.isInstance(block)) found.addAll(of);
        });
        return found;
    }

    @Override
    public void registerTooltipRenderer(String name, IWailaTooltipRenderer renderer) {
        renderers.putIfAbsent(name, renderer); // Waila kept the first of a name
    }

    public IWailaTooltipRenderer getTooltipRenderer(String name) {
        return renderers.get(name);
    }

    /** What the player looks at while the tooltip is made and drawn (Waila's one accessor object), for renderers that ask; null before the first. */
    public legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaCommonAccessor mcc$looking() {
        return looking;
    }

    public void mcc$looking(legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaCommonAccessor accessor) {
        looking = accessor;
    }

    @Override
    public Set<String> getModuleNames() {
        return modules.keySet();
    }

    @Override
    public HashMap<String, String> getConfigKeys(String module) {
        return modules.getOrDefault(module, new HashMap<>());
    }

    @Override
    public boolean getConfig(String key, boolean defaultValue) {
        return config.getOrDefault(key, defaultValue);
    }

    @Override
    public boolean getConfig(String key) {
        return getConfig(key, true);
    }

    /** Waila's {@code ConfigHandler.setConfig}: switches one option. */
    public void mcc$setConfig(String key, boolean value) {
        config.put(key, value);
    }
}
