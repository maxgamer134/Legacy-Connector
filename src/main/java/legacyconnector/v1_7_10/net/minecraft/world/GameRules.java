package legacyconnector.v1_7_10.net.minecraft.world;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.gamerules.GameRules.BooleanValue;
import net.minecraft.world.level.gamerules.GameRules.IntegerValue;
import net.minecraft.world.level.gamerules.GameRules.Key;
import net.minecraft.world.level.Level;

/**
 * 1.7.10 game rules: string-keyed values. Rules vanilla still has ({@code doDaylightCycle}, {@code keepInventory},
 * ...) read and write the level's real rules; rules mods create ({@code addGameRule}) live in one table per server, shared by
 * every dimension as 1.7.10's were (secondary dimensions read the overworld's rules), and saved with the world (WorldNotes).
 * <p>
 * The modern {@code /gamerule} only knows registered rules, so a player cannot reach a mod's own rule. A mod's rule named after a
 * vanilla one ({@code <prefix>_doWeatherCycle}, {@code <prefix>doMobSpawning}: mods copied rules 1.7.10 lacked) therefore also answers
 * false while that vanilla rule is off: {@code /gamerule doWeatherCycle false} stops a mod's own weather cycle too.
 */
public class GameRules {
    private static final Map<String, Key<BooleanValue>> BOOLEANS = new ConcurrentHashMap<>();
    private static final Map<String, Key<IntegerValue>> INTEGERS = new ConcurrentHashMap<>();
    private static final Map<Level, GameRules> BY_LEVEL = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static {
        net.minecraft.world.level.gamerules.GameRules.visitGameRuleTypes(new net.minecraft.world.level.gamerules.GameRules.GameRuleTypeVisitor() {
            @Override
            public void visitBoolean(Key<BooleanValue> key, net.minecraft.world.level.gamerules.GameRules.Type<BooleanValue> type) {
                BOOLEANS.put(key.getId(), key);
            }

            @Override
            public void visitInteger(Key<IntegerValue> key, net.minecraft.world.level.gamerules.GameRules.Type<IntegerValue> type) {
                INTEGERS.put(key.getId(), key);
            }
        });
    }

    /** Mods' own rules per server; one table for every dimension of it. */
    private static final Map<Object, Map<String, String>> CUSTOM_BY_SERVER = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private final Level level;
    private final Map<String, String> custom;
    /**
     * The rules by name, as 1.7.10 kept them. A mod that puts a {@link Value} of its own under a name decides that rule from then on, for everything that asks
     * the legacy rules (one lets nothing grief near its protector block); the others read the level's.
     */
    private final TreeMap theGameRules = new TreeMap();
    /** What the level's rule was when a mod's value was last asked: a change by command reaches the mod's value too. */
    private final Map<String, Map.Entry<Value, String>> seen = new ConcurrentHashMap<>();

    public GameRules() {
        this(null);
    }

    private GameRules(Level level) {
        this.level = level;
        Object server = level == null ? null : level.getServer();
        this.custom = server == null ? java.util.Collections.synchronizedMap(new TreeMap<>())
                : CUSTOM_BY_SERVER.computeIfAbsent(server, s -> java.util.Collections.synchronizedMap(mcc$saved()));
        Map<String, String> before = server == null ? Map.of() : new TreeMap<>(custom);
        if (level == null) {
            // the rules of no world answer 1.7.10's defaults
            for (String on : new String[] {"doFireTick", "mobGriefing", "doMobSpawning", "doMobLoot", "doTileDrops", "commandBlockOutput", "naturalRegeneration",
                    "doDaylightCycle"}) custom.put(on, "true");
            custom.put("keepInventory", "false");
        }
        // 1.7.10 coremods added their own rules at the end of the constructor
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.gameRulesCreated(this);
        before.forEach(this::addGameRule); // what the world has comes after the constructor's defaults
        for (String name : getRules()) if (!theGameRules.containsKey(name)) theGameRules.put(name, new Live(name));
    }

    private static Map<String, String> mcc$saved() {
        Map<String, String> saved = new TreeMap<>(org.kylebeep.legacyconnector.core.WorldNotes.rules());
        saved.keySet().removeIf(name -> BOOLEANS.containsKey(name) || INTEGERS.containsKey(name));
        return saved;
    }

    /** The rules of a level (one instance per level so mod-created rules persist across calls). */
    public static GameRules mcc$of(Level level) {
        if (level == null) return new GameRules(null);
        return org.kylebeep.legacyconnector.core.LevelReleases.view(BY_LEVEL, level, GameRules::new);
    }

    static {
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level instanceof Level l) org.kylebeep.legacyconnector.core.LevelReleases.release(BY_LEVEL, l);
        });
    }

    /** The value a mod put under a name, or null. */
    private Value mcc$own(String name) {
        if (name == null || !(theGameRules.get(name) instanceof Value own) || own instanceof Live) return null;
        String now = mcc$string(name);
        var before = seen.get(name);
        if (before != null && before.getKey() == own && !before.getValue().equals(now)) own.setValue(now);
        if (before == null || before.getKey() != own || !before.getValue().equals(now)) seen.put(name, Map.entry(own, now));
        return own;
    }

    /** One rule's value. */
    public static class Value {
        private String valueString;
        private boolean valueBoolean;
        private int valueInteger;
        private double valueDouble;

        public Value(String value) {
            setValue(value);
        }

        public void setValue(String value) {
            this.valueString = value;
            this.valueBoolean = Boolean.parseBoolean(value);
            try {
                this.valueInteger = Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
                // as the original
            }
            try {
                this.valueDouble = Double.parseDouble(value);
            } catch (NumberFormatException ignored) {
                // as the original
            }
        }

        public String getGameRuleStringValue() {
            return valueString;
        }

        public boolean getGameRuleBooleanValue() {
            return valueBoolean;
        }
    }

    /** A rule nobody replaced: reads and writes the level's. */
    private final class Live extends Value {
        private final String name;

        Live(String name) {
            super("");
            this.name = name;
        }

        @Override
        public void setValue(String value) {
            if (name != null) mcc$set(name, value); // null while the constructor runs
        }

        @Override
        public String getGameRuleStringValue() {
            return mcc$string(name);
        }

        @Override
        public boolean getGameRuleBooleanValue() {
            return mcc$boolean(name);
        }
    }

    public void addGameRule(String name, String value) {
        theGameRules.put(name, new Live(name));
        custom.put(name, value);
        if (level != null && level.getServer() != null) org.kylebeep.legacyconnector.core.WorldNotes.rule(name, value);
    }

    public void setOrCreateGameRule(String name, String value) {
        Value own = mcc$own(name);
        mcc$set(name, value);
        if (own == null) return;
        theGameRules.put(name, own);
        own.setValue(value);
        seen.put(name, Map.entry(own, mcc$string(name)));
    }

    private void mcc$set(String name, String value) {
        Key<BooleanValue> b = BOOLEANS.get(name);
        Key<IntegerValue> i = INTEGERS.get(name);
        if (level != null && level.getServer() != null && b != null) {
            org.kylebeep.legacyconnector.core.OldRules.of(level).getRule(b).set(Boolean.parseBoolean(value), level.getServer());
        } else if (level != null && level.getServer() != null && i != null) {
            try {
                org.kylebeep.legacyconnector.core.OldRules.of(level).getRule(i).set(Integer.parseInt(value.trim()), level.getServer());
            } catch (NumberFormatException ignored) {
                // as vanilla: an unparsable value leaves the rule alone
            }
        } else {
            addGameRule(name, value);
        }
    }

    public String getGameRuleStringValue(String name) {
        Value own = mcc$own(name);
        return own == null ? mcc$string(name) : own.getGameRuleStringValue();
    }

    private String mcc$string(String name) {
        Key<BooleanValue> b = BOOLEANS.get(name);
        Key<IntegerValue> i = INTEGERS.get(name);
        if (level != null && b != null) return Boolean.toString(org.kylebeep.legacyconnector.core.OldRules.of(level).get(b));
        if (level != null && i != null) return Integer.toString(org.kylebeep.legacyconnector.core.OldRules.of(level).get(i));
        String v = custom.get(name);
        return v == null ? "" : v;
    }

    public boolean getGameRuleBooleanValue(String name) {
        Value own = mcc$own(name);
        return own == null ? mcc$boolean(name) : own.getGameRuleBooleanValue();
    }

    private boolean mcc$boolean(String name) {
        Key<BooleanValue> b = BOOLEANS.get(name);
        if (level != null && b != null) return org.kylebeep.legacyconnector.core.OldRules.of(level).get(b);
        if (!Boolean.parseBoolean(custom.get(name))) return false;
        Key<BooleanValue> vanilla = mcc$namesake(name);
        return level == null || vanilla == null || org.kylebeep.legacyconnector.core.OldRules.of(level).get(vanilla);
    }

    /** The vanilla boolean rule a mod's rule is named after (its name ends with the vanilla name, case ignored), or null. */
    private static Key<BooleanValue> mcc$namesake(String name) {
        if (name == null) return null;
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        for (var e : BOOLEANS.entrySet()) {
            String id = e.getKey().toLowerCase(java.util.Locale.ROOT);
            if (lower.length() > id.length() && lower.endsWith(id)) return e.getValue();
        }
        return null;
    }

    /** Applies the rules saved as strings in a compound (a mod's own save of the rules, or an old level.dat's {@code GameRules}). */
    public void readGameRulesFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (tag == null) return;
        for (String name : tag.getKeySet()) setOrCreateGameRule(name, tag.getString(name));
    }

    /** Every rule and its value, as the strings 1.7.10 saved them. */
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound writeGameRulesToNBT() {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        for (String name : getRules()) tag.setString(name, getGameRuleStringValue(name));
        return tag;
    }

    public boolean hasRule(String name) {
        return level != null && (BOOLEANS.containsKey(name) || INTEGERS.containsKey(name)) || custom.containsKey(name) || theGameRules.containsKey(name);
    }

    public String[] getRules() {
        java.util.Set<String> names = new java.util.TreeSet<>(custom.keySet());
        if (level != null) { // the rules of no world are 1.7.10's and what a mod adds
            names.addAll(BOOLEANS.keySet());
            names.addAll(INTEGERS.keySet());
        }
        return names.toArray(String[]::new);
    }
}
