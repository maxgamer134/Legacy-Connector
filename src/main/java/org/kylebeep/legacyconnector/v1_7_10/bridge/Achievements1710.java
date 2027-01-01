package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.stats.Achievement;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraftforge.common.AchievementPage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The achievements mods add (1.7.10 to 1.11.2 have no advancements), as generated data pack advancements: the modern advancements screen
 * shows them. Each achievement page is a tab (a generated root advancement named after the page); achievements of no page, and those hung
 * off vanilla achievements, go to a tab of their own. Parent chains are kept; the criterion is {@code impossible} and awarded from
 * {@code EntityPlayer.addStat} when the legacy code earns the achievement ({@link #award}), so the advancement and the legacy record agree. The
 * advancement shows the vanilla toast and chat announcement in place of the old "Achievement get!" box; the tab roots, unlocked on
 * joining, stay silent.
 *
 * <p>The generator and the player records work on {@link Entry} and stat ids, so the 1.12.2 shim's achievements (1.11.2 mods,
 * {@code Achievements1112}) share them: one advancement namespace, one record in the player's data.
 */
public final class Achievements1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Achievements1710");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String CRITERION = "unlocked";
    private static final ResourceLocation OTHER_ROOT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "achievements/legacy");
    /** The player's persistent data list of the stat ids of the achievements earned. */
    public static final String RECORD_TAG = "legacyconnector_achievements";

    private Achievements1710() {}

    /**
     * One mod achievement, version-neutral: its stat id, the translation keys of its title (null: the stat id is shown) and description, its
     * icon (resolved when the advancements are generated), whether it is a goal, the stat id of its parent (null when it starts its tab: no
     * parent, or a vanilla one) and the name of its page (null: the shared tab).
     */
    public record Entry(String statId, String titleKey, String descKey, Supplier<net.minecraft.world.item.ItemStack> icon, boolean special,
            String parentStatId, String page) {}

    /** The advancement of a mod achievement. */
    public static ResourceLocation idOf(Achievement a) {
        return idOf(a.statId);
    }

    public static ResourceLocation idOf(String statId) {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "achievements/" + Ids.normalizePath(statId));
    }

    /** The advancement that is the tab of an achievement page. */
    public static ResourceLocation pageRoot(String page) {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "achievements/page_" + Ids.normalizePath(page).replace('/', '_'));
    }

    static Set<Achievement> vanilla() {
        Set<Achievement> out = new HashSet<>();
        for (var f : AchievementList.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != Achievement.class) continue;
            try {
                out.add((Achievement) f.get(null));
            } catch (IllegalAccessException e) {
                // not readable: treated as a mod achievement
            }
        }
        return out;
    }

    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Set<Achievement> vanilla = vanilla();
        List<Achievement> mods = AchievementList.achievementList.stream().filter(a -> !vanilla.contains(a)).toList();
        if (mods.isEmpty()) return;
        Map<Achievement, AchievementPage> pageOf = new HashMap<>();
        for (AchievementPage page : AchievementPage.getAchievementPages()) {
            for (Achievement a : achievementsOf(page)) pageOf.putIfAbsent(a, page);
        }
        List<Entry> entries = new ArrayList<>();
        for (Achievement a : mods) {
            AchievementPage page = pageOf.get(a);
            String parent = a.parentAchievement == null || vanilla.contains(a.parentAchievement) ? null : a.parentAchievement.statId;
            String key = a.getStatName() instanceof ChatComponentTranslation t ? t.getKey() : null;
            entries.add(new Entry(a.statId, key, a.mcc$descriptionKey(), () -> iconOf(a), a.getSpecial(), parent, page == null ? null : page.getName()));
        }
        write(entries, out, "1.7.10");
    }

    /**
     * The page's achievements. A page whose own list needs a player (it shows the unlocked ones only) was asked by the achievement screen in 1.7.10, never
     * before a world: then what it was made with counts, and the other pages stay.
     */
    static List<Achievement> achievementsOf(AchievementPage page) {
        try {
            List<Achievement> own = page.getAchievements();
            return own == null ? List.of() : new ArrayList<>(own);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Achievement page {} does not list its achievements yet: {}", page.getName(), e.toString());
            return page.mcc$registered();
        }
    }

    private static net.minecraft.world.item.ItemStack iconOf(Achievement a) {
        var legacy = a.theItemStack;
        return legacy == null || legacy.getItem() == null ? net.minecraft.world.item.ItemStack.EMPTY
                : ItemBridge.toModern(legacy.getItem(), 1, legacy.getItemDamage());
    }

    /** Writes the advancements of the entries, and the root of each tab they start, into the generated data pack. */
    public static void write(List<Entry> mods, Map<String, Supplier<byte[]>> out, String label) {
        if (mods.isEmpty()) return;
        Map<ResourceLocation, Entry> roots = new LinkedHashMap<>();
        Map<ResourceLocation, String> rootPages = new HashMap<>();
        for (Entry a : mods) {
            ResourceLocation root = a.page() == null ? OTHER_ROOT : pageRoot(a.page());
            roots.putIfAbsent(root, a);
            if (a.page() != null) rootPages.put(root, a.page());
            JsonObject json = advancement(a, a.parentStatId() == null ? root : idOf(a.parentStatId()));
            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
            ResourceLocation id = idOf(a.statId());
            out.put("data/" + id.getNamespace() + "/advancement/" + id.getPath() + ".json", () -> bytes);
        }
        for (var e : roots.entrySet()) {
            ResourceLocation root = e.getKey();
            String page = rootPages.get(root);
            JsonObject json = new JsonObject();
            JsonObject display = display(e.getValue(), false);
            display.addProperty("title", page == null ? "Legacy achievements" : page);
            display.addProperty("description", page == null ? "Achievements of legacy mods" : "Achievements of " + page);
            display.addProperty("background", "minecraft:textures/gui/advancements/backgrounds/stone.png");
            json.add("display", display);
            JsonObject criteria = new JsonObject();
            JsonObject auto = new JsonObject();
            auto.addProperty("trigger", "minecraft:tick");
            criteria.add("auto", auto);
            json.add("criteria", criteria);
            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
            out.put("data/" + root.getNamespace() + "/advancement/" + root.getPath() + ".json", () -> bytes);
        }
        LOG.info("{} achievements: {} advancement(s) in {} tab(s) generated", label, mods.size(), roots.size());
    }

    private static JsonObject display(Entry a, boolean announce) {
        net.minecraft.world.item.ItemStack stack;
        try {
            stack = a.icon().get();
        } catch (RuntimeException e) {
            stack = null;
        }
        String icon = stack == null || stack.isEmpty() ? "minecraft:barrier" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        JsonObject iconJson = new JsonObject();
        iconJson.addProperty("id", icon);
        JsonObject d = new JsonObject();
        d.add("icon", iconJson);
        d.addProperty("frame", a.special() ? "goal" : "task");
        d.addProperty("show_toast", announce);
        d.addProperty("announce_to_chat", announce);
        return d;
    }

    private static JsonObject advancement(Entry a, ResourceLocation parent) {
        // earning it pops the game's advancement toast and chat line, as the old versions showed their achievement banner (the tab roots stay quiet)
        JsonObject display = display(a, true);
        JsonObject title = new JsonObject();
        if (a.titleKey() != null) title.addProperty("translate", a.titleKey());
        else title.addProperty("text", a.statId());
        JsonObject desc = new JsonObject();
        desc.addProperty("translate", a.descKey());
        display.add("title", title);
        display.add("description", desc);
        JsonObject json = new JsonObject();
        json.addProperty("parent", parent.toString());
        json.add("display", display);
        JsonObject criteria = new JsonObject();
        JsonObject c = new JsonObject();
        c.addProperty("trigger", "minecraft:impossible");
        criteria.add(CRITERION, c);
        json.add("criteria", criteria);
        JsonArray req = new JsonArray();
        JsonArray group = new JsonArray();
        group.add(CRITERION);
        req.add(group);
        json.add("requirements", req);
        return json;
    }

    /**
     * Whether a vanilla 1.7.10 achievement counts as earned. The game no longer awards them, so a mod achievement below one (IC2's start
     * under "Getting Wood" and "Acquire Hardware") could never be earned: the modern advancement for the same step decides, and a step
     * without one counts as done. Null for a mod's own achievement.
     */
    private static final Map<ResourceLocation, Achievement> FOR_ADVANCEMENT = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A 1.7.10 achievement standing for an advancement of another version's mod, where that mod's code hands an advancement id to a 1.7.10
     * API that takes an achievement (1.12.2 Botania's relic lexicon entries over 1.7.10 Botania's): unregistered, unlocked when the player
     * has the advancement, its icon the advancement's own (from the mod's {@code assets/<ns>/advancements/<path>.json}). One per id.
     */
    public static Achievement ofAdvancement(ResourceLocation id) {
        if (id == null) return null;
        return FOR_ADVANCEMENT.computeIfAbsent(id, k -> {
            Achievement a = new Achievement("advancement." + k.getNamespace() + "." + k.getPath().replace('/', '.'),
                    k.getNamespace() + "." + k.getPath().replace('/', '.'), 0, 0, advancementIcon(k), null);
            a.mcc$advancement = k;
            return a;
        });
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack advancementIcon(ResourceLocation id) {
        net.minecraft.world.item.ItemStack modern = net.minecraft.world.item.ItemStack.EMPTY;
        try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open("assets/" + id.getNamespace() + "/advancements/" + id.getPath() + ".json",
                Thread.currentThread().getContextClassLoader())) {
            if (in != null) {
                var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                var icon = json.getAsJsonObject("display").getAsJsonObject("icon");
                String item = icon.get("item").getAsString().toLowerCase(java.util.Locale.ROOT);
                int data = icon.has("data") ? icon.get("data").getAsInt() : 0;
                int colon = item.indexOf(':');
                String ns = colon < 0 ? "minecraft" : org.kylebeep.legacyconnector.core.Ids.modernModId(item.substring(0, colon));
                String path = colon < 0 ? item : item.substring(colon + 1);
                // a subtype of a newer version's item is its own modern item (mod:name_1)
                var key = ResourceLocation.tryBuild(ns, data > 0 ? path + "_" + data : path);
                if (key != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key)) {
                    modern = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(key));
                } else if ((key = ResourceLocation.tryBuild(ns, path)) != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key)) {
                    modern = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(key));
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            // no icon: the book stands in
        }
        if (modern.isEmpty()) modern = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK);
        return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern);
    }

    /**
     * Whether the player has the advancement {@code id}: on the server its progress; on a client without the player's server, the progress the
     * server sent. An advancement the game does not know (a pack removed it) locks nothing.
     */
    public static boolean advancementDone(ResourceLocation id, ServerPlayer sp) {
        if (sp != null) {
            var holder = sp.getServer().getAdvancements().get(id);
            return holder == null || sp.getAdvancements().getOrStartProgress(holder).isDone();
        }
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && ClientAdvancementProgress.done(id);
    }

    /** The client's copy of the player's advancement progress. */
    private static final class ClientAdvancementProgress {
        @SuppressWarnings("unchecked")
        static boolean done(ResourceLocation id) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection == null) return false;
            var advancements = connection.getAdvancements();
            var holder = advancements.get(id);
            // not sent yet (no tree): locked; unknown to a game that sent its tree (a pack removed it): locks nothing
            if (holder == null) return !advancements.getTree().nodes().isEmpty();
            try {
                var f = net.minecraft.client.multiplayer.ClientAdvancements.class.getDeclaredField("progress");
                f.setAccessible(true);
                var progress = ((Map<net.minecraft.advancements.AdvancementHolder, net.minecraft.advancements.AdvancementProgress>) f.get(advancements)).get(holder);
                return progress != null && progress.isDone();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
    }

    public static Boolean vanillaUnlocked(ServerPlayer sp, Achievement a) {
        if (!vanilla().contains(a)) return null;
        return vanillaUnlocked(sp, a.statId);
    }

    /** {@link #vanillaUnlocked(ServerPlayer, Achievement)} by the stat id of a vanilla achievement (the ids did not change up to 1.11.2). */
    public static boolean vanillaUnlocked(ServerPlayer sp, String statId) {
        // 1.7.10 gave "Getting an Upgrade" for any pickaxe better than wood; the modern advancement asks for a stone one, which a player
        // who got a better one another way never held (IC2's "Ore Miner" below it stayed locked)
        if (statId.equals("achievement.buildBetterPickaxe") && (done(sp, "story/iron_tools") || holdsBetterPickaxe(sp))) return true;
        String modern = modernStep(statId);
        return modern == null || done(sp, modern);
    }

    /** The modern advancement of the step a vanilla achievement stood for (by its stat id), or null when the game has none. */
    public static String modernStep(String statId) {
        return switch (statId) {
            case "achievement.buildWorkBench", "achievement.buildPickaxe" -> "story/root";
            case "achievement.buildFurnace" -> "story/mine_stone";
            case "achievement.buildBetterPickaxe" -> "story/upgrade_tools";
            case "achievement.acquireIron" -> "story/smelt_iron";
            case "achievement.diamonds" -> "story/mine_diamond";
            case "achievement.enchantments" -> "story/enchant_item";
            case "achievement.portal" -> "story/enter_the_nether";
            case "achievement.blazeRod" -> "nether/obtain_blaze_rod";
            case "achievement.potion" -> "nether/brew_potion";
            case "achievement.theEnd" -> "story/enter_the_end";
            case "achievement.theEnd2" -> "end/kill_dragon";
            case "achievement.killEnemy" -> "adventure/kill_a_mob";
            case "achievement.snipeSkeleton" -> "adventure/sniper_duel";
            case "achievement.exploreAllBiomes" -> "adventure/adventuring_time";
            case "achievement.ghast" -> "nether/return_to_sender";
            case "achievement.spawnWither" -> "nether/summon_wither";
            case "achievement.fullBeacon" -> "nether/create_full_beacon";
            default -> null;
        };
    }

    /** The vanilla achievements whose step is this advancement of the game. */
    static List<Achievement> vanillaOf(ResourceLocation advancement) {
        if (!advancement.getNamespace().equals("minecraft")) return List.of();
        return vanilla().stream().filter(a -> advancement.getPath().equals(modernStep(a.statId))).toList();
    }

    /**
     * Forge's AchievementEvent for the game's own achievements, which the game now earns as advancements. It comes when the step is done, so a handler
     * cannot withhold it. Achievements legacy code gives are announced by {@code EntityPlayer.addStat}.
     */
    private static void earned(net.minecraft.world.entity.player.Player player, ResourceLocation advancement) {
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (!bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AchievementEvent.class)) return;
        for (Achievement a : vanillaOf(advancement)) {
            if (recorded(player, a.statId)) continue; // legacy code gave it, and addStat asked the handlers then
            if (EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p) {
                bus.post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AchievementEvent(p, a));
            }
        }
    }

    private static boolean holdsBetterPickaxe(ServerPlayer sp) {
        return sp.getInventory().contains((net.minecraft.world.item.ItemStack s) ->
                s.getItem() instanceof net.minecraft.world.item.PickaxeItem && !s.is(net.minecraft.world.item.Items.WOODEN_PICKAXE));
    }

    private static boolean done(ServerPlayer sp, String modern) {
        var advancement = sp.getServer().getAdvancements().get(ResourceLocation.withDefaultNamespace(modern));
        // a pack that removed the vanilla advancement does not lock the mod's
        return advancement == null || sp.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /** Achievements recorded before the advancements existed (or earned with the advancement removed) are awarded when the player joins. */
    public static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer sp)) return;
            var list = records(sp.getPersistentData());
            // by stat id, whichever legacy version the achievement came from (an id without an advancement is skipped by award)
            for (var t : list) award(sp, t.getAsString());
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent e) ->
                earned(e.getEntity(), e.getAdvancement().id()));
    }

    /** The sub-tag of a player's persistent data the game copies to the new player on respawn (ServerPlayer.restoreFrom). */
    public static final String PERSISTED_TAG = "PlayerPersisted";

    /**
     * The achievements a player earned, as stat ids, kept under {@link #PERSISTED_TAG}: legacy achievements are statistics and
     * survive death as they did in 1.7.10 to 1.12.2. Records written before 2026-12-21 sat at the top level of the persistent data,
     * which the game drops on respawn; they move under the persisted tag the first time they are read.
     */
    public static net.minecraft.nbt.ListTag records(net.minecraft.nbt.CompoundTag data) {
        var persisted = data.getCompound(PERSISTED_TAG);
        var list = persisted.getList(RECORD_TAG, 8);
        if (data.contains(RECORD_TAG, 9)) {
            for (var old : data.getList(RECORD_TAG, 8)) if (!list.contains(old)) list.add(old.copy());
            data.remove(RECORD_TAG);
        }
        persisted.put(RECORD_TAG, list);
        data.put(PERSISTED_TAG, persisted);
        return list;
    }

    /** Whether the persistent data records the achievement as earned. */
    public static boolean recorded(net.minecraft.nbt.CompoundTag data, String statId) {
        for (var tag : records(data)) if (tag.getAsString().equals(statId)) return true;
        return false;
    }

    /** Records the achievement as earned in the persistent data (once). */
    public static void record(net.minecraft.nbt.CompoundTag data, String statId) {
        if (!recorded(data, statId)) records(data).add(net.minecraft.nbt.StringTag.valueOf(statId));
    }

    /** Whether the player's data records the achievement as earned. */
    public static boolean recorded(net.minecraft.world.entity.player.Player player, String statId) {
        return player != null && recorded(player.getPersistentData(), statId);
    }

    /** Records the achievement as earned in the player's data. */
    public static void record(net.minecraft.world.entity.player.Player player, String statId) {
        record(player.getPersistentData(), statId);
    }

    /** Whether the achievement has an advancement the player has not completed (earned in legacy code before, or revoked since). */
    public static boolean recordedOnly(ServerPlayer sp, Achievement a) {
        return recordedOnly(sp, a.statId);
    }

    public static boolean recordedOnly(ServerPlayer sp, String statId) {
        try {
            var server = sp.getServer();
            if (server == null) return false;
            var holder = server.getAdvancements().get(idOf(statId));
            return holder != null && !sp.getAdvancements().getOrStartProgress(holder).isDone();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * The player earned the achievement in legacy code: the advancement of it is awarded too (its toast and chat line are the
     * announcement). False when the achievement has no advancement to award.
     */
    public static boolean award(ServerPlayer sp, Achievement a) {
        return award(sp, a.statId);
    }

    public static boolean award(ServerPlayer sp, String statId) {
        try {
            var server = sp.getServer();
            if (server == null) return false;
            var holder = server.getAdvancements().get(idOf(statId));
            if (holder == null) return false;
            sp.getAdvancements().award(holder, CRITERION);
            return true;
        } catch (RuntimeException e) {
            LOG.debug("Cannot award the advancement of {}: {}", statId, e.toString());
            return false;
        }
    }

    /**
     * Legacy code gave one of the game's own achievements (a mod's beacon with a full pyramid): the player gets the advancement of that step, which
     * announces it. False when no advancement was given. One that pays experience (Sniper Duel, Return to Sender, Adventuring Time) stays open: the
     * achievement paid none, and the player still earns the advancement, with its experience, in the game itself.
     */
    public static boolean awardStep(ServerPlayer sp, String statId) {
        String modern = modernStep(statId);
        var server = sp.getServer();
        var holder = modern == null || server == null ? null : server.getAdvancements().get(ResourceLocation.withDefaultNamespace(modern));
        if (holder == null || holder.value().rewards().experience() != 0) return false;
        for (String criterion : sp.getAdvancements().getOrStartProgress(holder).getRemainingCriteria()) sp.getAdvancements().award(holder, criterion);
        return true;
    }

    /** Whether an advancement is one generated from a legacy achievement (not a tab root). */
    public static boolean isAchievement(ResourceLocation id) {
        return id.getNamespace().equals("legacyconnector") && id.getPath().startsWith("achievements/") && !id.getPath().startsWith("achievements/page_")
                && !id.equals(OTHER_ROOT);
    }

    /** 1.7.10's toast title (achievement.get), for the toast of such an advancement. */
    public static net.minecraft.network.chat.Component toastTitle() {
        return net.minecraft.network.chat.Component.translatableWithFallback("legacyconnector.achievement.get", "Achievement get!");
    }

    /** 1.7.10's chat line (chat.type.achievement); the fallback text reaches clients without the layer's language file. */
    public static net.minecraft.network.chat.MutableComponent announcement(net.minecraft.advancements.AdvancementHolder holder, ServerPlayer player) {
        return net.minecraft.network.chat.Component.translatableWithFallback("legacyconnector.chat.achievement", "%s has just earned the achievement %s",
                player.getDisplayName(), net.minecraft.advancements.Advancement.name(holder));
    }

    /** Whether the achievement is one of vanilla's (modern advancements of the game itself stand for those). */
    public static boolean isVanilla(Achievement a) {
        return vanilla().contains(a);
    }
}
