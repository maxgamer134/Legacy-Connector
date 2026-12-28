package org.kylebeep.legacyconnector.v1_18_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;

/**
 * Forge 40 client hooks whose shape Forge 41 to NeoForge 1.21.1 changed (stage B call rows, forward/1.18.2/mc-calls.tsv): the tooltip hooks and
 * events took a {@code PoseStack} (now a {@code GuiGraphics}) and a fallback font, {@code ModelBakeEvent.getModelLoader()} answered Forge's bakery,
 * {@code ForgeHooksClient.getFluidSprites} read the fluid's attributes.
 */
public final class ClientHooks1182 {
    private ClientHooks1182() {}

    /**
     * Forge 36 to 40 {@code ForgeHooksClient.onScreenPotionSize(screen)}: posted the screen's {@code PotionSizeEvent} and answered its result
     * ({@code ALLOW} compact, {@code DENY} full, {@code DEFAULT} as the space decides). A mod that lays out the effect list itself (an effect tooltip
     * over the inventory) asks it every frame. NeoForge's event for it is {@code RenderInventoryMobEffects} (the legacy listeners' class,
     * forge-classes.tsv); it is posted with the space beside a container screen, and the result the legacy listeners set is answered.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result onScreenPotionSize(net.minecraft.client.gui.screens.Screen screen) {
        return onScreenPotionSize(screen, net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
    }

    static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result onScreenPotionSize(net.minecraft.client.gui.screens.Screen screen,
            net.neoforged.bus.api.IEventBus bus) {
        int space = screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container
                ? screen.width - (container.getGuiLeft() + container.getXSize() + 2) : 0;
        var event = new net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects(screen, space, space < 120, 0);
        bus.post(event);
        var result = legacyconnector.v1_20_1.ForgeApi1201.storedResult(event);
        return result != null ? result : legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
    }

    /** Forge 40 {@code ModelBakeEvent.getModelLoader()}: the bakery of this bake, as Forge's {@code ForgeModelBakery}. */
    public static ForgeModelBakery modelLoader(ModelEvent.BakingCompleted event) {
        return ForgeModelBakery.of(event.getModelBakery());
    }

    /**
     * Forge 37 to 40 {@code IItemRenderProperties.getFont(stack)} (Forge 41 added where the font is used): Forge 40 asked it for the tooltip and the
     * item's decorations alike; the tooltip context is the one a mod calling it draws for.
     */
    public static Font itemFont(IClientItemExtensions ext, ItemStack stack) {
        return ext.getFont(stack, IClientItemExtensions.FontContext.TOOLTIP);
    }

    /** Forge 40 {@code ForgeHooksClient.onRenderTooltipPre(stack, pose, x, y, screenWidth, screenHeight, components, font, fallbackFont)}. */
    public static RenderTooltipEvent.Pre onRenderTooltipPre(ItemStack stack, PoseStack pose, int x, int y, int screenWidth, int screenHeight,
            List<ClientTooltipComponent> components, Font font, Font fallbackFont) {
        return ClientHooks.onRenderTooltipPre(stack, Gui1192.graphics(pose), x, y, screenWidth, screenHeight, components, font != null ? font : fallbackFont,
                DefaultTooltipPositioner.INSTANCE);
    }

    /** Forge 40 {@code ForgeHooksClient.onRenderTooltipColor(stack, pose, x, y, font, components)}. */
    public static RenderTooltipEvent.Color onRenderTooltipColor(ItemStack stack, PoseStack pose, int x, int y, Font font, List<ClientTooltipComponent> components) {
        return ClientHooks.onRenderTooltipColor(stack, Gui1192.graphics(pose), x, y, font, components);
    }

    /** Forge 40 {@code gatherTooltipComponents(stack, lines, image, mouseX, screenWidth, screenHeight, font, fallbackFont)}. */
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack, List<? extends FormattedText> lines, Optional<TooltipComponent> image,
            int mouseX, int screenWidth, int screenHeight, Font font, Font fallbackFont) {
        return ClientHooks.gatherTooltipComponents(stack, lines, image, mouseX, screenWidth, screenHeight, font != null ? font : fallbackFont);
    }

    /** Forge 40 {@code gatherTooltipComponents(stack, lines, mouseX, screenWidth, screenHeight, font, fallbackFont)}. */
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack, List<? extends FormattedText> lines, int mouseX, int screenWidth,
            int screenHeight, Font font, Font fallbackFont) {
        return ClientHooks.gatherTooltipComponents(stack, lines, mouseX, screenWidth, screenHeight, font != null ? font : fallbackFont);
    }

    /** Forge 40 {@code new RenderTooltipEvent.Pre(stack, pose, x, y, screenWidth, screenHeight, font, components)}. */
    public static RenderTooltipEvent.Pre tooltipPre(ItemStack stack, PoseStack pose, int x, int y, int screenWidth, int screenHeight, Font font,
            List<ClientTooltipComponent> components) {
        return new RenderTooltipEvent.Pre(stack, Gui1192.graphics(pose), x, y, screenWidth, screenHeight, font, components, DefaultTooltipPositioner.INSTANCE);
    }

    /** Forge 40 {@code new RenderTooltipEvent.Color(stack, pose, x, y, font, background, borderStart, borderEnd, components)}. */
    public static RenderTooltipEvent.Color tooltipColor(ItemStack stack, PoseStack pose, int x, int y, Font font, int background, int borderStart,
            int borderEnd, List<ClientTooltipComponent> components) {
        return new RenderTooltipEvent.Color(stack, Gui1192.graphics(pose), x, y, font, background, borderStart, borderEnd, components);
    }

    /**
     * Forge 40 {@code ForgeHooksClient.getFluidSprites(level, pos, fluidState)}: still, flowing and overlay sprite of the block atlas (the overlay null
     * when the fluid has none), from the fluid's client extensions (stage B made the fluid's attributes a fluid type).
     */
    public static TextureAtlasSprite[] getFluidSprites(BlockAndTintGetter level, BlockPos pos, FluidState fluid) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid);
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        Identifier overlay = ext.getOverlayTexture(fluid, level, pos);
        return new TextureAtlasSprite[] {
                atlas.getSprite(ext.getStillTexture(fluid, level, pos)),
                atlas.getSprite(ext.getFlowingTexture(fluid, level, pos)),
                overlay == null ? null : atlas.getSprite(overlay),
        };
    }

    /** Forge 37 to 40's {@code ForgeModelBakery.getSpecialModels()}, an instance method: the models mods asked for with {@code addSpecialModel}. */
    public static java.util.Set<net.minecraft.resources.Identifier> specialModels(legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery bakery) {
        return legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery.specialModels();
    }

    /**
     * Forge 40's {@code ModelBakery.resourceManager} (1.21.1's bakery loads from prepared model maps and keeps none): the game's resource manager, which
     * the bakery read from. Answers an accessor mixin of it (Botania's {@code getResourceManager}, mc-calls {@code $get$resourceManager}). Takes any
     * object: the receiver may be the layer's {@code ForgeModelBakery}, which stands in for Forge 40's subclass and is not a {@code ModelBakery}.
     */
    public static net.minecraft.server.packs.resources.ResourceManager resourceManager(Object bakery) {
        return net.minecraft.client.Minecraft.getInstance().getResourceManager();
    }
}
