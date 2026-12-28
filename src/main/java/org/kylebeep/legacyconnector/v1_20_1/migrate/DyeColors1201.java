package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;

/**
 * The dye colour tables that were {@code float[]} red, green and blue fractions up to 1.20.4 and are packed ARGB ints in 1.21.1:
 * {@code DyeColor.textureDiffuseColors} (now {@code textureDiffuseColor}), {@code Sheep.COLORARRAY_BY_COLOR} (now {@code COLOR_BY_DYE}) and
 * {@code Sheep.createSheepColor}. Mods recolour them at resource reload (writing the field, putting into the map), so a copy would drop the
 * writes: a read answers the current 1.21.1 colour as fractions, and a write stores the fractions into 1.21.1's int, where vanilla's renderers and
 * dye recipes read it. Writing a new array into an element of an array a read returned is not carried back (a read makes a new array).
 */
public final class DyeColors1201 {
    private DyeColors1201() {}

    private static volatile Field diffuse;
    private static volatile Map<DyeColor, Integer> sheepColors;
    private static volatile Method sheepColor;
    private static final SheepColorView SHEEP_VIEW = new SheepColorView();

    static float[] fractions(int argb) {
        return new float[] {(argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F};
    }

    static int packed(float[] rgb) {
        if (rgb == null || rgb.length < 3) throw new IllegalArgumentException("a colour needs red, green and blue");
        return 0xFF000000 | channel(rgb[0]) << 16 | channel(rgb[1]) << 8 | channel(rgb[2]);
    }

    private static int channel(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255.0F)));
    }

    /** {@code dye.textureDiffuseColors} (read). */
    public static float[] textureDiffuseColors(DyeColor dye) {
        return fractions(dye.getTextureDiffuseColor());
    }

    /** {@code dye.textureDiffuseColors = rgb}: 1.21.1's {@code textureDiffuseColor} takes the colour. */
    public static void setTextureDiffuseColors(DyeColor dye, float[] rgb) {
        try {
            Field f = diffuse;
            if (f == null) {
                f = DyeColor.class.getDeclaredField("textureDiffuseColor");
                f.setAccessible(true);
                diffuse = f;
            }
            f.setInt(dye, packed(rgb));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("DyeColor.textureDiffuseColor cannot be written", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<DyeColor, Integer> sheepColorMap() {
        Map<DyeColor, Integer> m = sheepColors;
        if (m == null) {
            try {
                Field f = Sheep.class.getDeclaredField("COLOR_BY_DYE");
                f.setAccessible(true);
                m = (Map<DyeColor, Integer>) f.get(null);
                sheepColors = m;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Sheep.COLOR_BY_DYE cannot be read", e);
            }
        }
        return m;
    }

    /** {@code Sheep.COLORARRAY_BY_COLOR} (read): a live view of 1.21.1's wool colours; {@code put} recolours the wool. */
    public static Map<DyeColor, float[]> sheepColorArrays() {
        return SHEEP_VIEW;
    }

    /**
     * {@code Sheep.COLORARRAY_BY_COLOR = map}: 1.21.1's wool colour table stays (vanilla reads it), and takes the new map's colours. A mod that sets a
     * fresh, empty map and then fills it (through a read of the field, which is the live view) ends with the colours it put.
     */
    public static void setSheepColorArrays(Map<DyeColor, float[]> map) {
        if (map != null && map != SHEEP_VIEW) map.forEach(SHEEP_VIEW::put);
    }

    /** {@code Sheep.createSheepColor(dye)}: the wool colour 1.21.1 derives from the dye's current colour, as fractions. */
    public static float[] createSheepColor(DyeColor dye) {
        try {
            Method m = sheepColor;
            if (m == null) {
                m = Sheep.class.getDeclaredMethod("createSheepColor", DyeColor.class);
                m.setAccessible(true);
                sheepColor = m;
            }
            return fractions((Integer) m.invoke(null, dye));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Sheep.createSheepColor cannot be called", e);
        }
    }

    private static final class SheepColorView extends AbstractMap<DyeColor, float[]> {
        @Override
        public float[] get(Object key) {
            Integer c = sheepColorMap().get(key);
            return c == null ? null : fractions(c);
        }

        @Override
        public boolean containsKey(Object key) {
            return sheepColorMap().containsKey(key);
        }

        @Override
        public float[] put(DyeColor key, float[] value) {
            Integer old = sheepColorMap().put(key, packed(value));
            return old == null ? null : fractions(old);
        }

        @Override
        public int size() {
            return sheepColorMap().size();
        }

        @Override
        public Set<Entry<DyeColor, float[]>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<DyeColor, float[]>> iterator() {
                    Iterator<Entry<DyeColor, Integer>> it = sheepColorMap().entrySet().iterator();
                    return new Iterator<>() {
                        @Override
                        public boolean hasNext() {
                            return it.hasNext();
                        }

                        @Override
                        public Entry<DyeColor, float[]> next() {
                            Entry<DyeColor, Integer> e = it.next();
                            return new SimpleEntry<>(e.getKey(), fractions(e.getValue())) {
                                @Override
                                public float[] setValue(float[] value) {
                                    e.setValue(packed(value));
                                    return super.setValue(value);
                                }
                            };
                        }
                    };
                }

                @Override
                public int size() {
                    return sheepColorMap().size();
                }
            };
        }
    }
}
