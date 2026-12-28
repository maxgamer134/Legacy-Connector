package org.kylebeep.legacyconnector.core;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;

/**
 * The look a mod gave its creative tab (up to 1.12.2): the panel's image {@code textures/gui/container/creative_inventory/tab_<name>}, whether the
 * title and the scroll bar are drawn, and the title's colour. The modern screen draws the same 195x136 image from the same place.
 */
public final class CreativeTabLook {
    private static final String FOLDER = "textures/gui/container/creative_inventory/tab_";
    /** The panel every tab has when it names none. */
    private static final String DEFAULT = "items.png";

    private CreativeTabLook() {}

    /** What the tab says; each answer is the mod's code. */
    public interface Look {
        /** The image's namespace and path. */
        String background();

        boolean title();

        boolean scrollBar();

        int titleColor();
    }

    /** The background to set for a tab's image ("namespace:path" or a path), or null for the default panel. */
    static Identifier background(String image) {
        return background(image, id -> true);
    }

    /** As {@link #background(String)}; an image nobody ships leaves the default panel too (the modern screen would draw the missing texture's checkerboard). */
    static Identifier background(String image, java.util.function.Predicate<Identifier> shipped) {
        if (image == null) return null;
        int colon = image.indexOf(':');
        String ns = colon < 0 ? "minecraft" : Ids.namespace(image.substring(0, colon));
        String path = Ids.normalizePath(image.substring(colon + 1));
        if (ns.equals("minecraft") && (path.equals(FOLDER + DEFAULT) || path.equals(FOLDER))) return null;
        Identifier id = Identifier.tryBuild(ns, path);
        if (id == null) return null;
        boolean game = ns.equals("minecraft") && (path.equals(FOLDER + "item_search.png") || path.equals(FOLDER + "inventory.png"));
        return game || shipped.test(id) ? id : null;
    }

    /** Whether a mod file has the image. Asked while mods load, before there is a resource manager. */
    private static boolean shipped(Identifier id) {
        var mods = net.neoforged.fml.ModList.get();
        if (mods == null) return true;
        for (var info : mods.getModFiles()) {
            try {
                java.nio.file.Path file = info.getFile().findResource("assets", id.getNamespace(), id.getPath());
                if (file != null && java.nio.file.Files.exists(file)) return true;
            } catch (RuntimeException e) {
                // a mod file without readable resources has no image
            }
        }
        return false;
    }

    /** The image of a background name ({@code setBackgroundImageName("mymod.png")}). */
    public static String image(String name) {
        return FOLDER + (name == null ? DEFAULT : name);
    }

    /** Gives the tab its look; a tab whose code throws keeps the normal one. Called after {@code withSearchBar}, which sets a background of its own. */
    public static void apply(CreativeModeTab.Builder builder, String label, Look look) {
        try {
            Identifier background = background(look.background(), CreativeTabLook::shipped);
            if (background != null) builder.backgroundTexture(background);
            if (!look.title()) builder.hideTitle();
            if (!look.scrollBar()) builder.noScrollBar();
            builder.withLabelColor(look.titleColor());
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Tabs").warn("Could not ask creative tab {} for its look", label, e);
        }
    }
}
