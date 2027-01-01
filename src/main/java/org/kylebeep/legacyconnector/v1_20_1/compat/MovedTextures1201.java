package org.kylebeep.legacyconnector.v1_20_1.compat;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;

/**
 * Textures a library's 1.21.1 build keeps under another name than its 1.20.1 build did. An add-on that draws from the library's sheet names the old file,
 * which is gone, and got the missing texture; the old name now shows the new file. Only sheets whose parts the add-ons read lie at the same places in
 * both files belong here. A pack or a hosted 1.20.1 build that still has the old file wins.
 */
public final class MovedTextures1201 {
    /**
     * Curios 5.14.1 to 9.6.1: the show/hide knobs (75,0 and 83,0; 8x8) and the first slot column (0,0 to 27,157) are the same pixels. The scroll bar panel,
     * the cosmetic column and the old open buttons right of them are not in the new sheet.
     */
    static final Map<ResourceLocation, ResourceLocation> MOVED = Map.of(
            ResourceLocation.fromNamespaceAndPath("curios", "textures/gui/inventory.png"),
            ResourceLocation.fromNamespaceAndPath("curios", "textures/gui/curios/inventory.png"));

    private MovedTextures1201() {}

    /** Called for every texture lookup of a mod's texture: one map lookup for any other location. */
    public static void ensure(ResourceLocation location) {
        ResourceLocation now = MOVED.get(location);
        if (now != null) ComposedSheets.ensure(location, () -> read(location));
    }

    /** The file to show under {@code asked}: its own while there is one, else the moved one; null when there is neither. */
    static ResourceLocation source(ResourceLocation asked, Predicate<ResourceLocation> exists) {
        if (exists.test(asked)) return asked;
        ResourceLocation now = MOVED.get(asked);
        return now != null && exists.test(now) ? now : null;
    }

    private static NativeImage read(ResourceLocation asked) throws IOException {
        var resources = Minecraft.getInstance().getResourceManager();
        ResourceLocation from = source(asked, name -> resources.getResource(name).isPresent());
        Optional<Resource> file = from == null ? Optional.empty() : resources.getResource(from);
        if (file.isEmpty()) return null;
        try (InputStream in = file.get().open()) {
            return NativeImage.read(in);
        }
    }
}
