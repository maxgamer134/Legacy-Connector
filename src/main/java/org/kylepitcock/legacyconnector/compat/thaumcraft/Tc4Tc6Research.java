package org.kylepitcock.legacyconnector.compat.thaumcraft;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylepitcock.legacyconnector.api.LegacyVersion;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.kylepitcock.legacyconnector.core.pack.GeneratedTranslations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Thaumcraft 4 and 6 side by side: one research, both Thaumonomicons). Research changed between the versions (TC4: aspect
 * research notes on the Research Table; TC6: knowledge and theorycraft), so each book keeps its own mechanic, and both books show all of it:
 *
 * <ul>
 *   <li><b>Both books, everything.</b> Every research entry of one version, add-ons' included, that the other version lacks is mirrored
 *       into the other version's book, in the matching category (TC4 Thaumaturgy is TC6 Auromancy, TC6 Infusion is TC4 Artifice; same key,
 *       then same name; otherwise the category is added), to the right of the category's own entries, with its parents, icon and text.</li>
 *   <li><b>Each book researches its way, scaled.</b> A mirrored TC6 entry is a TC4 research note: complexity and aspects from what TC6
 *       asks (theory counts double, observation and required items once; the category's main aspects). A mirrored TC4 entry is a TC6
 *       entry asking theory as large as TC4's complexity and observation from the size of its aspect list, in the matching TC6 category.</li>
 *   <li><b>One research.</b> Research finished in either version is finished in the other (loader {@code transform/compat/ResearchSyncHooks},
 *       and on login for earlier progress). The copy skips the other version's completion code, so warp is granted once: by the entry
 *       the player researched. A mirror carries its original's warp.</li>
 * </ul>
 */
public final class Tc4Tc6Research {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ThaumcraftResearch");
    private static final String[] OLD = {"legacyconnector_relocated.sbs_1_7_10.", ""};
    private static final String[] NEW = {"", "legacyconnector_relocated.sbs_1_12_2."};
    /** TC4 category -> TC6 category of the same field (both directions). */
    private static final Map<String, String> TO6 = Map.of("BASICS", "BASICS", "THAUMATURGY", "AUROMANCY", "ALCHEMY", "ALCHEMY",
            "ARTIFICE", "ARTIFICE", "GOLEMANCY", "GOLEMANCY", "ELDRITCH", "ELDRITCH");
    private static final Map<String, String> TO4 = Map.of("BASICS", "BASICS", "AUROMANCY", "THAUMATURGY", "ALCHEMY", "ALCHEMY",
            "ARTIFICE", "ARTIFICE", "INFUSION", "ARTIFICE", "GOLEMANCY", "GOLEMANCY", "ELDRITCH", "ELDRITCH");
    private static final ThreadLocal<Boolean> COPYING = ThreadLocal.withInitial(() -> false);

    private static volatile Tc4 tc4;
    private static volatile Tc6 tc6;

    private Tc4Tc6Research() {}

    // ------------------------------------------------------------------ setup (after every legacy postInit)

    public static void apply() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        String p4 = prefix(loader, OLD, "thaumcraft.api.research.ResearchItem");
        String p6 = prefix(loader, NEW, "thaumcraft.api.research.ResearchEntry");
        if (p4 == null || p6 == null) return;
        try {
            Tc4 a = new Tc4(loader, p4);
            Tc6 b = new Tc6(loader, p6);
            int to6 = mirrorInto6(a, b);
            int to4 = mirrorInto4(a, b);
            tc4 = a;
            tc6 = b;
            NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
                if (e.getEntity() instanceof ServerPlayer p) reconcile(p);
            });
            LOG.info("Thaumcraft 4 and 6 share their research: {} TC4 entries shown in TC6's Thaumonomicon, {} TC6 entries in TC4's", to6, to4);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.warn("Sharing research between Thaumcraft 4 and 6 failed: {}", ex.toString());
        }
    }

    private static String prefix(ClassLoader loader, String[] prefixes, String name) {
        for (String p : prefixes) {
            try {
                Class.forName(p + name, false, loader);
                return p;
            } catch (ClassNotFoundException | LinkageError ex) {
                // next
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ TC4 entries in TC6's book

    private static int mirrorInto6(Tc4 a, Tc6 b) throws ReflectiveOperationException {
        Map<String, List<Object>> byTarget = new LinkedHashMap<>();
        for (var cat : a.categories().entrySet()) {
            String target = b.category(TO6.getOrDefault(cat.getKey(), cat.getKey()), a.categoryName(cat.getKey()));
            for (Object item : a.items(cat.getValue())) {
                String key = a.key(item);
                if (b.entry(key) != null || a.isVirtual(item)) continue; // TC6 has it (one research by key) or nothing to show
                byTarget.computeIfAbsent(target != null ? target : cat.getKey(), k -> new ArrayList<>()).add(item);
            }
        }
        int n = 0;
        for (var e : byTarget.entrySet()) {
            String target = e.getKey();
            Object category = b.categoryObject(target);
            if (category == null) category = b.addCategory(target, a, e.getValue());
            int[] bounds = b.bounds(category);
            int minCol = Integer.MAX_VALUE;
            for (Object item : e.getValue()) minCol = Math.min(minCol, a.column(item));
            int dx = (bounds[1] == Integer.MIN_VALUE ? 0 : bounds[1] + 3) - minCol;
            String knowledgeCategory = b.isNative(target) ? target : "BASICS"; // theory a player can earn
            for (Object item : e.getValue()) {
                try {
                    b.addMirror(category, target, knowledgeCategory, a, item, dx);
                    n++;
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    LOG.debug("TC4 research {} not shown in TC6's book: {}", a.key(item), ex.toString());
                }
            }
            b.grow(category);
        }
        return n;
    }

    // ------------------------------------------------------------------ TC6 entries in TC4's book

    private static int mirrorInto4(Tc4 a, Tc6 b) throws ReflectiveOperationException {
        Map<String, List<Object>> byTarget = new LinkedHashMap<>();
        for (var cat : b.categories().entrySet()) {
            String target = TO4.getOrDefault(cat.getKey(), cat.getKey());
            for (Object entry : b.entries(cat.getValue())) {
                String key = b.key(entry);
                if (b.isMirror(key) || a.item(key) != null) continue;
                byTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(entry);
            }
        }
        int n = 0;
        for (var e : byTarget.entrySet()) {
            String target = e.getKey();
            if (a.categoryObject(target) == null) a.addCategory(target, b, b.categoryObject(target)); // a TC6-only category keeps its key
            Object category = a.categoryObject(target);
            if (category == null) continue;
            int[] bounds = a.bounds(category);
            int minCol = Integer.MAX_VALUE;
            for (Object entry : e.getValue()) minCol = Math.min(minCol, b.column(entry));
            int dx = (bounds[1] == Integer.MIN_VALUE ? 0 : bounds[1] + 3) - minCol;
            for (Object entry : e.getValue()) {
                try {
                    a.addMirror(target, b, entry, dx);
                    n++;
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    LOG.debug("TC6 research {} not shown in TC4's book: {}", b.key(entry), ex.toString());
                }
            }
            a.grow(category);
        }
        return n;
    }

    // ------------------------------------------------------------------ one research (hooks from ResearchSyncHooks)

    /** TC4 recorded {@code key} for {@code player}: TC6 learns it (raw, no warp). */
    public static boolean tc4Completed(boolean done, String player, String key) {
        Tc6 b = tc6;
        if (!done || b == null || COPYING.get() || key == null) return done;
        ServerPlayer p = player(player);
        if (p == null) return done;
        COPYING.set(true);
        try {
            b.learn(p, key);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.debug("TC6 did not learn {} from TC4: {}", key, ex.toString());
        } finally {
            COPYING.set(false);
        }
        return done;
    }

    /** TC6 progressed {@code key}: once complete, TC4 learns it (raw, no warp). */
    public static boolean tc6Progressed(boolean done, Object player, String key, boolean popups) {
        Tc4 a = tc4;
        Tc6 b = tc6;
        if (!done || a == null || b == null || COPYING.get() || key == null) return done;
        try {
            if (!(player instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity entity)) return done;
            if (!(entity.mcc$modern() instanceof ServerPlayer p) || !b.complete(p, key)) return done;
            COPYING.set(true);
            try {
                a.learn(p, key);
            } finally {
                COPYING.set(false);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.debug("TC4 did not learn {} from TC6: {}", key, ex.toString());
        }
        return done;
    }

    /** On login: research one version finished while the other was absent (or before this layer shared it) counts in both. */
    private static void reconcile(ServerPlayer p) {
        Tc4 a = tc4;
        Tc6 b = tc6;
        if (a == null || b == null) return;
        COPYING.set(true);
        try {
            for (String key : a.known(p)) if (b.has(key) && !b.complete(p, key)) b.learn(p, key);
            for (String key : b.known(p)) if (a.item(key) != null && !a.knows(p, key)) a.learn(p, key);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.debug("Research of {} not reconciled between Thaumcraft 4 and 6: {}", p.getScoreboardName(), ex.toString());
        } finally {
            COPYING.set(false);
        }
    }

    private static ServerPlayer player(String name) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null || name == null ? null : server.getPlayerList().getPlayerByName(name);
    }

    // ------------------------------------------------------------------ text

    private static final Map<Class<?>, Map<String, String>> LANG = new ConcurrentHashMap<>();

    /** English text of a translation key: generated or bundled translations, else the lang file of the jar holding {@code owner}. */
    static String text(String key, Class<?> owner) {
        if (key == null) return null;
        String v = GeneratedTranslations.get("en_us", key);
        if (v != null) return v;
        return LANG.computeIfAbsent(owner, Tc4Tc6Research::readLang).get(key);
    }

    private static Map<String, String> readLang(Class<?> owner) {
        Map<String, String> out = new HashMap<>();
        for (String name : new String[] {"/assets/thaumcraft/lang/en_us.lang", "/assets/thaumcraft/lang/en_US.lang"}) {
            try (InputStream in = owner.getResourceAsStream(name)) {
                if (in == null) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    int eq = line.indexOf('=');
                    if (eq > 0 && !line.startsWith("#")) out.putIfAbsent(line.substring(0, eq).trim(), line.substring(eq + 1));
                }
            } catch (java.io.IOException | RuntimeException ex) {
                // no lang file there
            }
        }
        return out;
    }

    private static void translate(String key, String value) {
        if (key != null && value != null && !value.isEmpty()) GeneratedTranslations.put("en_us", key, value);
    }

    // ------------------------------------------------------------------ Thaumcraft 4 (1.7.10)

    private static final class Tc4 {
        final ClassLoader loader;
        final String p;
        final Class<?> categories, categoryList, item, page, aspect, aspectList, api, manager;
        final Map<String, Object> mirrors = new ConcurrentHashMap<>();

        Tc4(ClassLoader loader, String p) throws ReflectiveOperationException {
            this.loader = loader;
            this.p = p;
            categories = c("thaumcraft.api.research.ResearchCategories");
            categoryList = c("thaumcraft.api.research.ResearchCategoryList");
            item = c("thaumcraft.api.research.ResearchItem");
            page = c("thaumcraft.api.research.ResearchPage");
            aspect = c("thaumcraft.api.aspects.Aspect");
            aspectList = c("thaumcraft.api.aspects.AspectList");
            api = c("thaumcraft.api.ThaumcraftApi");
            manager = c("thaumcraft.common.lib.research.ResearchManager");
        }

        Class<?> c(String name) throws ClassNotFoundException {
            return Class.forName(p + name, true, loader);
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> categories() throws ReflectiveOperationException {
            return new LinkedHashMap<>((Map<String, Object>) categories.getField("researchCategories").get(null));
        }

        Object categoryObject(String key) throws ReflectiveOperationException {
            return categories().get(key);
        }

        String categoryName(String key) {
            return text("tc.research_category." + key, item);
        }

        @SuppressWarnings("unchecked")
        Collection<Object> items(Object category) throws ReflectiveOperationException {
            return new ArrayList<>(((Map<String, Object>) categoryList.getField("research").get(category)).values());
        }

        Object item(String key) throws ReflectiveOperationException {
            return categories.getMethod("getResearch", String.class).invoke(null, key);
        }

        String key(Object item) {
            try {
                return (String) this.item.getField("key").get(item);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }

        int column(Object item) throws ReflectiveOperationException {
            return this.item.getField("displayColumn").getInt(item);
        }

        boolean isVirtual(Object item) throws ReflectiveOperationException {
            return (Boolean) this.item.getMethod("isVirtual").invoke(item);
        }

        boolean flag(Object item, String name) throws ReflectiveOperationException {
            return (Boolean) this.item.getMethod(name).invoke(item);
        }

        int[] bounds(Object category) throws ReflectiveOperationException {
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            for (Object i : items(category)) {
                if (mirrors.containsKey(key(i))) continue;
                min = Math.min(min, column(i));
                max = Math.max(max, column(i));
            }
            return new int[] {min, max};
        }

        void grow(Object category) throws ReflectiveOperationException {
            int minC = Integer.MAX_VALUE, maxC = Integer.MIN_VALUE, minR = Integer.MAX_VALUE, maxR = Integer.MIN_VALUE;
            for (Object i : items(category)) {
                int c = column(i), r = item.getField("displayRow").getInt(i);
                minC = Math.min(minC, c);
                maxC = Math.max(maxC, c);
                minR = Math.min(minR, r);
                maxR = Math.max(maxR, r);
            }
            if (maxC < minC) return;
            categoryList.getField("minDisplayColumn").setInt(category, Math.min(categoryList.getField("minDisplayColumn").getInt(category), minC));
            categoryList.getField("maxDisplayColumn").setInt(category, Math.max(categoryList.getField("maxDisplayColumn").getInt(category), maxC));
            categoryList.getField("minDisplayRow").setInt(category, Math.min(categoryList.getField("minDisplayRow").getInt(category), minR));
            categoryList.getField("maxDisplayRow").setInt(category, Math.max(categoryList.getField("maxDisplayRow").getInt(category), maxR));
        }

        Object location(String id) {
            return id == null ? null : new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(id);
        }

        /** A TC6 category TC4 lacks: registered with TC6's icon and background. */
        void addCategory(String key, Tc6 b, Object tc6Category) throws ReflectiveOperationException {
            String icon = "thaumcraft:textures/research/cat_" + key.toLowerCase(java.util.Locale.ROOT) + ".png";
            String background = "thaumcraft:textures/gui/gui_research_back_1.jpg";
            if (tc6Category != null) {
                Object i = b.category.getField("icon").get(tc6Category);
                Object bg = b.category.getField("background").get(tc6Category);
                if (i != null) icon = i.toString();
                if (bg != null) background = bg.toString();
            }
            Class<?> rl = legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation.class;
            categories.getMethod("registerCategory", String.class, rl, rl).invoke(null, key, location(icon), location(background));
            translate("tc.research_category." + key, text("tc.research_category." + key, b.entry) != null
                    ? text("tc.research_category." + key, b.entry) : b.categoryName(key));
        }

        /** A TC6 entry as a TC4 research note, scaled to what TC6 asks. */
        void addMirror(String category, Tc6 b, Object entry, int dx) throws ReflectiveOperationException {
            String key = b.key(entry);
            int cost = b.cost(entry);
            int complexity = cost <= 3 ? 1 : cost <= 8 ? 2 : 3;
            Object tags = aspectList.getConstructor().newInstance();
            Method add = aspectList.getMethod("add", aspect, int.class);
            int amount = Math.max(1, Math.min(6, 1 + cost / 2));
            int added = 0;
            for (String tag : b.categoryAspects(b.categoryOf(entry), 3)) {
                Object a = aspect.getMethod("getAspect", String.class).invoke(null, tag);
                if (a == null) continue;
                add.invoke(tags, a, amount);
                added++;
            }
            if (added == 0) for (String tag : new String[] {"praecantatio", "cognitio"}) {
                Object a = aspect.getMethod("getAspect", String.class).invoke(null, tag);
                if (a != null) add.invoke(tags, a, amount);
            }
            int col = b.column(entry) + dx, row = b.row(entry);
            Object icon = b.icon4(entry);
            Object made;
            if (icon instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
                made = item.getConstructor(String.class, String.class, aspectList, int.class, int.class, int.class,
                        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class).newInstance(key, category, tags, col, row, complexity, stack);
            } else {
                made = item.getConstructor(String.class, String.class, aspectList, int.class, int.class, int.class,
                        legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation.class).newInstance(key, category, tags, col, row, complexity,
                        location(icon instanceof String s ? s : "thaumcraft:textures/misc/r_aspects.png"));
            }
            List<String> parents = new ArrayList<>(), hidden = new ArrayList<>();
            for (String parent : b.parents(entry)) {
                if (parent.startsWith("~")) hidden.add(parent.substring(1));
                else parents.add(parent);
            }
            if (!parents.isEmpty()) item.getMethod("setParents", String[].class).invoke(made, (Object) parents.toArray(new String[0]));
            if (!hidden.isEmpty()) item.getMethod("setParentsHidden", String[].class).invoke(made, (Object) hidden.toArray(new String[0]));
            if (b.hasMeta(entry, "ROUND")) item.getMethod("setRound").invoke(made);
            if (b.hasMeta(entry, "SPIKY")) item.getMethod("setSpecial").invoke(made);
            if (b.hasMeta(entry, "HIDDEN")) item.getMethod("setConcealed").invoke(made);
            if (b.hasMeta(entry, "AUTOUNLOCK")) item.getMethod("setAutoUnlock").invoke(made);
            // pages: every stage's and addendum's text, in order
            List<Object> pages = new ArrayList<>();
            int n = 0;
            for (String t : b.texts(entry)) {
                String pageKey = "legacyconnector.tc6research." + key + "." + (n++);
                translate(pageKey, t);
                pages.add(page.getConstructor(String.class).newInstance(pageKey));
            }
            Object array = Array.newInstance(page, pages.size());
            for (int i = 0; i < pages.size(); i++) Array.set(array, i, pages.get(i));
            item.getMethod("setPages", array.getClass()).invoke(made, array);
            translate("tc.research_name." + key, b.name(entry));
            translate("tc.research_text." + key, b.categoryName(b.categoryOf(entry)));
            int warp = b.warp(entry);
            if (warp > 0) api.getMethod("addWarpToResearch", String.class, int.class).invoke(null, key, warp);
            item.getMethod("registerResearchItem").invoke(made);
            mirrors.put(key, made);
        }

        int warp(String key) throws ReflectiveOperationException {
            return (Integer) api.getMethod("getWarp", Object.class).invoke(null, key);
        }

        @SuppressWarnings("unchecked")
        List<String> known(ServerPlayer p) throws ReflectiveOperationException {
            Object list = manager.getMethod("getResearchForPlayer", String.class).invoke(null, p.getScoreboardName());
            return list == null ? List.of() : new ArrayList<>((List<String>) list);
        }

        boolean knows(ServerPlayer p, String key) throws ReflectiveOperationException {
            return (Boolean) manager.getMethod("isResearchComplete", String.class, String.class).invoke(null, p.getScoreboardName(), key);
        }

        /** Records the research the way TC4 stores it, without TC4's completion (no warp), saves and tells the client. */
        void learn(ServerPlayer p, String key) throws ReflectiveOperationException {
            if (knows(p, key)) return;
            Method raw;
            try {
                raw = manager.getMethod("lc$completeResearchUnsaved", String.class, String.class);
            } catch (NoSuchMethodException ex) {
                raw = manager.getMethod("completeResearchUnsaved", String.class, String.class);
            }
            if (!(Boolean) raw.invoke(null, p.getScoreboardName(), key)) return;
            Object legacy = org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(p);
            for (Method m : manager.getMethods()) {
                if (m.getName().equals("scheduleSave") && m.getParameterCount() == 1) m.invoke(null, legacy);
            }
            try {
                Object handler = c("thaumcraft.common.lib.network.PacketHandler").getField("INSTANCE").get(null);
                Object packet = c("thaumcraft.common.lib.network.playerdata.PacketResearchComplete").getConstructor(String.class).newInstance(key);
                for (Method m : handler.getClass().getMethods()) {
                    if (m.getName().equals("sendTo") && m.getParameterCount() == 2) {
                        m.invoke(handler, packet, legacy);
                        break;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ex) {
                // the client learns it on its next sync
            }
        }
    }

    // ------------------------------------------------------------------ Thaumcraft 6 (1.12.2)

    private static final class Tc6 {
        final ClassLoader loader;
        final String p;
        final Class<?> categories, category, entry, stage, knowledgeReq, meta, knowType, aspect, aspectList, caps, playerKnowledge;
        final Map<String, Object> mirrors = new ConcurrentHashMap<>();
        final java.util.Set<String> native6 = ConcurrentHashMap.newKeySet();

        Tc6(ClassLoader loader, String p) throws ReflectiveOperationException {
            this.loader = loader;
            this.p = p;
            categories = c("thaumcraft.api.research.ResearchCategories");
            category = c("thaumcraft.api.research.ResearchCategory");
            entry = c("thaumcraft.api.research.ResearchEntry");
            stage = c("thaumcraft.api.research.ResearchStage");
            knowledgeReq = c("thaumcraft.api.research.ResearchStage$Knowledge");
            meta = c("thaumcraft.api.research.ResearchEntry$EnumResearchMeta");
            knowType = c("thaumcraft.api.capabilities.IPlayerKnowledge$EnumKnowledgeType");
            aspect = c("thaumcraft.api.aspects.Aspect");
            aspectList = c("thaumcraft.api.aspects.AspectList");
            caps = c("thaumcraft.api.capabilities.ThaumcraftCapabilities");
            playerKnowledge = c("thaumcraft.api.capabilities.IPlayerKnowledge");
            native6.addAll(categories().keySet());
        }

        Class<?> c(String name) throws ClassNotFoundException {
            return Class.forName(p + name, true, loader);
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> categories() throws ReflectiveOperationException {
            return new LinkedHashMap<>((Map<String, Object>) categories.getField("researchCategories").get(null));
        }

        Object categoryObject(String key) throws ReflectiveOperationException {
            return categories().get(key);
        }

        boolean isNative(String key) {
            return native6.contains(key);
        }

        /** The TC6 category a TC4 one goes in: the mapped key, then a category with the same name; null when none. */
        String category(String key, String name) throws ReflectiveOperationException {
            Map<String, Object> all = categories();
            if (all.containsKey(key)) return key;
            if (name != null) for (String k : all.keySet()) if (name.equalsIgnoreCase(categoryName(k))) return k;
            return null;
        }

        String categoryName(String key) {
            String t = text("tc.research_category." + key, entry);
            return t != null ? t : key.charAt(0) + key.substring(1).toLowerCase(java.util.Locale.ROOT);
        }

        @SuppressWarnings("unchecked")
        Collection<Object> entries(Object category) throws ReflectiveOperationException {
            return new ArrayList<>(((Map<String, Object>) this.category.getField("research").get(category)).values());
        }

        Object entry(String key) throws ReflectiveOperationException {
            return categories.getMethod("getResearch", String.class).invoke(null, key);
        }

        boolean has(String key) throws ReflectiveOperationException {
            return entry(key) != null;
        }

        boolean isMirror(String key) {
            return mirrors.containsKey(key);
        }

        String key(Object e) throws ReflectiveOperationException {
            return (String) entry.getMethod("getKey").invoke(e);
        }

        String categoryOf(Object e) throws ReflectiveOperationException {
            return (String) entry.getMethod("getCategory").invoke(e);
        }

        int column(Object e) throws ReflectiveOperationException {
            return (Integer) entry.getMethod("getDisplayColumn").invoke(e);
        }

        int row(Object e) throws ReflectiveOperationException {
            return (Integer) entry.getMethod("getDisplayRow").invoke(e);
        }

        String name(Object e) throws ReflectiveOperationException {
            String n = (String) entry.getMethod("getName").invoke(e);
            String t = text(n, entry);
            return t != null ? t : n;
        }

        String[] parents(Object e) throws ReflectiveOperationException {
            String[] p = (String[]) entry.getMethod("getParents").invoke(e);
            return p == null ? new String[0] : p;
        }

        boolean hasMeta(Object e, String name) throws ReflectiveOperationException {
            Object m = constant(meta, name);
            return (Boolean) entry.getMethod("hasMeta", meta).invoke(e, m);
        }

        Object[] stages(Object e) throws ReflectiveOperationException {
            Object[] s = (Object[]) entry.getMethod("getStages").invoke(e);
            return s == null ? new Object[0] : s;
        }

        /** What a TC6 entry asks, in TC4 terms: theory counts double, observation and each required item or craft once. */
        int cost(Object e) throws ReflectiveOperationException {
            int cost = 0;
            for (Object s : stages(e)) {
                Object[] know = (Object[]) stage.getMethod("getKnow").invoke(s);
                if (know != null) for (Object k : know) {
                    int amount = knowledgeReq.getField("amount").getInt(k);
                    cost += "THEORY".equals(((Enum<?>) knowledgeReq.getField("type").get(k)).name()) ? 2 * amount : amount;
                }
                Object[] obtain = (Object[]) stage.getMethod("getObtain").invoke(s);
                Object[] craft = (Object[]) stage.getMethod("getCraft").invoke(s);
                cost += (obtain == null ? 0 : obtain.length) + (craft == null ? 0 : craft.length);
            }
            return cost;
        }

        int warp(Object e) throws ReflectiveOperationException {
            int warp = 0;
            for (Object s : stages(e)) warp += (Integer) stage.getMethod("getWarp").invoke(s);
            return warp;
        }

        List<String> texts(Object e) throws ReflectiveOperationException {
            List<String> out = new ArrayList<>();
            for (Object s : stages(e)) {
                String t = text((String) stage.getMethod("getText").invoke(s), entry);
                if (t != null && !t.isBlank()) out.add(t);
            }
            Object[] addenda = (Object[]) entry.getMethod("getAddenda").invoke(e);
            if (addenda != null) for (Object a : addenda) {
                String t = text((String) a.getClass().getMethod("getText").invoke(a), entry);
                if (t != null && !t.isBlank()) out.add(t);
            }
            if (out.isEmpty()) out.add(name(e));
            return out;
        }

        /** The icon as a 1.7.10 stack, or a texture path. */
        Object icon4(Object e) throws ReflectiveOperationException {
            Object[] icons = (Object[]) entry.getMethod("getIcons").invoke(e);
            if (icons == null || icons.length == 0) return null;
            Object i = icons[0];
            if (i instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
                var modern = org.kylepitcock.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
                return modern == null || modern.isEmpty() ? null : Convert.itemToLegacy(modern, LegacyVersion.V1_7_10);
            }
            return i == null ? null : i.toString();
        }

        /** The category's main aspects (by its formula), most first. */
        List<String> categoryAspects(String key, int max) throws ReflectiveOperationException {
            Object cat = categoryObject(key);
            List<String> out = new ArrayList<>();
            Object formula = cat == null ? null : category.getField("formula").get(cat);
            if (formula == null) return out;
            Object[] aspects = (Object[]) aspectList.getMethod("getAspects").invoke(formula);
            List<Object[]> ranked = new ArrayList<>();
            for (Object a : aspects) ranked.add(new Object[] {a, aspectList.getMethod("getAmount", aspect).invoke(formula, a)});
            ranked.sort((x, y) -> Integer.compare((Integer) y[1], (Integer) x[1]));
            for (Object[] r : ranked) {
                if (out.size() >= max) break;
                out.add((String) aspect.getMethod("getTag").invoke(r[0]));
            }
            return out;
        }

        int[] bounds(Object category) throws ReflectiveOperationException {
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            for (Object e : entries(category)) {
                if (mirrors.containsKey(key(e))) continue;
                min = Math.min(min, column(e));
                max = Math.max(max, column(e));
            }
            return new int[] {min, max};
        }

        void grow(Object cat) throws ReflectiveOperationException {
            int minC = Integer.MAX_VALUE, maxC = Integer.MIN_VALUE, minR = Integer.MAX_VALUE, maxR = Integer.MIN_VALUE;
            for (Object e : entries(cat)) {
                minC = Math.min(minC, column(e));
                maxC = Math.max(maxC, column(e));
                minR = Math.min(minR, row(e));
                maxR = Math.max(maxR, row(e));
            }
            if (maxC < minC) return;
            category.getField("minDisplayColumn").setInt(cat, Math.min(category.getField("minDisplayColumn").getInt(cat), minC));
            category.getField("maxDisplayColumn").setInt(cat, Math.max(category.getField("maxDisplayColumn").getInt(cat), maxC));
            category.getField("minDisplayRow").setInt(cat, Math.min(category.getField("minDisplayRow").getInt(cat), minR));
            category.getField("maxDisplayRow").setInt(cat, Math.max(category.getField("maxDisplayRow").getInt(cat), maxR));
        }

        /** A TC4 category TC6 lacks (an add-on's): TC4's icon and background, theory from TC4's aspects of its entries. */
        Object addCategory(String key, Tc4 a, List<Object> items) throws ReflectiveOperationException {
            Object list = a.categoryObject(key);
            String icon = "thaumcraft:textures/research/cat_basics.png", background = "thaumcraft:textures/gui/gui_research_back_1.jpg";
            if (list != null) {
                Object i = a.categoryList.getField("icon").get(list), bg = a.categoryList.getField("background").get(list);
                if (i != null) icon = i.toString();
                if (bg != null) background = bg.toString();
            }
            Object formula = aspectList.getConstructor().newInstance();
            Method add = aspectList.getMethod("add", aspect, int.class);
            for (Object item : items) {
                Object tags = a.item.getField("tags").get(item);
                if (tags == null) continue;
                for (Object t : (Object[]) a.aspectList.getMethod("getAspects").invoke(tags)) {
                    Object six = aspect.getMethod("getAspect", String.class).invoke(null, (String) a.aspect.getMethod("getTag").invoke(t));
                    if (six != null) add.invoke(formula, six, 1);
                }
            }
            Class<?> rl = legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class;
            Object made = categories.getMethod("registerCategory", String.class, String.class, aspectList, rl, rl).invoke(null, key, "FIRSTSTEPS",
                    formula, new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(icon),
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(background));
            String name = a.categoryName(key);
            translate("tc.research_category." + key, name != null ? name : key);
            return made;
        }

        /** A TC4 research as a TC6 entry, scaled: theory as large as TC4's complexity, observation from the size of its aspect list. */
        void addMirror(Object cat, String catKey, String knowledgeCat, Tc4 a, Object item, int dx) throws ReflectiveOperationException {
            String key = a.key(item);
            Object e = entry.getConstructor().newInstance();
            entry.getMethod("setKey", String.class).invoke(e, key);
            entry.getMethod("setCategory", String.class).invoke(e, catKey);
            String nameKey = "legacyconnector.tc4research." + key + ".title";
            translate(nameKey, text("tc.research_name." + key, a.item));
            entry.getMethod("setName", String.class).invoke(e, nameKey);
            List<String> parents = new ArrayList<>();
            String[] direct = (String[]) a.item.getField("parents").get(item);
            String[] hidden = (String[]) a.item.getField("parentsHidden").get(item);
            if (direct != null) parents.addAll(List.of(direct));
            if (hidden != null) for (String h : hidden) parents.add("~" + h);
            if (!parents.isEmpty()) entry.getMethod("setParents", String[].class).invoke(e, (Object) parents.toArray(new String[0]));
            entry.getMethod("setDisplayColumn", int.class).invoke(e, a.column(item) + dx);
            entry.getMethod("setDisplayRow", int.class).invoke(e, a.item.getField("displayRow").getInt(item));
            Object icon = a.item.getField("icon_item").get(item);
            Object icon6;
            if (icon instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack && stack.getItem() != null) {
                icon6 = Convert.itemToLegacy(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(stack), LegacyVersion.V1_12_2);
            } else {
                Object res = a.item.getField("icon_resource").get(item);
                icon6 = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(res != null ? res.toString() : "thaumcraft:textures/misc/r_aspects.png");
            }
            entry.getMethod("setIcons", Object[].class).invoke(e, (Object) new Object[] {icon6});
            List<Object> metas = new ArrayList<>();
            boolean auto = a.flag(item, "isAutoUnlock") || a.flag(item, "isStub");
            if (a.flag(item, "isRound")) metas.add(constant(meta, "ROUND"));
            if (a.flag(item, "isSpecial")) metas.add(constant(meta, "SPIKY"));
            if (a.flag(item, "isConcealed") || a.flag(item, "isHidden") || a.flag(item, "isLost")) metas.add(constant(meta, "HIDDEN"));
            if (auto) metas.add(constant(meta, "AUTOUNLOCK"));
            Object metaArray = Array.newInstance(meta, metas.size());
            for (int i = 0; i < metas.size(); i++) Array.set(metaArray, i, metas.get(i));
            entry.getMethod("setMeta", metaArray.getClass()).invoke(e, metaArray);
            // text: TC4's text pages, one TC6 page each
            List<String> texts = new ArrayList<>();
            Object[] pages = (Object[]) a.item.getMethod("getPages").invoke(item);
            if (pages != null) for (Object page : pages) {
                Object t = a.page.getField("text").get(page);
                String s = t instanceof String k ? text(k, a.item) : null;
                if (s != null && !s.isBlank()) texts.add(s);
            }
            if (texts.isEmpty()) texts.add(text("tc.research_text." + key, a.item) != null ? text("tc.research_text." + key, a.item) : key);
            String intro = "legacyconnector.tc4research." + key + ".stage.0";
            String body = "legacyconnector.tc4research." + key + ".stage.1";
            translate(intro, text("tc.research_text." + key, a.item) != null ? text("tc.research_text." + key, a.item) : texts.get(0));
            translate(body, String.join("<PAGE>", texts));
            List<Object> stages = new ArrayList<>();
            if (!auto) {
                Object first = stage.getConstructor().newInstance();
                stage.getMethod("setText", String.class).invoke(first, intro);
                int complexity = Math.max(1, Math.min(3, (Integer) a.item.getMethod("getComplexity").invoke(item)));
                int tagSize = 0;
                Object tags = a.item.getField("tags").get(item);
                if (tags != null) for (Object t : (Object[]) a.aspectList.getMethod("getAspects").invoke(tags)) {
                    tagSize += (Integer) a.aspectList.getMethod("getAmount", a.aspect).invoke(tags, t);
                }
                int observation = Math.max(1, Math.min(3, Math.round(tagSize / 5f)));
                Object knowCat = categoryObject(knowledgeCat);
                Object know = Array.newInstance(knowledgeReq, 2);
                Array.set(know, 0, knowledgeReq.getConstructor(knowType, category, int.class).newInstance(constant(knowType, "THEORY"), knowCat, complexity));
                Array.set(know, 1, knowledgeReq.getConstructor(knowType, category, int.class).newInstance(constant(knowType, "OBSERVATION"), knowCat, observation));
                stage.getMethod("setKnow", know.getClass()).invoke(first, know);
                stage.getMethod("setWarp", int.class).invoke(first, a.warp(key));
                stages.add(first);
            }
            Object last = stage.getConstructor().newInstance();
            stage.getMethod("setText", String.class).invoke(last, body);
            if (auto) stage.getMethod("setWarp", int.class).invoke(last, a.warp(key));
            stages.add(last);
            Object stageArray = Array.newInstance(stage, stages.size());
            for (int i = 0; i < stages.size(); i++) Array.set(stageArray, i, stages.get(i));
            entry.getMethod("setStages", stageArray.getClass()).invoke(e, stageArray);
            @SuppressWarnings("unchecked") Map<String, Object> research = (Map<String, Object>) category.getField("research").get(cat);
            research.put(key, e);
            mirrors.put(key, e);
        }

        Object knowledge(ServerPlayer p) throws ReflectiveOperationException {
            Object legacy = org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(p);
            for (Method m : caps.getMethods()) {
                if (m.getName().equals("getKnowledge") && m.getParameterCount() == 1) return m.invoke(null, legacy);
            }
            return null;
        }

        boolean complete(ServerPlayer p, String key) throws ReflectiveOperationException {
            Object k = knowledge(p);
            return k != null && (Boolean) playerKnowledge.getMethod("isResearchComplete", String.class).invoke(k, key);
        }

        @SuppressWarnings("unchecked")
        List<String> known(ServerPlayer p) throws ReflectiveOperationException {
            Object k = knowledge(p);
            List<String> out = new ArrayList<>();
            if (k == null) return out;
            for (String key : (java.util.Set<String>) playerKnowledge.getMethod("getResearchList").invoke(k)) {
                if ((Boolean) playerKnowledge.getMethod("isResearchComplete", String.class).invoke(k, key)) out.add(key);
            }
            return out;
        }

        /** Sets the research complete the way TC6 stores it, without TC6's progress code (no warp), and syncs the client. */
        void learn(ServerPlayer p, String key) throws ReflectiveOperationException {
            Object e = entry(key);
            Object k = knowledge(p);
            if (e == null || k == null || complete(p, key)) return;
            playerKnowledge.getMethod("addResearch", String.class).invoke(k, key);
            playerKnowledge.getMethod("setResearchStage", String.class, int.class).invoke(k, key, stages(e).length + 1);
            for (Method m : playerKnowledge.getMethods()) {
                if (m.getName().equals("sync") && m.getParameterCount() == 1) {
                    m.invoke(k, org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(p));
                    break;
                }
            }
        }
    }

    private static Object constant(Class<?> enumType, String name) {
        for (Object c : enumType.getEnumConstants()) if (((Enum<?>) c).name().equals(name)) return c;
        throw new IllegalArgumentException(enumType.getName() + "." + name);
    }
}
