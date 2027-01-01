package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.forestry.api.core.IIconProvider;
import legacyconnector.v1_7_10.forestry.api.core.ITextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.resources.ResourceLocation;

/** Forestry 4's texture manager: numbers for the overlays fruit lays over leaves, which mods add their own to. Those of Forestry itself are Forestry CE's sprites. */
public final class TreeTextures implements ITextureManager {
    /** The numbers Forestry 4 gave its own, and then the free ones. */
    private static final Map<ResourceLocation, Short> NUMBERS = new HashMap<>();
    private static final List<ResourceLocation> SPRITES = new ArrayList<>();
    private static final short FIRST = 1000;

    static {
        for (String n : new String[] {"berries", "pomes", "nuts", "citrus", "plums"}) number(ResourceLocation.fromNamespaceAndPath("forestry", "block/leaves/fruits." + n));
    }

    private final List<IIconProvider> providers = new CopyOnWriteArrayList<>();

    static synchronized short number(ResourceLocation sprite) {
        if (sprite == null) return -1;
        return NUMBERS.computeIfAbsent(sprite, s -> {
            SPRITES.add(s);
            return (short) (FIRST + SPRITES.size() - 1);
        });
    }

    /** The pods' pictures had numbers of their own: cocoa, dates and papaya, three stages each. */
    private static final Map<String, Short> PODS = Map.of("cocoa", (short) 2000, "dates", (short) 2010, "papaya", (short) 2013);

    static short pod(String fruit) {
        return PODS.getOrDefault(fruit, (short) -1);
    }

    private static synchronized ResourceLocation sprite(short number) {
        for (var pod : PODS.entrySet())
            if (number >= pod.getValue() && number < pod.getValue() + 3) {
                int stage = number - pod.getValue();
                return pod.getKey().equals("cocoa") ? ResourceLocation.withDefaultNamespace("block/cocoa_stage" + stage)
                        : ResourceLocation.fromNamespaceAndPath("forestry", "block/pods/" + pod.getKey() + "." + stage);
            }
        return number >= FIRST && number < FIRST + SPRITES.size() ? SPRITES.get(number - FIRST) : null;
    }

    @Override public void registerIconProvider(IIconProvider provider) { if (provider != null) providers.add(provider); }

    /** A mod's own first: none has one of Forestry's numbers but to take its place. */
    @Override
    public IIcon getIcon(short number) {
        if (number < 0) return null;
        for (IIconProvider p : providers) {
            IIcon icon = p.getIcon(number);
            if (icon != null) return icon;
        }
        ResourceLocation own = sprite(number);
        return own == null ? null : TextureAtlasSprite.makeAtlasSprite(own.toString());
    }

    /** Pictures of Forestry's screens ({@code habitats/desert}, {@code errors/...}): Forestry CE has them in an atlas for its own screens, not among the items'. */
    @Override public IIcon getDefault(String name) { return null; }

    /** The sprite a legacy icon is, for Forestry CE's leaves. */
    static ResourceLocation sprite(IIcon icon) {
        return icon == null || icon.getIconName() == null ? null : ResourceLocation.tryParse(icon.getIconName());
    }
}
