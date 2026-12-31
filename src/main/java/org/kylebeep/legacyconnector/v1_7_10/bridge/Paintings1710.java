package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting.EnumArt;
import org.kylebeep.legacyconnector.core.pack.AddedPictures;

/** The paintings mods added to {@code EntityPainting.EnumArt}, as the game's data and pictures. */
public final class Paintings1710 {
    private Paintings1710() {}

    static List<AddedPictures.Art> added() {
        List<AddedPictures.Art> out = new ArrayList<>();
        for (EnumArt art : EnumArt.values()) {
            if (art.mcc$added()) out.add(new AddedPictures.Art(art.mcc$id(), art.title, art.sizeX, art.sizeY, art.offsetX, art.offsetY));
        }
        return out;
    }

    public static void data(Map<String, Supplier<byte[]>> out) {
        AddedPictures.paintingData(added(), out);
    }

    public static void assets(Map<String, Supplier<byte[]>> out) {
        AddedPictures.paintingAssets("1710", added(), () -> org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityTextures.paintingsFor("1.7.10"), out);
    }
}
