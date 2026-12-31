package org.kylebeep.legacyconnector.compat.waila;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaBlockDecorator;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaRegistrar;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Waila -> Jade bridge, Jade-independent half: collects the providers legacy mods register through Waila's IMC
 * callback ({@code sendMessage("Waila", "register", "pkg.Class.method")}). The Jade plugin reads them.
 */
public final class WailaBridge implements IWailaRegistrar, IWailaConfigHandler {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Waila");
    public static final WailaBridge INSTANCE = new WailaBridge();

    /** {@code only}: a registration for one block instance (numeric ids), else every block or tile of the class. */
    public record Registration<P>(P provider, Class<?> target, Object only) {
        public Registration(P provider, Class<?> target) {
            this(provider, target, null);
        }
    }

    /**
     * The registrations of one kind, in Waila's order: class by class as each was first registered, a class's providers in turn. Mods reach Waila's own
     * tables ({@code ModuleRegistrar.bodyBlockProviders}) to ask another mod's providers or to take them out, so the table is what counts here too.
     */
    public static final class Providers<P> extends java.util.AbstractCollection<Registration<P>> {
        public final java.util.LinkedHashMap<Class<?>, ArrayList<P>> byClass = new java.util.LinkedHashMap<>();
        private final List<Registration<P>> single = new ArrayList<>();

        @Override
        public boolean add(Registration<P> r) {
            if (r.provider() == null || r.target() == null) return false;
            if (r.only() != null) return single.add(r);
            List<P> known = byClass.computeIfAbsent(r.target(), k -> new ArrayList<>());
            return !known.contains(r.provider()) && known.add(r.provider());
        }

        private List<Registration<P>> all() {
            List<Registration<P>> out = new ArrayList<>();
            byClass.forEach((target, providers) -> {
                for (P p : providers) out.add(new Registration<>(p, target));
            });
            out.addAll(single);
            return out;
        }

        @Override
        public java.util.Iterator<Registration<P>> iterator() {
            return all().iterator();
        }

        @Override
        public int size() {
            int n = single.size();
            for (List<P> providers : byClass.values()) n += providers.size();
            return n;
        }

        @Override
        public void clear() {
            byClass.clear();
            single.clear();
        }

        /** Waila's {@code getBodyProviders(block)} and its like: the providers of every class the object is of, by the class's place in the table. */
        public Map<Integer, List<P>> of(Object object) {
            Map<Integer, List<P>> out = new java.util.TreeMap<>();
            int i = 0;
            for (var e : byClass.entrySet()) {
                if (e.getKey().isInstance(object)) out.put(i, e.getValue());
                i++;
            }
            return out;
        }
    }

    public final Providers<IWailaBlockDecorator> decorators = new Providers<>();
    private final Map<String, IWailaTooltipRenderer> renderers = new HashMap<>();
    /** What the player looks at while a tooltip is made and drawn (Waila's one accessor object); null before the first. */
    public volatile IWailaCommonAccessor looking;

    public final Providers<IWailaDataProvider> stack = new Providers<>();
    public final Providers<IWailaDataProvider> head = new Providers<>();
    public final Providers<IWailaDataProvider> body = new Providers<>();
    public final Providers<IWailaDataProvider> tail = new Providers<>();
    public final Providers<IWailaDataProvider> nbt = new Providers<>();
    public final Providers<IWailaEntityProvider> entityNbt = new Providers<>();
    public final Providers<IWailaEntityProvider> entityOverride = new Providers<>();
    public final Providers<IWailaEntityProvider> entityHead = new Providers<>();
    public final Providers<IWailaEntityProvider> entityBody = new Providers<>();
    public final Providers<IWailaEntityProvider> entityTail = new Providers<>();
    private final Map<String, Boolean> config = new HashMap<>();
    private final Map<String, HashMap<String, String>> modules = new HashMap<>();

    private WailaBridge() {}

    /** Runs the registration callbacks queued for Waila; called once after legacy postInit. */
    public static void processRegistrations() {
        int n = 0;
        for (FMLInterModComms.IMCMessage msg : FMLInterModComms.mcc$drain("Waila")) {
            if (!msg.isStringMessage()) continue;
            if ("addconfig".equalsIgnoreCase(msg.key)) {
                String[] option = msg.getStringValue().split("\\$\\$");
                if (option.length == 3) INSTANCE.addConfig(option[0], option[1], option[2]);
            }
            if (!"register".equalsIgnoreCase(msg.key)) continue;
            String target = msg.getStringValue();
            int dot = target.lastIndexOf('.');
            try {
                Class<?> cls = Class.forName(target.substring(0, dot), true, Thread.currentThread().getContextClassLoader());
                Method m = cls.getMethod(target.substring(dot + 1), IWailaRegistrar.class);
                m.invoke(null, INSTANCE);
                n++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Waila registration {} failed: {}", target, e.toString());
            }
        }
        if (n > 0) LOG.info("Ran {} legacy Waila registration(s); {} block and {} entity providers", n,
                INSTANCE.head.size() + INSTANCE.body.size() + INSTANCE.tail.size(), INSTANCE.entityHead.size() + INSTANCE.entityBody.size() + INSTANCE.entityTail.size());
    }

    public boolean isEmpty() {
        return head.isEmpty() && body.isEmpty() && tail.isEmpty() && stack.isEmpty()
                && entityHead.isEmpty() && entityBody.isEmpty() && entityTail.isEmpty();
    }

    // ------------------------------------------------------------------ IWailaRegistrar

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
        stack.add(new Registration<>(provider, block));
    }

    @Override
    public void registerHeadProvider(IWailaDataProvider provider, Class<?> block) {
        head.add(new Registration<>(provider, block));
    }

    @Override
    public void registerBodyProvider(IWailaDataProvider provider, Class<?> block) {
        body.add(new Registration<>(provider, block));
    }

    @Override
    public void registerTailProvider(IWailaDataProvider provider, Class<?> block) {
        tail.add(new Registration<>(provider, block));
    }

    @Override
    public void registerNBTProvider(IWailaDataProvider provider, Class<?> block) {
        nbt.add(new Registration<>(provider, block));
    }

    /** 1.6.4 and older registered by numeric block id: the provider applies to that one block. */
    public void registerForBlock(int kind, IWailaDataProvider provider, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        if (block == null) return;
        Registration<IWailaDataProvider> r = new Registration<>(provider, block.getClass(), block);
        switch (kind) {
            case 0 -> stack.add(r);
            case 1 -> head.add(r);
            case 2 -> body.add(r);
            case 3 -> tail.add(r);
            default -> nbt.add(r);
        }
    }

    @Override
    public void registerHeadProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityHead.add(new Registration<>(provider, entity));
    }

    @Override
    public void registerBodyProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityBody.add(new Registration<>(provider, entity));
    }

    @Override
    public void registerTailProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityTail.add(new Registration<>(provider, entity));
    }

    @Override
    public void registerOverrideEntityProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityOverride.add(new Registration<>(provider, entity));
    }

    /** The entity Waila showed for the one it hit: what the first override provider of its class says (null shows none), else that entity. */
    public Entity shownFor(Entity hit, IWailaEntityAccessor accessor) {
        for (var r : entityOverride) if (r.target().isInstance(hit)) return r.provider().getWailaOverride(accessor, this);
        return hit;
    }

    @Override
    public void registerNBTProvider(IWailaEntityProvider provider, Class<?> entity) {
        entityNbt.add(new Registration<>(provider, entity));
    }

    @Override
    public void registerSyncedNBTKey(String key, Class<?> target) {
    }

    /** Runs {@code start} now if a decorator is registered, else with the first one: without any, nothing is drawn or asked each frame. */
    public synchronized void whenDecorated(Runnable start) {
        if (decorators.isEmpty()) whenDecorated = start;
        else start.run();
    }

    private Runnable whenDecorated;

    @Override
    public synchronized void registerDecorator(IWailaBlockDecorator decorator, Class<?> block) {
        decorators.add(new Registration<>(decorator, block));
        Runnable start = whenDecorated;
        whenDecorated = null;
        if (start != null) start.run();
    }

    @Override
    public void registerTooltipRenderer(String name, IWailaTooltipRenderer renderer) {
        renderers.putIfAbsent(name, renderer); // Waila kept the first of a name
    }

    /** The renderer of a name: a mod's, or one of those Waila came with; null when nobody has one. */
    public IWailaTooltipRenderer tooltipRenderer(String name) {
        IWailaTooltipRenderer own = renderers.get(name);
        return own != null ? own : legacyconnector.v1_7_10.mcp.mobius.waila.overlay.tooltiprenderers.BuiltIn.named(name);
    }

    // ------------------------------------------------------------------ IWailaConfigHandler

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
