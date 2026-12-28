package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import net.minecraft.world.level.gamerules.GameRules;

/** Names a mod gave its own content that a later version of the game took for the same thing (mods that brought features of a coming version). */
public final class LaterNames1201 {
    private LaterNames1201() {
    }

    /**
     * {@code GameRules.register(name, category, type)}: the game refuses a second rule of a name, also one that only it itself added since ({@code doWardenSpawning}
     * of 1.19). Such a mod gets the game's rule: one rule under that name, as the player knew it, read by the mod and by the game. Its default value, and
     * a callback on change, are the game's then. A name another mod holds, or the game's with another kind of value, is refused as before.
     */
    @SuppressWarnings("unchecked")
    public static <T extends GameRules.Value<T>> GameRules.Key<T> gameRule(String name, GameRules.Category category, GameRules.Type<T> type) {
        GameRules.Key<?> own = gamesOwn(name);
        if (own != null) {
            Class<?>[] kind = new Class<?>[1];
            GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
                @Override
                public <V extends GameRules.Value<V>> void visit(GameRules.Key<V> key, GameRules.Type<V> of) {
                    if (key.equals(own)) kind[0] = of.createRule().getClass();
                }
            });
            if (type.createRule().getClass() == kind[0]) return (GameRules.Key<T>) own;
            // the game's message; its own register would put the mod's type in the place of the game's before refusing it
            throw new IllegalStateException("Duplicate game rule registration for " + name);
        }
        return GameRules.register(name, category, type);
    }

    /** The rule of that name among the constants of {@link GameRules}, or null. */
    private static GameRules.Key<?> gamesOwn(String name) {
        try {
            for (Field f : GameRules.class.getFields())
                if (f.getType() == GameRules.Key.class && f.get(null) instanceof GameRules.Key<?> key && key.getId().equals(name)) return key;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return null;
    }
}
