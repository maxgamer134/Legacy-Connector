package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Item tints of old mods. 1.21.1 draws with a tint's alpha, which up to 1.20.1 was ignored and mostly 0, so the game gets an opaque one; a mod that asks
 * {@code ItemColors} gets what the handler said.
 */
public final class ClientItemTints1201 {
    private ClientItemTints1201() {}

    /** What the game asks for a handler of an old mod. */
    private record Opaque(ItemColor handler) implements ItemColor {
        @Override
        public int getColor(ItemStack stack, int tint) {
            return handler.getColor(stack, tint) | 0xFF000000;
        }
    }

    /** A null handler stays null: both versions store it and answer "no tint" (-1) for the item. */
    static ItemColor opaque(ItemColor handler) {
        return handler == null || handler instanceof Opaque ? handler : new Opaque(handler);
    }

    private static ItemColor asWritten(ItemColor handler) {
        return handler instanceof Opaque o ? o.handler : handler;
    }

    /** 1.20.1 {@code ItemColors.getColor(stack, tint)}. */
    public static int getColor(ItemColors colors, ItemStack stack, int tint) {
        // a class of a mod may answer itself
        if (colors.getClass() == ItemColors.class && ClientCompat.itemColors(colors).get(stack.getItem()) instanceof Opaque o) return o.handler.getColor(stack, tint);
        return ClientVanillaTints1201.item(stack, colors.getColor(stack, tint));
    }

    /** The game's handlers by item as a mod sees and changes them: its own as it wrote them. */
    static Map<Item, ItemColor> asWritten(Map<Item, ItemColor> real) {
        return new AbstractMap<>() {
            @Override
            public ItemColor get(Object key) {
                return asWritten(real.get(key));
            }

            @Override
            public boolean containsKey(Object key) {
                return real.containsKey(key);
            }

            @Override
            public ItemColor put(Item key, ItemColor value) {
                return asWritten(real.put(key, opaque(value)));
            }

            @Override
            public ItemColor remove(Object key) {
                return asWritten(real.remove(key));
            }

            @Override
            public int size() {
                return real.size();
            }

            @Override
            public void clear() {
                real.clear();
            }

            @Override
            public Set<Entry<Item, ItemColor>> entrySet() {
                return new AbstractSet<>() {
                    @Override
                    public Iterator<Entry<Item, ItemColor>> iterator() {
                        Iterator<Entry<Item, ItemColor>> it = real.entrySet().iterator();
                        return new Iterator<>() {
                            @Override
                            public boolean hasNext() {
                                return it.hasNext();
                            }

                            @Override
                            public Entry<Item, ItemColor> next() {
                                Entry<Item, ItemColor> e = it.next();
                                return new SimpleEntry<>(e.getKey(), asWritten(e.getValue())) {
                                    @Override
                                    public ItemColor setValue(ItemColor value) {
                                        e.setValue(opaque(value));
                                        return super.setValue(value);
                                    }
                                };
                            }

                            @Override
                            public void remove() {
                                it.remove();
                            }
                        };
                    }

                    @Override
                    public int size() {
                        return real.size();
                    }
                };
            }
        };
    }
}
