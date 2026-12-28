package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.datafixers.util.Either;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;

/**
 * 1.14's {@code BlockModel.textureMap}: texture names as strings, a reference with a leading {@code #}. 1.15 keeps a material or a reference; this is the
 * model's own map seen with the old values, so what a mod puts into it is in the model.
 */
final class TextureNames1144 extends AbstractMap<String, String> {
    final Map<String, Either<SpriteId, String>> map;

    TextureNames1144(Map<String, Either<SpriteId, String>> map) {
        this.map = map;
    }

    static String name(Either<SpriteId, String> value) {
        return value == null ? null : value.map(material -> material.texture().toString(), reference -> "#" + reference);
    }

    static Either<SpriteId, String> value(String name) {
        if (name == null) return null;
        return name.startsWith("#") ? Either.right(name.substring(1)) : Either.left(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Identifier.parse(name)));
    }

    @Override
    public String get(Object key) {
        return name(map.get(key));
    }

    @Override
    public boolean containsKey(Object key) {
        return map.containsKey(key);
    }

    @Override
    public String put(String key, String name) {
        return name(map.put(key, value(name)));
    }

    @Override
    public String remove(Object key) {
        return name(map.remove(key));
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<String, String>> iterator() {
                var entries = map.entrySet().iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return entries.hasNext();
                    }

                    @Override
                    public Entry<String, String> next() {
                        var entry = entries.next();
                        return new SimpleEntry<>(entry.getKey(), name(entry.getValue())) {
                            @Override
                            public String setValue(String name) {
                                entry.setValue(value(name));
                                return super.setValue(name);
                            }
                        };
                    }

                    @Override
                    public void remove() {
                        entries.remove();
                    }
                };
            }

            @Override
            public int size() {
                return map.size();
            }
        };
    }
}
