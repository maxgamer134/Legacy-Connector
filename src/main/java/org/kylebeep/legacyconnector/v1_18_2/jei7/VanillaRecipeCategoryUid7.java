package org.kylebeep.legacyconnector.v1_18_2.jei7;

import net.minecraft.resources.ResourceLocation;

/** {@code mezz.jei.api.constants.VanillaRecipeCategoryUid}. */
public final class VanillaRecipeCategoryUid7 {
    private VanillaRecipeCategoryUid7() {}

    public static final ResourceLocation CRAFTING = id("crafting");
    public static final ResourceLocation STONECUTTING = id("stonecutting");
    public static final ResourceLocation FURNACE = id("furnace");
    public static final ResourceLocation SMOKING = id("smoking");
    public static final ResourceLocation BLASTING = id("blasting");
    public static final ResourceLocation CAMPFIRE = id("campfire");
    public static final ResourceLocation FUEL = id("fuel");
    public static final ResourceLocation BREWING = id("brewing");
    public static final ResourceLocation ANVIL = id("anvil");
    public static final ResourceLocation SMITHING = id("smithing");
    public static final ResourceLocation INFORMATION = id("information");

    private static ResourceLocation id(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }
}
