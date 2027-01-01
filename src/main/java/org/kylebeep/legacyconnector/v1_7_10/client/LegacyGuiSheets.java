package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.resources.ResourceLocation;

/**
 * The vanilla GUI sheets 1.20.2 split into sprites ({@code icons.png}, {@code widgets.png}, {@code toasts.png}, {@code bars.png}, the creative screen's
 * {@code tabs.png} and 1.20.1's {@code container/bundle.png}): composed from the 1.21.1 sprites under the old name the first time the texture manager is asked for one, whatever the version
 * of the mod and however it built the location (an in-place mod's own {@code new ResourceLocation("minecraft", ...)}: a storage terminal's scroll bar
 * drew the missing texture).
 */
public final class LegacyGuiSheets {
    private static final String PREFIX = "textures/gui/";

    private LegacyGuiSheets() {}

    /** Called for every texture lookup on the render thread: cheap for any other location. */
    public static void ensure(ResourceLocation location) {
        if (location == null) return;
        if (!"minecraft".equals(location.getNamespace())) {
            org.kylebeep.legacyconnector.v1_20_1.compat.MovedTextures1201.ensure(location);
            return;
        }
        if (!location.getPath().startsWith(PREFIX)) return;
        if (location.equals(LegacyCreativeTabs.LOCATION)) LegacyCreativeTabs.ensure();
        else if (location.equals(LegacyIcons.LOCATION)) LegacyIcons.ensure();
        else if (location.equals(LegacyWidgets.LOCATION)) LegacyWidgets.ensure();
        else if (location.equals(LegacyToastSheet.LOCATION)) LegacyToastSheet.ensure();
        else if (location.equals(LegacyBossBarSheet.LOCATION)) LegacyBossBarSheet.ensure();
        else if (location.equals(org.kylebeep.legacyconnector.core.client.LegacyTitleSheet.LOCATION)) org.kylebeep.legacyconnector.core.client.LegacyTitleSheet.ensure();
        else if (location.equals(org.kylebeep.legacyconnector.v1_20_1.migrate.Round12ClientCompat.ORIGINAL_BUNDLE))
            org.kylebeep.legacyconnector.v1_20_1.migrate.Round12ClientCompat.ensureOriginalBundle();
    }
}
