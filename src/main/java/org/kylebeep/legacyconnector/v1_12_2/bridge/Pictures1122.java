package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.EnumArt;
import legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.pack.AddedPictures;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;

/** What mods added to {@code EntityPainting.EnumArt} and {@code BannerPattern}, as the game's data and pictures. */
public final class Pictures1122 {
    private Pictures1122() {}

    static List<AddedPictures.Art> paintings() {
        List<AddedPictures.Art> out = new ArrayList<>();
        for (EnumArt art : EnumArt.values()) {
            if (art.mcc$added()) out.add(new AddedPictures.Art(art.mcc$variant(), art.title, art.sizeX, art.sizeY, art.offsetX, art.offsetY));
        }
        return out;
    }

    static List<AddedPictures.Pattern> patterns() {
        List<AddedPictures.Pattern> out = new ArrayList<>();
        for (BannerPattern pattern : BannerPattern.values()) {
            if (pattern.mcc$added()) out.add(new AddedPictures.Pattern(pattern.mcc$id(), pattern.getFileName()));
        }
        return out;
    }

    public static void data(Map<String, Supplier<byte[]>> out) {
        AddedPictures.paintingData(paintings(), out);
        AddedPictures.patternData(patterns(), out);
    }

    public static void assets(Map<String, Supplier<byte[]>> out) {
        AddedPictures.paintingAssets("1122", paintings(), () -> org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityTextures.paintingsFor("1.12.2"), out);
        AddedPictures.patternAssets("1122", patterns(), path -> org.kylebeep.legacyconnector.core.client.LegacyGuiIcons.texture(path), Pictures1122::english, out);
    }

    private static String english(String key) {
        String text = GeneratedTranslations.get("en_us", key);
        if (text != null) return text;
        for (var mod : LegacyMods.all()) {
            if (!mod.version.equals("1.12.2") || mod.container == null) continue;
            var file = mod.sourceFile();
            text = file == null ? null : GeneratedTranslations.english(file).get(key);
            if (text != null) return text;
        }
        return null;
    }
}
