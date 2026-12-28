package org.kylebeep.legacyconnector.v1_20_1.client;

import net.minecraft.resources.Identifier;

/**
 * The atlas ids {@code Sheets} holds. A mod reads them while it is constructed, as Fabric mods do to register their sprites, and reading the field makes the
 * class on 1.21.1, which builds the materials of every wood type before the mods have registered theirs ("Sheets loaded too early", signs without
 * textures). The reads are answered from here instead ({@code mc-fields.tsv}).
 *
 * <p>Mods compare the ids with {@code ==} ({@code event.getAtlas().location() == Sheets.CHEST_SHEET}), so every read answers the same object, and
 * {@code SheetsIds1201Mixin} has {@code Sheets} hold these objects too ({@link #shared}); the game's atlases are made with what {@code Sheets} holds.
 */
public final class SheetIds1201 {
    private static final Identifier SHULKER = atlas("shulker_boxes");
    private static final Identifier BED = atlas("beds");
    private static final Identifier BANNER = atlas("banner_patterns");
    private static final Identifier SHIELD = atlas("shield_patterns");
    private static final Identifier SIGN = atlas("signs");
    private static final Identifier CHEST = atlas("chest");
    private static final Identifier ARMOR_TRIMS = atlas("armor_trims");

    private SheetIds1201() {}

    /** The object a mod gets for this id, or {@code id} itself when it is none of these. */
    public static Identifier shared(Identifier id) {
        for (Identifier own : new Identifier[] {SHULKER, BED, BANNER, SHIELD, SIGN, CHEST, ARMOR_TRIMS}) if (own.equals(id)) return own;
        return id;
    }

    public static Identifier shulker() {
        return SHULKER;
    }

    public static Identifier bed() {
        return BED;
    }

    public static Identifier banner() {
        return BANNER;
    }

    public static Identifier shield() {
        return SHIELD;
    }

    public static Identifier sign() {
        return SIGN;
    }

    public static Identifier chest() {
        return CHEST;
    }

    public static Identifier armorTrims() {
        return ARMOR_TRIMS;
    }

    private static Identifier atlas(String name) {
        return Identifier.withDefaultNamespace("textures/atlas/" + name + ".png");
    }
}
