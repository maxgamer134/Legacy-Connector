package org.kylebeep.legacyconnector.loader;

import cpw.mods.modlauncher.api.ITransformer;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.coremod.ICoreMod;
import net.neoforged.neoforgespi.language.IModInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A hosted Forge mod that asks to be sorted {@code BEFORE} a mod does not hold that mod up. In Forge (1.20.1, {@code ModList.futureVisitor}) an ordering
 * only sorted the list: every mod's constructor and lifecycle events were started at once, without waiting for another mod. FML 4 makes a mod wait until
 * each mod sorted before it by a dependency has finished. An addon that declares {@code BEFORE} on the mod it needs then runs its whole constructor before
 * its base mod exists, a state no Forge pack had: what the addon adds to the base mod's registers is there when the base mod fills them itself (the same
 * tab registered twice stops the game).
 *
 * <p>The sorted list stays as it is; only the waiting goes. FML's {@code LoadingModList} keeps both, and exists when the core mods are asked for their
 * transformers, before any mod is constructed; this one has none. A wait the other mod asks for itself ({@code AFTER}) stays, and so do those of native mods.
 */
public final class ForgeConstructionOrder implements ICoreMod {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    @Override
    public Iterable<? extends ITransformer<?>> getTransformers() {
        try {
            LoadingModList list = LoadingModList.get();
            if (list != null) for (String line : apply(list)) LOG.info("Legacy Connector: {}", line);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // FML then waits as it does for native mods
            LOG.warn("Legacy Connector: could not lift the waits for hosted mods sorted before others: {}", e.toString());
        }
        return List.of();
    }

    @SuppressWarnings("unchecked")
    static List<String> apply(LoadingModList list) throws ReflectiveOperationException {
        Field f = LoadingModList.class.getDeclaredField("modDependencies");
        f.setAccessible(true);
        return startTogether((Map<IModInfo, List<IModInfo>>) f.get(list), ForgeConstructionOrder::isHosted);
    }

    private static boolean isHosted(IModInfo info) {
        var attributes = info.getOwningFile() == null ? null : info.getOwningFile().getFile().getDiscoveryAttributes();
        return attributes != null && attributes.locator() instanceof LegacyModLocator;
    }

    /**
     * Takes out of {@code waitsFor} (a mod to the mods it waits for) every hosted mod that is only there because it asked to come {@code BEFORE}; answers one
     * line per wait lifted.
     */
    static <T extends IModInfo> List<String> startTogether(Map<T, List<T>> waitsFor, Predicate<IModInfo> hosted) {
        List<String> report = new ArrayList<>();
        for (Map.Entry<T, List<T>> e : waitsFor.entrySet()) {
            T mod = e.getKey();
            List<T> kept = new ArrayList<>();
            for (T before : e.getValue()) {
                boolean lifted = hosted.test(before) && orders(before, mod, IModInfo.Ordering.BEFORE) && !orders(mod, before, IModInfo.Ordering.AFTER);
                if (!lifted) kept.add(before);
                else report.add(mod.getModId() + " does not wait for " + before.getModId() + ", which is sorted before it (Forge started both at once)");
            }
            if (kept.size() != e.getValue().size()) e.setValue(List.copyOf(kept));
        }
        return report;
    }

    private static boolean orders(IModInfo mod, IModInfo other, IModInfo.Ordering ordering) {
        for (IModInfo.ModVersion d : mod.getDependencies()) if (d.getOrdering() == ordering && d.getModId().equals(other.getModId())) return true;
        return false;
    }
}
