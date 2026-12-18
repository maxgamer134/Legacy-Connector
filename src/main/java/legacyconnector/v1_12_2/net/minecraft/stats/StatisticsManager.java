package legacyconnector.v1_12_2.net.minecraft.stats;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;

/**
 * 1.12.2's statistics of a player. A view of a modern stats counter ({@link #mcc$of}, the client player's) reads and writes the modern
 * values of the statistics that became modern ones; other statistics (mods' own) are counted here.
 */
public class StatisticsManager {
    private final Map<StatBase, Integer> mcc$values = new ConcurrentHashMap<>();
    private final net.minecraft.stats.StatsCounter mcc$modern;
    /** The player whose statistics these are, when known (1.11.2's achievement checks read the player's record). */
    private net.minecraft.world.entity.player.Player mcc$owner;

    public StatisticsManager() {
        this(null);
    }

    protected StatisticsManager(net.minecraft.stats.StatsCounter modern) {
        this.mcc$modern = modern;
    }

    public static StatisticsManager mcc$of(net.minecraft.stats.StatsCounter modern) {
        return modern == null ? null : new StatisticsManager(modern);
    }

    /** Ties the view to its player (for the 1.11.2 achievement methods). */
    public StatisticsManager mcc$owner(net.minecraft.world.entity.player.Player owner) {
        this.mcc$owner = owner;
        return this;
    }

    /** 1.11.2: whether the player earned the achievement (unknown on a client: false). */
    public boolean hasAchievementUnlocked(Achievement achievement) {
        return org.kylepitcock.legacyconnector.v1_11_2.bridge.Achievements1112.unlocked(mcc$owner, achievement);
    }

    /** 1.11.2: whether the achievement's parent is earned (an achievement without one always can be). */
    public boolean canUnlockAchievement(Achievement achievement) {
        return achievement != null && (achievement.parentAchievement == null || hasAchievementUnlocked(achievement.parentAchievement));
    }

    public void increaseStat(EntityPlayer player, StatBase stat, int amount) {
        if (stat == null) return;
        unlockAchievement(player, stat, readStat(stat) + amount);
    }

    public void unlockAchievement(EntityPlayer playerIn, StatBase statIn, int value) {
        if (statIn == null) return;
        if (statIn instanceof Achievement achievement) {
            // 1.11.2 recorded an achievement here; the player's record and advancement are the store now
            if (value > 0 && playerIn != null) playerIn.addStat(achievement);
            return;
        }
        var modern = mcc$modern == null ? null : statIn.mcc$modern();
        if (modern != null) {
            mcc$modern.setValue(playerIn == null ? null : playerIn.mcc$player(), modern, value);
        } else {
            mcc$values.put(statIn, value);
        }
    }

    public int readStat(StatBase stat) {
        if (stat == null) return 0;
        var modern = mcc$modern == null ? null : stat.mcc$modern();
        if (modern != null) return mcc$modern.getValue(modern);
        Integer v = mcc$values.get(stat);
        return v == null ? 0 : v;
    }
}
