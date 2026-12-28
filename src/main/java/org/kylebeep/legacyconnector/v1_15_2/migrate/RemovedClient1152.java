package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.kylebeep.legacyconnector.v1_16_5.client.Option1165;
import org.lwjgl.glfw.GLFW;

/** Client members of Minecraft 1.15 that 1.16 removed (stage A0, {@code forward/1.15.2/mc-calls.tsv}, batch 12). */
public final class RemovedClient1152 {
    private RemovedClient1152() {}

    // ------------------------------------------------------------------ fonts

    /** {@code =args} token of {@code new Font(textureManager, fontSet)}: 1.16 fonts look their glyphs up by font name; this one has the one set. */
    public static Function<Identifier, FontSet> fontLookup(FontSet glyphs) {
        return id -> glyphs;
    }

    /** {@code =args} token: the filter of odd glyphs 1.19 added. */
    public static boolean noFilter() {
        return false;
    }

    /** 1.15's {@code font.fonts}, the glyph set of the font (the default font's, of the game's own). */
    public static FontSet fontSet(Font font) {
        return font.fonts.apply(Minecraft.DEFAULT_FONT);
    }

    public static TextureManager textureManager(Font font) {
        return Minecraft.getInstance().getTextureManager();
    }

    // ------------------------------------------------------------------ player list

    /** {@code overlay.renderTablistScore(objective, y, name, x, maxX, player)}: the score at the right end of the column, hearts as a number of them. */
    public static void renderTablistScore(PlayerTabOverlay overlay, Objective objective, int y, String name, int x, int maxX, PlayerInfo player) {
        var info = objective.getScoreboard().getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly(name), objective);
        int score = info == null ? 0 : info.value();
        boolean hearts = objective.getRenderType() == ObjectiveCriteria.RenderType.HEARTS;
        String text = hearts ? ChatFormatting.RED + "" + score / 2.0F + "\u2764" : ChatFormatting.YELLOW + "" + score;
        Font font = Minecraft.getInstance().font;
        GuiGraphicsExtractor g = Gui1152.graphics();
        g.drawString(font, text, maxX - font.width(text), y, 0xFFFFFF);
    }

    // ------------------------------------------------------------------ options (their texts were strings)

    public static String optionMessage(Option1165 option, net.minecraft.client.Options options) {
        Component message = option.getMessage(options);
        return message == null ? "" : message.getString();
    }

    public static String optionCaption(Option1165 option) {
        Component caption = option.getCaption();
        return caption == null ? "" : caption.getString();
    }

    // ------------------------------------------------------------------ keys

    /** {@code InputConstants.translateKeyCode(key)}: the keyboard layout's name of a key, or null. */
    public static String keyName(int key) {
        return GLFW.glfwGetKeyName(key, -1);
    }

    /** {@code InputConstants.translateScanCode(scanCode)}. */
    public static String scanCodeName(int scanCode) {
        return GLFW.glfwGetKeyName(GLFW.GLFW_KEY_UNKNOWN, scanCode);
    }

    public static String keyPrefix(com.mojang.blaze3d.platform.InputConstants.Type type) {
        return switch (type) {
            case KEYSYM -> "key.keyboard";
            case SCANCODE -> "scancode";
            case MOUSE -> "key.mouse";
        };
    }

    // ------------------------------------------------------------------ the create world screen's world type

    /** {@code createWorldScreen.levelTypeIndex}: the id of the 1.15 world type of the chosen preset (the default type's for a preset 1.15 had not). */
    public static int levelTypeIndex(CreateWorldScreen screen) {
        Holder<WorldPreset> preset = screen.getUiState().getWorldType().preset();
        ResourceKey<WorldPreset> key = preset == null ? null : preset.unwrapKey().orElse(null);
        for (LegacyLevelType1152 type : LegacyLevelType1152.LEVEL_TYPES) if (type != null && key != null && key.equals(preset(type))) return type.getId();
        return LegacyLevelType1152.NORMAL.getId();
    }

    /** Writes it: chooses the preset. A world type a mod made itself has none, and the choice stays as it is. */
    public static void setLevelTypeIndex(CreateWorldScreen screen, int index) {
        LegacyLevelType1152 type = index < 0 || index >= LegacyLevelType1152.LEVEL_TYPES.length ? null : LegacyLevelType1152.LEVEL_TYPES[index];
        ResourceKey<WorldPreset> key = type == null ? null : preset(type);
        if (key == null) return;
        WorldCreationUiState state = screen.getUiState();
        for (var list : java.util.List.of(state.getNormalPresetList(), state.getAltPresetList())) {
            for (WorldCreationUiState.WorldTypeEntry entry : list) {
                if (entry.preset() != null && entry.preset().is(key)) {
                    state.setWorldType(entry);
                    return;
                }
            }
        }
    }

    private static ResourceKey<WorldPreset> preset(LegacyLevelType1152 type) {
        if (type == LegacyLevelType1152.NORMAL) return WorldPresets.NORMAL;
        if (type == LegacyLevelType1152.FLAT) return WorldPresets.FLAT;
        if (type == LegacyLevelType1152.LARGE_BIOMES) return WorldPresets.LARGE_BIOMES;
        if (type == LegacyLevelType1152.AMPLIFIED) return WorldPresets.AMPLIFIED;
        if (type == LegacyLevelType1152.BUFFET) return WorldPresets.SINGLE_BIOME_SURFACE;
        if (type == LegacyLevelType1152.DEBUG_ALL_BLOCK_STATES) return WorldPresets.DEBUG;
        return null;
    }

    /** 1.15 showed a Realms screen through a proxy ({@code proxy.getScreen()}); since 1.16 it is a screen itself, and the proxy's class is that one. */
    public static net.minecraft.realms.RealmsScreen realmsScreen(net.minecraft.realms.RealmsScreen screen) {
        return screen;
    }

    /** 1.15's {@code screen.handleComponentClicked(text)}: 1.16 took the style of the clicked text. */
    public static boolean componentClicked(net.minecraft.client.gui.screens.Screen screen, Component text) {
        return text != null && screen.handleComponentClicked(text.getStyle());
    }

    /** The style of a clicked text, for a mod's screen that passes the click on to {@code super}. */
    public static net.minecraft.network.chat.Style styleOf(Component text) {
        return text == null ? null : text.getStyle();
    }

    /** A text of the clicked style, for a mod's screen that answers clicks itself; null beside every text, as 1.15 gave it. */
    public static Component textOf(net.minecraft.network.chat.Style style) {
        return style == null ? null : Component.empty().withStyle(style);
    }

    /** 1.15's {@code chat.getClickedComponentAt(x, y)}: the game keeps the style of the text there (its link, hover text and insertion), not the text. */
    public static Component clickedComponent(net.minecraft.client.gui.components.ChatComponent chat, double x, double y) {
        return textOf(chat.getClickedComponentStyleAt(x, y));
    }

    /** Forge 31's {@code slider.dispString} (a component since 1.16). */
    public static String sliderText(org.kylebeep.legacyconnector.v1_16_5.client.gui.Slider1165 slider) {
        return slider.dispString == null ? null : slider.dispString.getString();
    }

    public static void setSliderText(org.kylebeep.legacyconnector.v1_16_5.client.gui.Slider1165 slider, String text) {
        slider.dispString = Gui1152.literal(text);
    }

    /** 1.15's {@code font.indexAtWidth(text, width)}: where a line of that width ends, at its last space when it has one. */
    public static int indexAtWidth(net.minecraft.client.gui.Font font, String text, int width) {
        return Wrap1152.indexAtWidth(c -> Gui1152.charWidth(font, c), text, width);
    }

    /** 1.15's private {@code font.drawInternal(text, x, y, colour, matrix, shadow)}: 1.16 added the text direction. */
    public static int drawInternal(net.minecraft.client.gui.Font font, String text, float x, float y, int color, org.joml.Matrix4f matrix, boolean shadow) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Fonts1192.drawInternal(font, text, x, y, color, matrix, shadow, font.isBidirectional());
    }

    /** Forge 31's {@code new RenderNameplateEvent(entity, content, matrices, buffers)}, posted by a mod drawing its own name tag: the renderer and the light are the entity's. */
    public static net.neoforged.neoforge.client.event.RenderNameTagEvent nameTagEvent(net.minecraft.world.entity.Entity entity, String content,
            com.mojang.blaze3d.vertex.PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource buffers) {
        var dispatcher = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher();
        return new net.neoforged.neoforge.client.event.RenderNameTagEvent(entity, Gui1152.literal(content),
                dispatcher.getRenderer(entity), matrices, buffers, dispatcher.getPackedLightCoords(entity, 1.0F), 1.0F);
    }

    /** 1.15's {@code recipeBook.setGuiOpen(open)}: one flag per book since 1.16; the crafting book was the one with it. */
    public static void setRecipeBookOpen(net.minecraft.client.ClientRecipeBook book, boolean open) {
        book.setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, open);
    }

    /** 1.15's {@code recipeBook.isFilteringCraftable(menu)}. */
    public static boolean isFilteringCraftable(net.minecraft.client.ClientRecipeBook book, net.minecraft.world.inventory.RecipeBookMenu<?, ?> menu) {
        return book.isFiltering(menu);
    }

    /** 1.15's {@code clientLevel.addLightning(bolt)}: bolts are ordinary entities since 1.16. */
    public static void addLightning(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        level.addEntity(bolt);
    }

    // 1.15 kept two flags for each kind of furnace next to the crafting book's; 1.16 keeps the same flags by the kind of recipe book

    public static boolean isFurnaceGuiOpen(net.minecraft.client.ClientRecipeBook book) {
        return book.isOpen(net.minecraft.world.inventory.RecipeBookType.FURNACE);
    }

    public static void setFurnaceGuiOpen(net.minecraft.client.ClientRecipeBook book, boolean open) {
        book.setOpen(net.minecraft.world.inventory.RecipeBookType.FURNACE, open);
    }

    public static boolean isFurnaceFilteringCraftable(net.minecraft.client.ClientRecipeBook book) {
        return book.isFiltering(net.minecraft.world.inventory.RecipeBookType.FURNACE);
    }

    public static void setFurnaceFilteringCraftable(net.minecraft.client.ClientRecipeBook book, boolean filtering) {
        book.setFiltering(net.minecraft.world.inventory.RecipeBookType.FURNACE, filtering);
    }

    public static boolean isBlastingFurnaceGuiOpen(net.minecraft.client.ClientRecipeBook book) {
        return book.isOpen(net.minecraft.world.inventory.RecipeBookType.BLAST_FURNACE);
    }

    public static void setBlastingFurnaceGuiOpen(net.minecraft.client.ClientRecipeBook book, boolean open) {
        book.setOpen(net.minecraft.world.inventory.RecipeBookType.BLAST_FURNACE, open);
    }

    public static boolean isBlastingFurnaceFilteringCraftable(net.minecraft.client.ClientRecipeBook book) {
        return book.isFiltering(net.minecraft.world.inventory.RecipeBookType.BLAST_FURNACE);
    }

    public static void setBlastingFurnaceFilteringCraftable(net.minecraft.client.ClientRecipeBook book, boolean filtering) {
        book.setFiltering(net.minecraft.world.inventory.RecipeBookType.BLAST_FURNACE, filtering);
    }

    public static boolean isSmokerGuiOpen(net.minecraft.client.ClientRecipeBook book) {
        return book.isOpen(net.minecraft.world.inventory.RecipeBookType.SMOKER);
    }

    public static void setSmokerGuiOpen(net.minecraft.client.ClientRecipeBook book, boolean open) {
        book.setOpen(net.minecraft.world.inventory.RecipeBookType.SMOKER, open);
    }

    public static boolean isSmokerFilteringCraftable(net.minecraft.client.ClientRecipeBook book) {
        return book.isFiltering(net.minecraft.world.inventory.RecipeBookType.SMOKER);
    }

    public static void setSmokerFilteringCraftable(net.minecraft.client.ClientRecipeBook book, boolean filtering) {
        book.setFiltering(net.minecraft.world.inventory.RecipeBookType.SMOKER, filtering);
    }
}
