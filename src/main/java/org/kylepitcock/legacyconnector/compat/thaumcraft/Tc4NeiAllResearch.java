package org.kylepitcock.legacyconnector.compat.thaumcraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylepitcock.legacyconnector.api.LegacyAccess;
import org.kylepitcock.legacyconnector.api.LegacyApi;
import org.kylepitcock.legacyconnector.compat.nei.NeiBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label (mod id Thaumcraft): Thaumcraft 4's NEI recipe handlers (Thaumcraft NEI Plugin) list an arcane, crucible or infusion
 * recipe only when the player has its research ({@code ThaumcraftApiHelper.isResearchComplete}). NEI asked on every lookup; JEI/EMI ask
 * once while the game loads, before any research is known, so no Thaumcraft recipe was shown. While the NEI bridge builds its recipe list,
 * the local player's completed research (Thaumcraft's client-side table) holds every research key; the table is restored right after.
 * Lookups made while playing still follow the player's research.
 */
public final class Tc4NeiAllResearch {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Compat");
    private static final String MOD_ID = "Thaumcraft";

    private Tc4NeiAllResearch() {}

    public static void register() {
        NeiBridge.addListingScope(Tc4NeiAllResearch::open);
    }

    @SuppressWarnings("unchecked")
    private static AutoCloseable open() {
        if (!LegacyApi.isLoaded(MOD_ID)) return null;
        Class<?> tc = LegacyApi.classOf(MOD_ID, "thaumcraft.common.Thaumcraft").orElse(null);
        Class<?> categories = LegacyApi.classOf(MOD_ID, "thaumcraft.api.research.ResearchCategories").orElse(null);
        if (tc == null || categories == null) return null;
        Object proxy = LegacyAccess.getStatic(tc, "proxy");
        if (proxy == null || !(LegacyAccess.invoke(proxy, "getCompletedResearch") instanceof Map<?, ?> raw)) return null;
        Map<String, Object> completed = (Map<String, Object>) raw;
        ArrayList<String> all = new ArrayList<>();
        if (LegacyAccess.getStatic(categories, "researchCategories") instanceof Map<?, ?> cats) {
            for (Object cat : cats.values()) {
                if (LegacyAccess.getField(cat, "research") instanceof Map<?, ?> research) {
                    for (Object key : research.keySet()) all.add(String.valueOf(key));
                }
            }
        }
        if (all.isEmpty()) return null;
        Set<String> names = playerNames();
        Map<String, Object> previous = new HashMap<>();
        for (String name : names) {
            previous.put(name, completed.get(name));
            completed.put(name, new ArrayList<>(all));
        }
        LOG.debug("Thaumcraft research opened for the NEI listing ({} keys, players {})", all.size(), names);
        return () -> {
            for (String name : names) {
                Object before = previous.get(name);
                if (before == null) completed.remove(name);
                else completed.put(name, before);
            }
        };
    }

    /** The names the handlers may ask with: the session user and the local player (they are the same in a normal game). */
    private static Set<String> playerNames() {
        Set<String> out = new LinkedHashSet<>();
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            out.add(mc.getUser().getName());
            if (mc.player != null) out.add(mc.player.getGameProfile().getName());
        } catch (RuntimeException | LinkageError e) {
            // no client: nothing to open
        }
        List<String> copy = new ArrayList<>(out);
        out.clear();
        out.addAll(copy);
        return out;
    }
}
