package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Which of the old game's sound types a block that came later sounds like. An old mod reads a block's sound type to play it (a builder placing the
 * block, a wall that copies it) and to tell what it is made of ({@code stepSound == soundTypeWood}); a stand-in answered stone for every block.
 */
public final class NewerSounds {
    /** The old game's sound types (1.7.10 has no slime). */
    public enum Kind { STONE, WOOD, GRAVEL, GRASS, METAL, GLASS, CLOTH, SAND, SNOW, LADDER, ANVIL, SLIME }

    private NewerSounds() {
    }

    public static Kind of(BlockState state) {
        try {
            return ofSound(state.getSoundType().getBreakSound().getLocation().getPath());
        } catch (RuntimeException | LinkageError e) {
            return Kind.STONE; // a mod's sound type whose sounds are not there yet
        }
    }

    /** The kind of a break sound's path ({@code block.cherry_wood.break}), by the words in it. */
    public static Kind ofSound(String path) {
        String[] parts = path.split("\\.");
        var words = java.util.List.of((parts.length > 1 ? parts[1] : path).split("_"));
        if (words.contains("bricks") || words.contains("sandstone")) return Kind.STONE;
        for (String word : words) {
            Kind kind = switch (word) {
                case "wood", "bamboo", "stem", "bookshelf" -> Kind.WOOD;
                case "gravel", "dirt", "mud", "soil" -> Kind.GRAVEL;
                case "grass", "crop", "azalea", "moss", "leaves", "roots", "petals", "vines", "sprouts", "dripleaf", "sapling", "flower", "fungus" -> Kind.GRASS;
                case "metal", "copper", "iron", "netherite", "chain", "lantern" -> Kind.METAL;
                case "glass", "amethyst" -> Kind.GLASS;
                case "wool" -> Kind.CLOTH;
                case "sand" -> Kind.SAND;
                case "snow" -> Kind.SNOW;
                case "ladder", "scaffolding" -> Kind.LADDER;
                case "anvil" -> Kind.ANVIL;
                case "slime", "honey" -> Kind.SLIME;
                default -> null;
            };
            if (kind != null) return kind;
        }
        return Kind.STONE;
    }
}
