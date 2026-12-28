package legacyconnector.v1_12_2.net.minecraft.stats;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;

/**
 * 1.12.2's statistics of a player. A view of a modern stats counter ({@link #mcc$of}, the client player's) reads and writes the modern
 * values of the statistics that became modern ones; other statistics (mods' own) are kept with the player on the server, and with the
 * modern counter on the client, which the server's values reach through {@link org.kylebeep.legacyconnector.v1_12_2.entity.ModStats1122}.
 */
public class StatisticsManager {
    private final Map<StatBase, Integer> mcc$values = new ConcurrentHashMap<>();
    private final net.minecraft.stats.StatsCounter mcc$modern;
    /** The player whose statistics these are, when known (1.11.2's achievement checks read the player's record). */
    private net.minecraft.world.entity.player.Player mcc$owner;
    /** Phantom field: every counted statistic with its value ({@link #mcc$get$statsData}). */
    @Deprecated
    protected Map<StatBase, legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable> statsData;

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
        return org.kylebeep.legacyconnector.v1_11_2.bridge.Achievements1112.unlocked(mcc$owner, achievement);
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
            mcc$store(statIn, value);
        }
    }

    private static final String MCC_TAG = "legacyconnector_mod_stats";

    /**
     * A statistic a mod made has no modern counterpart. Every {@code getStatFile()} call returns a fresh view, so the count is kept on the
     * player (its persistent data, which NeoForge saves and copies over a death), not in the view: otherwise a mod's own statistics never
     * add up (IC2 Classic's advancements read them back through {@code readStat}).
     */
    /** The player's record of mod statistics, under "PlayerPersisted" (kept through death, as in 1.12). */
    private static net.minecraft.nbt.CompoundTag mcc$tag(net.minecraft.world.entity.player.Player player, boolean create) {
        var data = player.getPersistentData();
        if (!create && !data.contains("PlayerPersisted")) return new net.minecraft.nbt.CompoundTag();
        var persisted = data.getCompoundOrEmpty("PlayerPersisted");
        var tag = persisted.getCompoundOrEmpty(MCC_TAG);
        if (create) {
            persisted.put(MCC_TAG, tag);
            data.put("PlayerPersisted", persisted);
        }
        return tag;
    }

    /** Adds to a mod's own statistic of a player ({@code EntityPlayer.addStat}); false when the player cannot hold one. */
    public static boolean mcc$add(net.minecraft.world.entity.player.Player player, StatBase stat, int amount) {
        if (player == null || stat == null) return false;
        try {
            var tag = mcc$tag(player, true);
            tag.putInt(stat.statId, tag.getIntOr(stat.statId, 0) + amount);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Every statistic mods made that is counted for the player, by id. */
    public static Map<String, Integer> mcc$recorded(net.minecraft.world.entity.player.Player player) {
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        var tag = mcc$tag(player, false);
        for (String id : tag.keySet()) out.put(id, tag.getIntOr(id, 0));
        return out;
    }

    /** Sets a mod's own statistic of a player back to nothing ({@code EntityPlayer.takeStat}). */
    public static void mcc$reset(net.minecraft.world.entity.player.Player player, StatBase stat) {
        if (player == null || stat == null || !mcc$tag(player, false).contains(stat.statId)) return;
        mcc$tag(player, true).putInt(stat.statId, 0);
    }

    private void mcc$store(StatBase stat, int value) {
        if (mcc$owner != null) {
            try {
                mcc$tag(mcc$owner, true).putInt(stat.statId, value);
                return;
            } catch (RuntimeException e) {
                // fall through to the view's own map
            }
        }
        if (mcc$modern != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModStats1122.of(mcc$modern).put(stat.statId, value);
        else mcc$values.put(stat, value);
    }

    private int mcc$load(StatBase stat) {
        if (mcc$owner != null) {
            try {
                var tag = mcc$tag(mcc$owner, false);
                if (tag.contains(stat.statId)) return tag.getIntOr(stat.statId, 0);
            } catch (RuntimeException e) {
                // fall through
            }
        }
        Integer v = mcc$modern != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModStats1122.of(mcc$modern).get(stat.statId) : mcc$values.get(stat);
        return v == null ? 0 : v;
    }

    /**
     * The statistics that have a value now, as the map 1.12.2 kept. It is made anew for each read (the counts live with the modern statistics and with the
     * player); putting a value into it, taking one out or setting the number of one changes the count.
     */
    public static Map<StatBase, legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable> mcc$get$statsData(StatisticsManager m) {
        var out = new StatsMap(m);
        for (StatBase stat : StatList.ALL_STATS) {
            int value = m.mcc$value(stat);
            if (value != 0) out.fill(stat, value);
        }
        m.mcc$values.forEach((stat, value) -> {
            if (value != 0) out.fill(stat, value);
        });
        return out;
    }

    public static void mcc$set$statsData(StatisticsManager m, Map<StatBase, legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable> data) {
        for (StatBase stat : mcc$get$statsData(m).keySet()) if (!data.containsKey(stat)) m.mcc$write(stat, 0);
        data.forEach((stat, value) -> m.mcc$write(stat, value.getIntegerValue()));
    }

    /** A count of {@link StatsMap}: a new number set in it is the player's. */
    private static final class Counted extends legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable {
        private final StatisticsManager owner;
        private final StatBase stat;

        Counted(StatisticsManager owner, StatBase stat, int value) {
            super.setIntegerValue(value);
            this.owner = owner;
            this.stat = stat;
        }

        @Override
        public void setIntegerValue(int value) {
            super.setIntegerValue(value);
            owner.mcc$write(stat, value);
        }
    }

    private static final class StatsMap extends ConcurrentHashMap<StatBase, legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable> {
        private final transient StatisticsManager owner;

        StatsMap(StatisticsManager owner) {
            this.owner = owner;
        }

        void fill(StatBase stat, int value) {
            super.put(stat, new Counted(owner, stat, value));
        }

        @Override
        public void putAll(Map<? extends StatBase, ? extends legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable> values) {
            values.forEach(this::put); // the map's own does not go through put
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable put(StatBase stat,
                legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable value) {
            owner.mcc$write(stat, value.getIntegerValue());
            return super.put(stat, value);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.TupleIntJsonSerializable remove(Object stat) {
            if (stat instanceof StatBase s && containsKey(s)) owner.mcc$write(s, 0);
            return super.remove(stat);
        }

        @Override
        public void clear() {
            for (StatBase stat : keySet()) owner.mcc$write(stat, 0);
            super.clear();
        }
    }

    private int mcc$value(StatBase stat) {
        var modern = mcc$modern == null ? null : stat.mcc$modern();
        return modern != null ? mcc$modern.getValue(modern) : mcc$load(stat);
    }

    private void mcc$write(StatBase stat, int value) {
        var modern = mcc$modern == null ? null : stat.mcc$modern();
        if (modern != null) mcc$modern.setValue(mcc$owner, modern, value);
        else mcc$store(stat, value);
    }

    /** 1.11.2: the progress value of a statistic (null when none was set), kept with the player ({@code StatProgress1112}). */
    @SuppressWarnings("unchecked")
    public <T extends legacyconnector.v1_12_2.net.minecraft.util.IJsonSerializable> T getProgress(StatBase stat) {
        return (T) org.kylebeep.legacyconnector.v1_11_2.bridge.StatProgress1112.get(mcc$owner, stat);
    }

    /** 1.11.2: sets the progress value of a statistic; the mod may change the value in place afterwards, as in 1.11.2. */
    public <T extends legacyconnector.v1_12_2.net.minecraft.util.IJsonSerializable> T setProgress(StatBase stat, T progress) {
        org.kylebeep.legacyconnector.v1_11_2.bridge.StatProgress1112.set(mcc$owner, stat, progress);
        return progress;
    }

    public int readStat(StatBase stat) {
        if (stat == null) return 0;
        var modern = mcc$modern == null ? null : stat.mcc$modern();
        if (modern != null) return mcc$modern.getValue(modern);
        return mcc$load(stat);
    }
}
