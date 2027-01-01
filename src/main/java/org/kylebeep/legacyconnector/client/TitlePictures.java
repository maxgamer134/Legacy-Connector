package org.kylebeep.legacyconnector.client;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * The six pictures around the title screen, which up to 1.12.2 were an array in GuiMainMenu that mods wrote their own into. Such a mod only wanted
 * other pictures on the game's title screen, so the game's panorama shows them (PanoramaRenderer1201Mixin). The arrays tell of themselves when
 * their class is first used: before that no mod has written one.
 */
public final class TitlePictures {
    private static final List<Supplier<ResourceLocation[]>> SOURCES = new CopyOnWriteArrayList<>();
    private static ResourceLocation[] shown;
    private static CubeMap map;

    private TitlePictures() {}

    /** One version's array, in the names the game loads. */
    public static void from(Supplier<ResourceLocation[]> pictures) {
        SOURCES.add(pictures);
    }

    /** An old array in the game's names. */
    public static <T> ResourceLocation[] named(T[] pictures, java.util.function.Function<T, ResourceLocation> name) {
        ResourceLocation[] out = new ResourceLocation[6];
        for (int i = 0; pictures != null && i < 6 && i < pictures.length; i++) if (pictures[i] != null) out[i] = name.apply(pictures[i]);
        return out;
    }

    private static ResourceLocation own(int side) {
        return ResourceLocation.withDefaultNamespace("textures/gui/title/background/panorama_" + side + ".png");
    }

    /** The pictures a mod put there, the game's where it left one; null while all are the game's. */
    static ResourceLocation[] written() {
        for (var source : SOURCES) {
            ResourceLocation[] pictures = source.get();
            ResourceLocation[] all = new ResourceLocation[6];
            boolean changed = false;
            for (int side = 0; side < 6; side++) {
                all[side] = own(side);
                if (pictures[side] == null || pictures[side].equals(all[side])) continue;
                all[side] = pictures[side];
                changed = true;
            }
            if (changed) return all;
        }
        return null;
    }

    /** The game's panorama with a mod's pictures, or null (render thread). */
    public static CubeMap panorama() {
        ResourceLocation[] now = written();
        if (now == null) return null;
        if (map == null || !Arrays.equals(now, shown)) {
            CubeMap made = new CubeMap(ResourceLocation.withDefaultNamespace("textures/gui/title/background/panorama"));
            try {
                System.arraycopy(now, 0, (ResourceLocation[]) Declared.openField(CubeMap.class, "images").get(made), 0, 6);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null; // the game's own then
            }
            map = made;
            shown = now;
        }
        return map;
    }
}
