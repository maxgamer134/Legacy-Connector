package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * 1.16's {@code BannerPatternItem} named one pattern; since 1.19 it names a tag of patterns, {@code <namespace>:pattern_item/<name>} as vanilla's own
 * (forward stage A1). Patterns are data since 1.20.5: a pattern a 1.16 mod made with {@code BannerPattern.create} is in no registry, so its tag is empty
 * until a data pack fills it, and the loom offers nothing for the item.
 */
public final class BannerItems1165 {
    private static final String PREFIX = "pattern_item/";

    private BannerItems1165() {}

    /** {@code new BannerPatternItem(pattern, properties)}: the pattern's item tag. */
    public static TagKey<BannerPattern> patternTag(BannerPattern pattern) {
        ResourceLocation id = pattern.assetId();
        return TagKey.create(Registries.BANNER_PATTERN, ResourceLocation.fromNamespaceAndPath(id.getNamespace(), PREFIX + id.getPath()));
    }

    /** {@code item.getBannerPattern()}: a pattern of the name the item's tag carries (1.16's texture name and translation key). */
    public static BannerPattern getBannerPattern(BannerPatternItem item) {
        ResourceLocation tag = item.getBannerPattern().location();
        String path = tag.getPath().startsWith(PREFIX) ? tag.getPath().substring(PREFIX.length()) : tag.getPath();
        return new BannerPattern(ResourceLocation.fromNamespaceAndPath(tag.getNamespace(), path), "block." + tag.getNamespace() + ".banner." + path);
    }
}
