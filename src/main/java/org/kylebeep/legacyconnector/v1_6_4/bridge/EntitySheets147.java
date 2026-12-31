package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

/**
 * The game's own entity skins in a block's world model. Up to 1.4.7 a block renderer could bind any image and draw from it (Wireless Redstone's jammer
 * stands on a blaze rod drawn from {@code /mob/fire.png}); a chunk today is drawn from the block atlas alone. So the skins join that atlas, whole, in
 * games with such mods, and {@code IsbrhQuads} takes a bound skin's quads to its sprite.
 */
public final class EntitySheets147 {
    private static final ResourceLocation NONE = ResourceLocation.withDefaultNamespace("missingno");
    private static final Map<String, ResourceLocation> SPRITES = new ConcurrentHashMap<>();

    /** Skins the layer composes at run time, which are no file of a pack (and must not be made while an atlas loads); chests and signs have another layout or none today. */
    private static final List<String> OTHER = List.of("textures/entity/steve.png", "textures/entity/zombie_pigman.png", "textures/entity/bat.png",
            "textures/entity/explosion.png",
            "textures/entity/chest/", "textures/entity/sign.png");

    private EntitySheets147() {}

    /** Before the first resource load. */
    public static void install() {
        ResourceLocation blocks = ResourceLocation.withDefaultNamespace("blocks");
        GeneratedPack.addLateAtlasSprites(List.of(blocks), definition -> {
            if (!definition.equals(blocks) || org.kylebeep.legacyconnector.core.LegacyMods.ordered().stream().noneMatch(m -> "1.4.7".equals(m.version))) return List.of();
            Set<ResourceLocation> out = new LinkedHashSet<>();
            for (String path : Textures152.entitySheets()) {
                ResourceLocation sprite = sprite(path);
                if (sprite != null) out.add(sprite);
            }
            return out;
        });
    }

    /** The block atlas sprite of one of the game's entity skins, by its old path ({@code /mob/fire.png}); null for any other image. */
    public static ResourceLocation sprite(String sheet) {
        ResourceLocation found = SPRITES.computeIfAbsent(sheet, s -> {
            String path = SpriteSheets147.normalize(s).substring(1);
            if (!Textures152.entitySheets().contains(path)) return NONE;
            var old = Textures152.location("/" + path);
            if (OTHER.stream().anyMatch(old.getResourcePath()::startsWith)) return NONE;
            ResourceLocation now = TextureLocations.modern(old.getResourceDomain(), old.getResourcePath());
            String file = now.getPath();
            boolean plain = now.getNamespace().equals("minecraft") && file.startsWith("textures/entity/") && file.endsWith(".png");
            return plain ? ResourceLocation.withDefaultNamespace(file.substring("textures/".length(), file.length() - ".png".length())) : NONE;
        });
        return found == NONE ? null : found;
    }
}
