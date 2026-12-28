package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/**
 * Forge 1.20.1 convention tags that NeoForge 1.21.1 has no constant for (per-colour glass, heads, water biomes). The key keeps the {@code c:} convention
 * namespace; a pack that defines the tag fills it, otherwise it is an empty tag (a lookup finds nothing, nothing throws). Reached from the field table
 * {@code mc-fields.tsv} (rows with {@code none} as the new descriptor).
 */
public final class TagStandIns1201 {
    private TagStandIns1201() {}

    public static TagKey glassWhite() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/white"));
    }

    public static TagKey glassOrange() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/orange"));
    }

    public static TagKey glassMagenta() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/magenta"));
    }

    public static TagKey glassLightBlue() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/light_blue"));
    }

    public static TagKey glassYellow() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/yellow"));
    }

    public static TagKey glassLime() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/lime"));
    }

    public static TagKey glassPink() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/pink"));
    }

    public static TagKey glassGray() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/gray"));
    }

    public static TagKey glassLightGray() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/light_gray"));
    }

    public static TagKey glassCyan() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/cyan"));
    }

    public static TagKey glassPurple() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/purple"));
    }

    public static TagKey glassBlue() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/blue"));
    }

    public static TagKey glassBrown() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/brown"));
    }

    public static TagKey glassGreen() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/green"));
    }

    public static TagKey glassRed() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/red"));
    }

    public static TagKey glassBlack() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/black"));
    }

    public static TagKey stainedGlass() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "glass_blocks/stained"));
    }

    public static TagKey heads() {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "heads"));
    }

    /**
     * The field-by-name rows ({@code none-name} in {@code mc-fields.tsv}): the field name of Forge's {@code Tags.Items/Blocks/Biomes} constant that
     * 1.21.1 lacks, as the {@code c:} convention tag the loader's data conversion spells the same Forge tag as. The tags of the colours, panes, quartz
     * blocks and armour pieces are filled by the layer's own data ({@code data/c/tags}); the armour tags list the vanilla pieces explicitly instead of
     * referencing {@code #minecraft:*_armor}, because another mod (Goety, issue #351) injects those {@code c:armors/*} tags back into the vanilla armour
     * tags and the cycle makes TagLoader drop both sides. The rest stay empty unless a pack defines them.
     */
    public static TagKey itemTag(String field) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path(field)));
    }

    public static TagKey blockTag(String field) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", path(field)));
    }

    public static TagKey biomeTag(String field) {
        return TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", path(field)));
    }

    static String path(String field) {
        String lower = field.toLowerCase(java.util.Locale.ROOT);
        if (field.equals("STAINED_GLASS")) return "glass_blocks/stained";
        if (field.equals("STAINED_GLASS_PANES")) return "glass_panes/stained";
        if (field.startsWith("GLASS_PANES_")) return "glass_panes/" + lower.substring("glass_panes_".length());
        if (field.startsWith("GLASS_")) return "glass_blocks/" + lower.substring("glass_".length());
        if (field.startsWith("DUSTS_")) return "dusts/" + lower.substring("dusts_".length());
        if (field.startsWith("STORAGE_BLOCKS_")) return "storage_blocks/" + lower.substring("storage_blocks_".length());
        if (field.startsWith("ARMORS_")) return "armors/" + lower.substring("armors_".length());
        return lower;
    }

    /**
     * A vanilla tag constant 1.21.1 no longer declares ({@code ItemTags.MUSIC_DISCS}): the key of the 1.20.1 tag, {@code minecraft:} and the field name in
     * lower case, in the registry of the tag class. The tag stays empty unless a pack defines it; a lookup finds nothing and nothing throws (a null key
     * failed the mods that pass it on). Null for a tag class this does not know. Reached from {@code SoftLink1201} for a missing static field.
     */
    public static TagKey vanillaTag(String owner, String field) {
        net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> registry = switch (owner) {
            case "net/minecraft/tags/ItemTags" -> Registries.ITEM;
            case "net/minecraft/tags/BlockTags" -> Registries.BLOCK;
            case "net/minecraft/tags/FluidTags" -> Registries.FLUID;
            case "net/minecraft/tags/EntityTypeTags" -> Registries.ENTITY_TYPE;
            case "net/minecraft/tags/BiomeTags" -> Registries.BIOME;
            case "net/minecraft/tags/DamageTypeTags" -> Registries.DAMAGE_TYPE;
            case "net/minecraft/tags/GameEventTags" -> Registries.GAME_EVENT;
            case "net/minecraft/tags/StructureTags" -> Registries.STRUCTURE;
            case "net/minecraft/tags/PoiTypeTags" -> Registries.POINT_OF_INTEREST_TYPE;
            case "net/minecraft/tags/InstrumentTags" -> Registries.INSTRUMENT;
            case "net/minecraft/tags/PaintingVariantTags" -> Registries.PAINTING_VARIANT;
            case "net/minecraft/tags/BannerPatternTags" -> Registries.BANNER_PATTERN;
            case "net/minecraft/tags/CatVariantTags" -> Registries.CAT_VARIANT;
            default -> null;
        };
        if (registry == null) return null;
        return TagKey.create((net.minecraft.resources.ResourceKey) registry, Identifier.withDefaultNamespace(field.toLowerCase(java.util.Locale.ROOT)));
    }

    /**
     * Any tag constant that is gone in 1.21.1, also of a library class whose native 1.21.1 build dropped or renamed its tag holder: the vanilla key
     * ({@link #vanillaTag}) where the owner is a vanilla tag class, otherwise a key of the layer's own namespace that no data fills, so every test
     * against it is false. A null in its place threw from {@code ItemStack.is(TagKey)} in the mod's event handler and failed the event for everyone
     * (every right click on a block, for a right-click handler). The registry is guessed from the names; a test of another registry's holder is false
     * just the same. Reached from {@code SoftLink1201} for a missing static or instance field of type {@code TagKey}.
     */
    public static TagKey missingTag(String owner, String field) {
        TagKey vanilla = vanillaTag(owner, field);
        if (vanilla != null) return vanilla;
        String simple = owner.substring(owner.lastIndexOf('/') + 1).replace('$', '/');
        String probe = (simple + " " + field).toLowerCase(java.util.Locale.ROOT);
        net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> registry = probe.contains("block") ? Registries.BLOCK
                : probe.contains("fluid") ? Registries.FLUID
                : probe.contains("entit") ? Registries.ENTITY_TYPE
                : probe.contains("biome") ? Registries.BIOME
                : Registries.ITEM;
        String path = "missing/" + (simple + "/" + field).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        return TagKey.create((net.minecraft.resources.ResourceKey) registry, Identifier.fromNamespaceAndPath("legacyconnector", path));
    }

    /** 1.20.1's {@code ItemTags.TOOLS} ({@code minecraft:tools}, gone in 1.21.1): the layer's data keeps the tag with its 1.20.1 contents. */
    public static TagKey tools() {
        return TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("tools"));
    }

    public static TagKey isWater() {
        return TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", "is_water"));
    }
}
