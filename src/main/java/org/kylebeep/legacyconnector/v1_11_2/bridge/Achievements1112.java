package org.kylebeep.legacyconnector.v1_11_2.bridge;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.stats.Achievement;
import legacyconnector.v1_12_2.net.minecraft.stats.AchievementList;
import legacyconnector.v1_12_2.net.minecraftforge.common.AchievementPage;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AchievementEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710;

/**
 * The achievements 1.11.2 mods add (1.12 replaced achievements with advancements), as generated advancements: the same generator, tabs,
 * player record and announcement as 1.7.10's ({@link Achievements1710}), which the 1.11.2 achievement API on the 1.12.2 shim feeds.
 * Vanilla 1.11.2 achievements are not awarded by the game any more: the modern advancement of the same step stands for each (a mod
 * achievement below "Getting Wood" can be earned).
 */
public final class Achievements1112 {
    private Achievements1112() {}

    private static Set<Achievement> vanilla() {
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
        if (type != PackType.SERVER_DATA || !Achievement.mcc$used) return;
        Set<Achievement> vanilla = vanilla();
        Map<Achievement, AchievementPage> pageOf = new HashMap<>();
        for (AchievementPage page : AchievementPage.getAchievementPages()) {
            for (Achievement a : page.getAchievements()) pageOf.putIfAbsent(a, page);
        }
        List<Achievements1710.Entry> entries = new ArrayList<>();
        for (Achievement a : List.copyOf(AchievementList.ACHIEVEMENTS)) {
            if (vanilla.contains(a)) continue;
            AchievementPage page = pageOf.get(a);
            String parent = a.parentAchievement == null || vanilla.contains(a.parentAchievement) ? null : a.parentAchievement.statId;
            entries.add(new Achievements1710.Entry(a.statId, a.mcc$titleKey(), a.mcc$descriptionKey(), () -> iconOf(a), a.getSpecial(), parent,
                    page == null ? null : page.getName()));
        }
        Achievements1710.write(entries, out, "1.11.2");
    }

    /** The vanilla achievements whose step is this advancement of the game. */
    static List<Achievement> vanillaOf(ResourceLocation advancement) {
        if (!advancement.getNamespace().equals("minecraft")) return List.of();
        return vanilla().stream().filter(a -> advancement.getPath().equals(Achievements1710.modernStep(a.statId))).toList();
    }

    /**
     * Forge's AchievementEvent (1.8 to 1.11.2) for the game's own achievements, which the game now earns as advancements: posted when the step is done, so
     * a handler cannot withhold it. Achievements legacy code gives are announced by {@code EntityPlayer.addStat}.
     */
    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener((net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent e) -> {
            var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (!bus.mcc$hasListeners(AchievementEvent.class)) return;
            for (Achievement a : vanillaOf(e.getAdvancement().id())) {
                if (Achievements1710.recorded(e.getEntity(), a.statId)) continue; // legacy code gave it, and addStat asked the handlers then
                if (org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(e.getEntity())
                        instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p) bus.post(new AchievementEvent(p, a));
            }
        });
    }

    static net.minecraft.world.item.ItemStack iconOf(Achievement a) {
        var legacy = a.icon;
        if (legacy == null || legacy.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
        // a stack made in code has no modern stack behind it yet: it is translated here
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(legacy);
    }

    /** Whether the player earned the achievement: recorded in the player's data, or for a vanilla one, its modern advancement. */
    public static boolean unlocked(net.minecraft.world.entity.player.Player player, Achievement a) {
        if (a == null || player == null) return false;
        if (Achievements1710.recorded(player, a.statId)) return true;
        return player instanceof ServerPlayer sp && vanilla().contains(a) && Achievements1710.vanillaUnlocked(sp, a.statId);
    }

    /** 1.11.2's rule: an achievement can be earned once its parent is. */
    public static boolean canUnlock(net.minecraft.world.entity.player.Player player, Achievement a) {
        return a != null && (a.parentAchievement == null || unlocked(player, a.parentAchievement));
    }

    /**
     * The legacy code earned the achievement ({@code EntityPlayer.addStat}): recorded once, after its parent, and its advancement awarded
     * (the toast and chat line announce it). A mod achievement without an advancement keeps 1.11.2's chat line.
     */
    public static void earn(net.minecraft.world.entity.player.Player player, Achievement a) {
        if (!(player instanceof ServerPlayer sp) || !canUnlock(player, a)) return;
        if (Achievements1710.recorded(player, a.statId)) {
            // recorded but the advancement was revoked or never saved: awarding again is idempotent
            if (Achievements1710.recordedOnly(sp, a.statId)) Achievements1710.award(sp, a.statId);
            return;
        }
        Achievements1710.record(player, a.statId);
        if (!(vanilla().contains(a) ? Achievements1710.awardStep(sp, a.statId) : Achievements1710.award(sp, a.statId))) {
            sp.sendSystemMessage(net.minecraft.network.chat.Component.translatableWithFallback("legacyconnector.chat.achievement",
                    "%s has just earned the achievement %s", sp.getDisplayName(), net.minecraft.network.chat.Component.literal(a.getStatName().getUnformattedText())));
        }
    }
}
