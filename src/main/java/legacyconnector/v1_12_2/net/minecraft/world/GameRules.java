package legacyconnector.v1_12_2.net.minecraft.world;

import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/**
 * 1.12.2 game rules, every one a {@link Value} under its name, as 1.12.2 kept them: the vanilla rules' values (same names in both versions) read and set
 * the modern level's rules; rules mods add are kept as the strings 1.12 stored. A GameRules made by a mod itself (no level behind it) keeps everything as
 * strings. A mod that puts a Value of its own under a name decides that rule from then on, for everything that asks the legacy rules.
 */
public class GameRules {
    private static volatile Map<String, net.minecraft.world.level.GameRules.Key<?>> MODERN_KEYS;

    private final net.minecraft.world.level.GameRules modern;
    private final net.minecraft.server.MinecraftServer server;
    private final TreeMap<String, Value> rules = new TreeMap<>();
    /** What the level's rule was when a mod's own value was last asked: a change by command reaches that value too. */
    private final Map<String, Map.Entry<Value, String>> seen = new java.util.HashMap<>();

    public GameRules() {
        this(null, null);
        for (String[] r : new String[][] {{"doFireTick", "true"}, {"mobGriefing", "true"}, {"keepInventory", "false"}, {"doMobSpawning", "true"},
                {"doMobLoot", "true"}, {"doTileDrops", "true"}, {"doEntityDrops", "true"}, {"commandBlockOutput", "true"},
                {"naturalRegeneration", "true"}, {"doDaylightCycle", "true"}, {"logAdminCommands", "true"}, {"showDeathMessages", "true"},
                {"randomTickSpeed", "3"}, {"sendCommandFeedback", "true"}, {"reducedDebugInfo", "false"}, {"spectatorsGenerateChunks", "true"},
                {"spawnRadius", "10"}, {"disableElytraMovementCheck", "false"}, {"maxEntityCramming", "24"}, {"doWeatherCycle", "true"},
                {"doLimitedCrafting", "false"}, {"maxCommandChainLength", "65536"}, {"announceAdvancements", "true"}, {"gameLoopFunction", "-"}}) {
            addGameRule(r[0], r[1], r[1].equals("-") ? ValueType.FUNCTION : r[1].equals("true") || r[1].equals("false") ? ValueType.BOOLEAN_VALUE : ValueType.NUMERICAL_VALUE);
        }
    }

    private GameRules(net.minecraft.world.level.GameRules modern, net.minecraft.server.MinecraftServer server) {
        this.modern = modern;
        this.server = server;
        if (modern != null) modernKeys().forEach((name, key) -> {
            var rule = modern.getRule(key);
            if (rule != null) rules.put(name, new Live(key, rule));
        });
        // rules of mods that were saved with the world: their type is not saved, addGameRule gives it again
        if (server != null) org.kylebeep.legacyconnector.core.WorldNotes.rules().forEach((name, value) -> {
            if (modernRule(name) == null) rules.put(name, new Value(value, ValueType.ANY_VALUE));
        });
    }

    private void mcc$save(String key, String value) {
        if (server != null) org.kylebeep.legacyconnector.core.WorldNotes.rule(key, value);
    }

    private static final Map<net.minecraft.world.level.GameRules, GameRules> VIEWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** One view per modern rule set, so rules mods add stay with it. */
    public static GameRules mcc$of(net.minecraft.world.level.GameRules modern, net.minecraft.server.MinecraftServer server) {
        if (modern == null) return new GameRules();
        return org.kylebeep.legacyconnector.core.LevelReleases.view(VIEWS, modern, m -> new GameRules(m, server));
    }

    static {
        // perf.releaseUnloadedLevels: a view holds its server
        org.kylebeep.legacyconnector.core.LevelReleases.onServerStopped(s -> org.kylebeep.legacyconnector.core.LevelReleases.release(VIEWS, s.getGameRules()));
    }

    private static Map<String, net.minecraft.world.level.GameRules.Key<?>> modernKeys() {
        Map<String, net.minecraft.world.level.GameRules.Key<?>> keys = MODERN_KEYS;
        if (keys != null) return keys;
        Map<String, net.minecraft.world.level.GameRules.Key<?>> found = new java.util.HashMap<>();
        net.minecraft.world.level.GameRules.visitGameRuleTypes(new net.minecraft.world.level.GameRules.GameRuleTypeVisitor() {
            @Override
            public <T extends net.minecraft.world.level.GameRules.Value<T>> void visit(net.minecraft.world.level.GameRules.Key<T> key,
                    net.minecraft.world.level.GameRules.Type<T> type) {
                found.put(key.getId(), key);
            }
        });
        found.put("doTileDrops", net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
        MODERN_KEYS = keys = found;
        return keys;
    }

    private net.minecraft.world.level.GameRules.Value<?> modernRule(String name) {
        if (modern == null) return null;
        var key = modernKeys().get(name);
        return key == null ? null : modern.getRule(key);
    }

    /**
     * The value under a name, or null. One a mod put there is first told what the level's rule has become since it was last asked: the game's own
     * {@code /gamerule} does not go through {@link #setOrCreateGameRule}.
     */
    private Value mcc$value(String name) {
        synchronized (rules) {
            Value v = rules.get(name);
            if (v == null || v instanceof Live) return v;
            var rule = modernRule(name);
            if (rule == null) return v;
            String now = rule.serialize();
            var before = seen.get(name);
            if (before == null || before.getKey() != v || !before.getValue().equals(now)) {
                seen.put(name, Map.entry(v, now));
                if (before != null && before.getKey() == v) v.setValue(now);
            }
            return v;
        }
    }

    private void mcc$setModern(net.minecraft.world.level.GameRules.Value<?> rule, String value) {
        if (rule instanceof net.minecraft.world.level.GameRules.BooleanValue b) {
            b.set(Boolean.parseBoolean(value), server);
        } else if (rule instanceof net.minecraft.world.level.GameRules.IntegerValue i) {
            try {
                i.set(Integer.parseInt(value.trim()), server);
            } catch (NumberFormatException e) {
                // 1.12 kept the old number for an unparsable one
            }
        }
    }

    public void addGameRule(String key, String value, ValueType type) {
        if (modernRule(key) != null) return;
        synchronized (rules) {
            rules.put(key, new Value(value, type));
        }
        mcc$save(key, value);
    }

    public void setOrCreateGameRule(String key, String value) {
        var rule = modernRule(key);
        synchronized (rules) {
            Value v = mcc$value(key);
            if (v == null) {
                if (rule != null) mcc$setModern(rule, value);
                else rules.put(key, new Value(value, ValueType.ANY_VALUE));
            } else {
                if (rule != null && !(v instanceof Live)) mcc$setModern(rule, value); // the game follows the rule a mod's value stands for
                v.setValue(value);
                if (rule != null && !(v instanceof Live)) seen.put(key, Map.entry(v, rule.serialize()));
            }
        }
        if (rule == null) mcc$save(key, value);
    }

    public String getString(String name) {
        Value v = mcc$value(name);
        return v == null ? "" : v.getString();
    }

    public boolean getBoolean(String name) {
        Value v = mcc$value(name);
        return v != null && v.getBoolean();
    }

    public int getInt(String name) {
        Value v = mcc$value(name);
        return v == null ? 0 : v.getInt();
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        for (String name : getRules()) tag.setString(name, getString(name));
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        for (String key : tag.getKeySet()) setOrCreateGameRule(key, tag.getString(key));
    }

    public String[] getRules() {
        synchronized (rules) {
            return rules.keySet().toArray(new String[0]);
        }
    }

    public boolean hasRule(String name) {
        synchronized (rules) {
            return rules.containsKey(name);
        }
    }

    public boolean areSameType(String key, ValueType type) {
        Value v = mcc$value(key);
        return v != null && (v.getType() == type || type == ValueType.ANY_VALUE);
    }

    /** One rule's value. 1.12.2 had it package-private; mods made it public with their access transformers, or reached it by reflection. */
    public static class Value {
        private String valueString;
        private boolean valueBoolean;
        private int valueInteger;
        private double valueDouble;
        private final ValueType type;

        public Value(String value, ValueType type) {
            this.type = type;
            setValue(value);
        }

        public void setValue(String value) {
            this.valueString = value;
            this.valueBoolean = Boolean.parseBoolean(value);
            this.valueInteger = this.valueBoolean ? 1 : 0;
            try {
                this.valueInteger = Integer.parseInt(value);
            } catch (NumberFormatException e) {
                // not a number
            }
            try {
                this.valueDouble = Double.parseDouble(value);
            } catch (NumberFormatException e) {
                // not a number
            }
        }

        public String getString() {
            return valueString;
        }

        public boolean getBoolean() {
            return valueBoolean;
        }

        public int getInt() {
            return valueInteger;
        }

        public ValueType getType() {
            return type;
        }
    }

    /** A vanilla rule nobody replaced: reads and writes the level's. */
    private final class Live extends Value {
        private final net.minecraft.world.level.GameRules.Key<?> key;

        Live(net.minecraft.world.level.GameRules.Key<?> key, net.minecraft.world.level.GameRules.Value<?> rule) {
            super(rule.serialize(), rule instanceof net.minecraft.world.level.GameRules.BooleanValue ? ValueType.BOOLEAN_VALUE : ValueType.NUMERICAL_VALUE);
            this.key = key;
        }

        @Override
        public void setValue(String value) {
            super.setValue(value);
            if (key != null) mcc$setModern(rule(), value); // null while the constructor runs
        }

        private net.minecraft.world.level.GameRules.Value<?> rule() {
            return modern.getRule(key);
        }

        @Override
        public String getString() {
            return rule().serialize();
        }

        @Override
        public boolean getBoolean() {
            return rule() instanceof net.minecraft.world.level.GameRules.BooleanValue b && b.get();
        }

        @Override
        public int getInt() {
            var rule = rule();
            if (rule instanceof net.minecraft.world.level.GameRules.IntegerValue i) return i.get();
            return rule instanceof net.minecraft.world.level.GameRules.BooleanValue b && b.get() ? 1 : 0;
        }
    }

    public enum ValueType {
        ANY_VALUE,
        BOOLEAN_VALUE,
        NUMERICAL_VALUE,
        FUNCTION
    }
}
