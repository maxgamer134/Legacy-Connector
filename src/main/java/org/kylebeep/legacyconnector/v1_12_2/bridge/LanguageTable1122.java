package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * {@code LanguageMap.languageList} as 1.12's mods find it by reflection: every key the game and the mods have a text for, not only what was put
 * in by code. Mods walk through its entries and change the texts in place (BuildCraft's names for December: for each key that has a
 * {@code buildcraft.christmas.<key>} the entry gets that text). The game's own texts stay where they are and are read through, in the player's
 * language; a changed one is kept here and answers first. Taking a key out forgets only what was put in here.
 */
public final class LanguageTable1122 extends AbstractMap<String, String> {
    private final Map<String, String> own = new ConcurrentHashMap<>();
    private final UnaryOperator<String> game;
    private final Supplier<Set<String>> gameKeys;

    /** @param game the game's text of a key, or null; @param gameKeys the keys it has now */
    public LanguageTable1122(UnaryOperator<String> game, Supplier<Set<String>> gameKeys) {
        this.game = game;
        this.gameKeys = gameKeys;
    }

    /** What code put in for a key, or null. */
    public String own(String key) {
        return key == null ? null : own.get(key);
    }

    @Override
    public String get(Object key) {
        if (!(key instanceof String k)) return null;
        String text = own.get(k);
        return text != null ? text : game.apply(k);
    }

    @Override
    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    @Override
    public String put(String key, String text) {
        String old = get(key);
        own.put(key, text);
        return old;
    }

    @Override
    public String remove(Object key) {
        return key instanceof String k ? own.remove(k) : null;
    }

    @Override
    public void clear() {
        own.clear();
    }

    /** The keys as they are now: a change while somebody walks through them does not disturb him, as the texts are read when asked for. */
    private Set<String> keys() {
        Set<String> keys = new LinkedHashSet<>(gameKeys.get());
        keys.addAll(own.keySet());
        return keys;
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<String, String>> iterator() {
                Iterator<String> keys = keys().iterator();
                return new Iterator<>() {
                    private String last;

                    @Override
                    public boolean hasNext() {
                        return keys.hasNext();
                    }

                    @Override
                    public Entry<String, String> next() {
                        return new Text(last = keys.next());
                    }

                    @Override
                    public void remove() {
                        if (last == null) throw new IllegalStateException();
                        LanguageTable1122.this.remove(last);
                        last = null;
                    }
                };
            }

            @Override
            public int size() {
                return keys().size();
            }
        };
    }

    /** One entry: its text is read when asked for, and a new one goes into the table. */
    private final class Text implements Entry<String, String> {
        private final String key;

        Text(String key) {
            this.key = key;
        }

        @Override
        public String getKey() {
            return key;
        }

        @Override
        public String getValue() {
            return get(key);
        }

        @Override
        public String setValue(String text) {
            return put(key, text);
        }

        @Override
        public int hashCode() {
            String text = getValue();
            return key.hashCode() ^ (text == null ? 0 : text.hashCode());
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry<?, ?> e && key.equals(e.getKey()) && java.util.Objects.equals(getValue(), e.getValue());
        }

        @Override
        public String toString() {
            return key + "=" + getValue();
        }
    }
}
