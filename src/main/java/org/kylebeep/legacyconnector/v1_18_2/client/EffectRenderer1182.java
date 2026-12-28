package org.kylebeep.legacyconnector.v1_18_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyGuiComponent;

/**
 * Forge 1.18.2's {@code net.minecraftforge.client.EffectRenderer}, the object a mob effect hands to its {@code initializeClient(Consumer)} to draw
 * its own icon and text (Forge 1.19 replaced it with {@code IClientMobEffectExtensions}). NeoForge 1.21.1 still calls each effect's
 * {@code initializeClient} and registers what it accepts as the effect's client extensions, so this class is one: the Forge 40 calls are
 * answered at the places Forge 40 made them.
 * <ul>
 *   <li>inventory screen: an effect is listed when {@link #shouldRender}; the mod's {@link #renderInventoryEffect} runs where the label is drawn,
 *       and the label is left out when {@link #shouldRenderInvText} is false;</li>
 *   <li>HUD: an effect is shown when {@link #shouldRenderHUD}; Forge 40 drew the vanilla icon and then called {@link #renderHUDEffect}, so this
 *       draws the vanilla icon itself (with the HUD's alpha) and then calls the mod.</li>
 * </ul>
 * The two render methods were abstract in Forge 40; here they draw nothing, so a subclass that leaves one out still loads.
 */
public abstract class EffectRenderer1182 implements IClientMobEffectExtensions {
    /** Forge 40's {@code EffectRenderer.DUMMY} (what {@code RenderProperties.getEffectRenderer} answers for an effect without a renderer). */
    public static final EffectRenderer1182 DUMMY = new EffectRenderer1182() {};

    public boolean shouldRender(MobEffectInstance effect) {
        return true;
    }

    public boolean shouldRenderInvText(MobEffectInstance effect) {
        return true;
    }

    public boolean shouldRenderHUD(MobEffectInstance effect) {
        return true;
    }

    /** Forge 40: draws on the inventory's effect list, where the effect's label goes ({@code z} = the screen's blit offset). */
    public void renderInventoryEffect(MobEffectInstance effect, EffectRenderingInventoryScreen<?> screen, PoseStack pose, int x, int y, float z) {
    }

    /** Forge 40: draws on the HUD after the vanilla icon ({@code gui} = the in-game GUI as a 1.18.2 {@code GuiComponent}). */
    public void renderHUDEffect(MobEffectInstance effect, LegacyGuiComponent gui, PoseStack pose, int x, int y, float z, float alpha) {
    }

    // ------------------------------------------------------------------ IClientMobEffectExtensions (NeoForge 1.21.1 calls these)

    @Override
    public boolean isVisibleInInventory(MobEffectInstance instance) {
        return shouldRender(instance);
    }

    @Override
    public boolean isVisibleInGui(MobEffectInstance instance) {
        return shouldRenderHUD(instance);
    }

    @Override
    public boolean renderInventoryText(MobEffectInstance instance, EffectRenderingInventoryScreen<?> screen, GuiGraphicsExtractor graphics, int x, int y,
            int blitOffset) {
        renderInventoryEffect(instance, screen, Gui1192.pose(graphics), x, y, blitOffset);
        return !shouldRenderInvText(instance);
    }

    @Override
    public boolean renderGuiIcon(MobEffectInstance instance, Gui gui, GuiGraphicsExtractor graphics, int x, int y, float z, float alpha) {
        // Forge 40 order: the vanilla icon first, then the mod's drawing on top
        TextureAtlasSprite sprite = Minecraft.getInstance().getMobEffectTextures().get(instance.getEffect());
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(x + 3, y + 3, 0, 18, 18, sprite);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        renderHUDEffect(instance, HudComponent.INSTANCE, Gui1192.pose(graphics), x, y, z, alpha);
        return true;
    }

    /** The in-game GUI as the 1.18.2 {@code GuiComponent} a HUD renderer draws through (its blit calls go to the current GuiGraphicsExtractor). */
    private static final class HudComponent extends LegacyGuiComponent {
        static final HudComponent INSTANCE = new HudComponent();
    }

    /** Forge 37 to 40 {@code ForgeHooksClient.shouldRender(effect)}: whether the inventory lists it, asked of the effect's own renderer. */
    public static boolean listed(MobEffectInstance effect) {
        return IClientMobEffectExtensions.of(effect).isVisibleInInventory(effect);
    }
}
