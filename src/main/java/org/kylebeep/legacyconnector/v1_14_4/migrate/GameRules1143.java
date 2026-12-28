package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Game rules by name, as they were until 1.14.3 (also 1.13.2): {@code getBoolean("doMobSpawning")}, {@code setOrCreateGameRule(name, text, server)} and a static
 * {@code TreeMap} of definitions a mod put its own rule into. 1.14.4 gave every rule a key.
 */
public final class GameRules1143 {
    private static final Map<String, GameRules.Key<?>> RULES = new ConcurrentHashMap<>();
    /** Values a mod gave a name no rule has, for one world's rules. 1.13 kept such a rule with the world; here it lives as long as the rules object. */
    private static final Map<GameRules, Map<String, String>> TEXT = Collections.synchronizedMap(new WeakHashMap<>());

    private GameRules1143() {}

    /** The rule of this name, or null. */
    private static GameRules.Key<?> key(String name) {
        GameRules.Key<?> key = RULES.get(name);
        if (key != null) return key;
        GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
            @Override
            public <T extends GameRules.Value<T>> void visit(GameRules.Key<T> rule, GameRules.Type<T> type) {
                RULES.put(rule.getId(), rule);
            }
        });
        return RULES.get(name);
    }

    /** {@code getRule(name)}: the rule's value, or null when no rule has the name. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static GameRules.Value<?> value(GameRules rules, String name) {
        GameRules.Key key = key(name);
        return key == null ? null : rules.getRule(key);
    }

    /** {@code getBoolean(name)}: an unknown rule and one of another kind answer false. */
    public static boolean gameRule(GameRules rules, String name) {
        GameRules.Value<?> value = value(rules, name);
        return value != null ? flag(value) : Boolean.parseBoolean(text(rules, name));
    }

    /** {@code getInt(name)}: an unknown rule answers 0. */
    public static int number(GameRules rules, String name) {
        GameRules.Value<?> value = value(rules, name);
        return value != null ? value.getCommandResult() : parse(text(rules, name));
    }

    /** {@code setOrCreateGameRule(name, text, server)}. */
    public static void set(GameRules rules, String name, String text, MinecraftServer server) {
        GameRules.Value<?> value = value(rules, name);
        if (value instanceof GameRules.BooleanValue flag) flag.set(Boolean.parseBoolean(text), server);
        else if (value instanceof GameRules.IntegerValue number) number.set(parse(text), server);
        else TEXT.computeIfAbsent(rules, r -> new ConcurrentHashMap<>()).put(name, text);
    }

    /** {@code value.getBoolean()}. */
    public static boolean flag(GameRules.Value<?> value) {
        return value instanceof GameRules.BooleanValue flag && flag.get();
    }

    private static String text(GameRules rules, String name) {
        Map<String, String> own = TEXT.get(rules);
        return own == null ? null : own.get(name);
    }

    private static int parse(String text) {
        try {
            return text == null ? 0 : Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** {@code GameRules.getDefinitions()}: a definition put into it becomes a rule of the worlds loaded from then on. */
    public static TreeMap<String, Definition> definitions() {
        return new Definitions();
    }

    private static final class Definitions extends TreeMap<String, Definition> {
        Definitions() {
            GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
                @Override
                public <T extends GameRules.Value<T>> void visit(GameRules.Key<T> rule, GameRules.Type<T> type) {
                    GameRules.Value<?> value = type.createRule();
                    Definitions.super.put(rule.getId(), new Definition(value.serialize(),
                            value instanceof GameRules.BooleanValue ? ValueType.BOOLEAN_VALUE : ValueType.NUMERICAL_VALUE));
                }
            });
        }

        @Override
        public Definition put(String name, Definition definition) {
            Definition before = super.put(name, definition);
            if (before == null) RULES.put(name, definition.register(name));
            return before;
        }

        @Override
        public Definition putIfAbsent(String name, Definition definition) {
            Definition before = get(name);
            return before != null ? before : put(name, definition);
        }

        @Override
        public void putAll(Map<? extends String, ? extends Definition> all) {
            all.forEach(this::put);
        }
    }

    /** {@code GameRules.ValueDefinition}: a rule's default as text, its kind and what a change calls. */
    public static class Definition {
        private final String text;
        private final ValueType type;
        private final BiConsumer<MinecraftServer, GameRules.Value<?>> changed;

        public Definition(String text, ValueType type) {
            this(text, type, (server, value) -> {});
        }

        public Definition(String text, ValueType type, BiConsumer<MinecraftServer, GameRules.Value<?>> changed) {
            this.text = text;
            this.type = type;
            this.changed = changed;
        }

        /** {@code getType()}. */
        public ValueType kind() {
            return type;
        }

        /** Text rules ({@code ANY_VALUE}) have no kind in the game any more: a number when the default is one, else a flag. */
        private GameRules.Key<?> register(String name) {
            boolean number = type == ValueType.NUMERICAL_VALUE || type == ValueType.ANY_VALUE && text != null && text.trim().matches("-?\\d+");
            return number ? GameRules.register(name, GameRules.Category.MISC, GameRules.IntegerValue.create(parse(text), changed::accept))
                    : GameRules.register(name, GameRules.Category.MISC, GameRules.BooleanValue.create(Boolean.parseBoolean(text), changed::accept));
        }
    }

    /** {@code GameRules.ValueType}. */
    public enum ValueType { ANY_VALUE, BOOLEAN_VALUE, NUMERICAL_VALUE }
}
