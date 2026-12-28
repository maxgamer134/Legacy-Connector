package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Custom stats of legacy mods (every in-place Forge version, 1.16.5 to 1.20.1). Legacy mods make them in common setup ({@code Stats.makeCustomStat},
 * Forge's {@code registerCustom}), after 1.21.1 froze the stat registry, which NeoForge syncs to clients by numeric id. The loader lists the ids each
 * mod makes with a constant name ({@code META-INF/legacyconnector/custom-stats.txt} of the translated jar); they are registered here, while the
 * registry is open, and the mod's late call finds its stat already there. A name the loader could not see (built at run time) is registered late
 * into the frozen registry, and logged; NeoForge's frozen snapshot (what it restores on leaving a world) is then taken again. The client still numbers
 * such a stat by its own registration, which the server's registry sync remaps by name.
 */
public final class CustomStats1201 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Stats");
    private static final String RESOURCE = "META-INF/legacyconnector/custom-stats.txt";
    private static final Set<Identifier> LATE = ConcurrentHashMap.newKeySet();

    private CustomStats1201() {}

    /** The layer's mod bus listener: the listed ids into the stat registry while it is open. */
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CUSTOM_STAT)) return;
        int n = 0;
        Set<Identifier> seen = new java.util.HashSet<>();
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            Path list;
            try {
                list = info.getFile().findResource(RESOURCE.split("/"));
            } catch (RuntimeException e) {
                continue;
            }
            if (list == null || !Files.isRegularFile(list)) continue;
            try {
                for (String line : new String(Files.readAllBytes(list), StandardCharsets.UTF_8).split("\\R")) {
                    Identifier id = Identifier.tryParse(line.strip());
                    if (id == null || line.isBlank()) continue;
                    // one id in two jars' lists (a library and its add-on both make it), or registered already: once
                    if (!seen.add(id) || net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT.containsKey(id)) continue;
                    event.register(Registries.CUSTOM_STAT, id, () -> id);
                    n++;
                }
            } catch (java.io.IOException | RuntimeException e) {
                LOG.warn("Legacy Connector: could not read the custom stats of {}: {}", info.getFile().getFileName(), e.toString());
            }
        }
        if (n > 0) LOG.info("Legacy Connector: {} custom stat(s) of legacy mods registered ahead of their setup", n);
    }

    /**
     * NeoForge restores the registries to the snapshot it took when they froze ({@code RegistryManager.revertToFrozen}, on leaving a world or a
     * server); a stat registered after that would be dropped then. The snapshot is taken again, as NeoForge takes it, while no world is open (mod
     * setup, where legacy mods make their stats): with a server's snapshot applied it would record the server's numbering.
     */
    private static void refreshFrozenSnapshot() {
        if (net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null) return;
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() && ClientState.connected()) return;
        takeFrozenSnapshot();
    }

    /** NeoForge's package-private {@code RegistryManager.takeFrozenSnapshot()}; false when it could not be called. */
    static boolean takeFrozenSnapshot() {
        try {
            var take = net.neoforged.neoforge.registries.RegistryManager.class.getDeclaredMethod("takeFrozenSnapshot");
            take.setAccessible(true);
            take.invoke(null);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Legacy Connector: could not refresh the frozen registry snapshot after a late custom stat: {}", e.toString());
            return false;
        }
    }

    private static final class ClientState {
        static boolean connected() {
            return net.minecraft.client.Minecraft.getInstance() != null && net.minecraft.client.Minecraft.getInstance().getConnection() != null;
        }
    }

    /**
     * The registered id object equal to {@code id} (a stat's registry looks its value up by identity, so {@code Stats.CUSTOM.get(id)} needs the very
     * object registered ahead), else {@code id}.
     */
    public static Identifier canonical(Identifier id) {
        Object registered = net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT.getValue(id);
        return registered instanceof Identifier r ? r : id;
    }

    /**
     * A custom stat a legacy mod makes: the entry registered ahead ({@link #onRegister}) or by an earlier call when there is one; a new id in a frozen
     * registry is registered late (logged once); anything else the normal way ({@code normal}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object register(Registry registry, Identifier id, Object value, Supplier<Object> normal) {
        if (registry.containsKey(id)) return registry.getValue(id);
        if (registry instanceof MappedRegistry<?> mapped && mapped.frozen) {
            if (LATE.add(id)) LOG.warn("Legacy Connector: custom stat {} registered after the stat registry froze (its name is not a constant the loader could "
                    + "list): clients joining a server may number it differently", id);
            Object out = MiscCompat.registerLate(registry, id, value);
            refreshFrozenSnapshot();
            return out;
        }
        return normal.get();
    }
}
