package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatterns;

/**
 * 1.19.2's {@code BannerPattern} constants ({@code BannerPattern.RHOMBUS_MIDDLE}, an enum until 1.19.3): 1.21.1's patterns are data, keyed by the
 * {@code BannerPatterns} field of the same name. A constant reads as the pattern record vanilla registers for that key (asset id = the key, translation
 * key {@code block.minecraft.banner.<path>}); records compare by value, so it equals the registered pattern.
 */
public final class Banners1192 {
    private static final Map<String, BannerPattern> BY_NAME = new ConcurrentHashMap<>();

    private Banners1192() {}

    public static BannerPattern pattern(String name) {
        return BY_NAME.computeIfAbsent(name, Banners1192::make);
    }

    private static BannerPattern make(String name) {
        ResourceLocation id;
        try {
            ResourceKey<?> key = (ResourceKey<?>) BannerPatterns.class.getField(name).get(null);
            id = key.location();
        } catch (ReflectiveOperationException | ClassCastException e) {
            id = ResourceLocation.withDefaultNamespace(name.toLowerCase(Locale.ROOT));
        }
        return new BannerPattern(id, "block.minecraft.banner." + id.toShortLanguageKey());
    }
}
