package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;

/**
 * Forge 28's background of an empty slot: {@code backgroundName} (a sprite) and {@code backgroundLocation} (the texture bound for it, the block atlas by
 * default). 1.21.1 draws a sprite of an atlas ({@code Slot.setBackground}). A single texture under {@code textures/item} or {@code textures/block} is a sprite
 * of the block atlas too, so a slot that names one shows it; a texture elsewhere is kept for the mod but not drawn.
 */
public final class Slots1144 {
    private Slots1144() {}

    private static final Map<Slot, Identifier> LOCATIONS = new MapMaker().weakKeys().makeMap();
    private static final Map<Slot, String> NAMES = new MapMaker().weakKeys().makeMap();

    public static Identifier location(Slot slot) {
        return LOCATIONS.get(slot);
    }

    public static Identifier locationOrAtlas(Slot slot) {
        return LOCATIONS.getOrDefault(slot, InventoryMenu.BLOCK_ATLAS);
    }

    public static void setLocation(Slot slot, Identifier texture) {
        if (texture == null) {
            LOCATIONS.remove(slot);
            return;
        }
        LOCATIONS.put(slot, texture);
        Identifier sprite = NAMES.containsKey(slot) ? null : spriteOf(texture);
        if (sprite != null) slot.setBackground(InventoryMenu.BLOCK_ATLAS, sprite);
    }

    /** {@code ns:item/x} for {@code ns:textures/item/x.png}, null for a texture that is not on the block atlas. */
    static Identifier spriteOf(Identifier texture) {
        String path = texture.getPath();
        if (!path.endsWith(".png") || !path.startsWith("textures/item/") && !path.startsWith("textures/block/")) return null;
        return texture.withPath(path.substring("textures/".length(), path.length() - ".png".length()));
    }

    public static String name(Slot slot) {
        return NAMES.get(slot);
    }

    /** A name taken back (null) keeps the sprite the slot shows: 1.21.1 cannot clear it. */
    public static void setName(Slot slot, String name) {
        Identifier sprite = name == null ? null : Identifier.tryParse(name);
        if (name == null) NAMES.remove(slot);
        else NAMES.put(slot, name);
        if (sprite != null) slot.setBackground(InventoryMenu.BLOCK_ATLAS, sprite);
    }
}
