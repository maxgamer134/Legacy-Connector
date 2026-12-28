package legacyconnector.v1_20_1.net.minecraftforge.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.VersionChecker;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.neoforge.client.loading.ClientModLoader;

/**
 * Forge 1.20.1's title-screen update mark: a screen drawn over the title screen that puts the version-check icon on the Mods button when a mod is
 * outdated. NeoForge 1.21.1 draws the same icon inside its own Mods button ({@code ModsButton.renderWidget}) and dropped this class; mods with their
 * own title screens extend or build it (and draw it from their screen's render). The check and the icon are NeoForge's: the result of
 * {@code ClientModLoader.checkForUpdates()}, asked once, shown only when the FML {@code versionCheck} option is on, the icon at the button's right edge.
 */
public class TitleScreenModUpdateIndicator extends Screen {
    private static final Identifier VERSION_CHECK_ICONS = Identifier.fromNamespaceAndPath("neoforge", "textures/gui/version_check_icons.png");
    private final Button modButton;
    private VersionChecker.Status showNotification;
    private boolean hasCheckedForUpdates;

    public TitleScreenModUpdateIndicator(Button modButton) {
        super(Component.translatable("forge.menu.updatescreen.title"));
        this.modButton = modButton;
    }

    @Override
    public void init() {
        if (!hasCheckedForUpdates) {
            if (modButton != null) showNotification = ClientModLoader.checkForUpdates();
            hasCheckedForUpdates = true;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (modButton == null || showNotification == null || !showNotification.shouldDraw()
                || !FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.VERSION_CHECK)) return;
        int x = modButton.getX();
        int y = modButton.getY();
        int w = modButton.getWidth();
        int h = modButton.getHeight();
        graphics.blit(VERSION_CHECK_ICONS, x + w - (h / 2 + 4), y + (h / 2 - 4), showNotification.getSheetOffset() * 8,
                showNotification.isAnimated() && (System.currentTimeMillis() / 800 & 1) == 1 ? 8 : 0, 8, 8, 64, 16);
    }

    /**
     * Forge's factory: an indicator for the title screen's Mods button, sized to the title screen and checked. Forge sized it with
     * {@code resize(minecraft, width, height)}, which in 1.20.1 was {@code init(minecraft, width, height)}; 1.21.1's {@code resize} no longer sets the
     * screen's game, so this calls {@code init(minecraft, width, height)} (which runs {@link #init()} once).
     */
    public static TitleScreenModUpdateIndicator init(TitleScreen title, Button modButton) {
        TitleScreenModUpdateIndicator indicator = new TitleScreenModUpdateIndicator(modButton);
        indicator.init(title.getMinecraft(), title.width, title.height);
        return indicator;
    }
}
