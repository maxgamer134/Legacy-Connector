package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariant;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.equine.Llama;

/**
 * Forward stage A1, round 10 (entity-ai): the 1.16 mob variants were plain numbers ({@code Cat.getCatType}, {@code Rabbit.getRabbitType},
 * {@code Llama.getVariant}, {@code Parrot.getVariant}, the tropical fish's packed variant). 1.19 made the cat's a registry holder and 1.19.3 the
 * others enums whose ids are the 1.16 numbers; these helpers convert both ways ({@code forward/1.16.5/mc-calls.tsv}, block {@code r10-entity-ai}).
 */
public final class Variants1165 {
    private Variants1165() {
    }

    /** 1.16's tropical fish pattern names by base (small 0, large 1) and pattern index ({@code getFishTypeName}). */
    private static final String[] FISH_PATTERNS = {"kob", "sunstreak", "snooper", "dasher", "brinely", "spotty", "flopper", "stripey", "glitter",
            "blockfish", "betty", "clayfish"};

    /** {@code cat.getCatType()}: the 1.16 number of the cat's variant; a number a mod added is known too, any other variant answers 0 (tabby). */
    public static int catType(Cat cat) {
        return catTypeOf(cat.getVariant().unwrapKey().orElse(null));
    }

    static int catTypeOf(ResourceKey<CatVariant> key) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.typeOf(key);
    }

    /** {@code cat.setCatType(type)}: 1.16 picked a random type of the first ten for a number out of range. */
    public static void setCatType(Cat cat, int type) {
        ((org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.Numbered) cat).setCatType(type);
    }

    static Holder<CatVariant> catVariant(int type) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.variant(type);
    }

    /** {@code cat.getResourceLocation()}: the texture of the cat's variant. */
    public static Identifier catTexture(Cat cat) {
        return cat.getTextureId();
    }

    /** {@code rabbit.getRabbitType()}: 0 to 5, and 99 for the killer bunny. */
    public static int rabbitType(Rabbit rabbit) {
        return rabbit.getVariant().id();
    }

    /** {@code rabbit.setRabbitType(type)}: the variant with that id (the killer bunny is 99, as in 1.16). */
    public static void setRabbitType(Rabbit rabbit, int type) {
        rabbit.setVariant(Rabbit.Variant.byId(type));
    }

    /** {@code new Rabbit.RabbitGroupData(type)}. */
    public static Rabbit.RabbitGroupData rabbitGroupData(int type) {
        return new Rabbit.RabbitGroupData(Rabbit.Variant.byId(type));
    }

    /** The variant of a rabbit type id, for {@code super(type)} of a mod's group data. */
    public static Rabbit.Variant rabbitVariant(int type) {
        return Rabbit.Variant.byId(type);
    }

    /** {@code groupData.rabbitType}: the variant's id. */
    public static int rabbitGroupType(Rabbit.RabbitGroupData data) {
        return data.variant.id();
    }

    /** {@code llama.getVariant()} (also trader llamas): 0 creamy, 1 white, 2 brown, 3 gray. */
    public static int llamaVariant(Llama llama) {
        return llama.getVariant().getId();
    }

    public static void setLlamaVariant(Llama llama, int variant) {
        llama.setVariant(Llama.Variant.byId(variant));
    }

    /** {@code parrot.getVariant()}: 0 red-blue, 1 blue, 2 green, 3 yellow-blue, 4 gray. */
    public static int parrotVariant(Parrot parrot) {
        return parrot.getVariant().getId();
    }

    public static void setParrotVariant(Parrot parrot, int variant) {
        parrot.setVariant(Parrot.Variant.byId(variant));
    }

    /** {@code fish.getVariant()}: 1.16's packed int (base, pattern, body color, pattern color), the layout 1.21.1 still uses. */
    public static int fishVariant(TropicalFish fish) {
        return new TropicalFish.Variant(fish.getPattern(), fish.getBaseColor(), fish.getPatternColor()).getPackedId();
    }

    /** {@code fish.getBaseVariant()}: 0 small, 1 large. */
    public static int fishBaseVariant(TropicalFish fish) {
        return baseVariant(fishVariant(fish));
    }

    static int baseVariant(int variant) {
        return Math.min(variant & 255, 1);
    }

    static int patternVariant(int variant) {
        return Math.min(variant >> 8 & 255, 5);
    }

    /** {@code TropicalFish.getFishTypeName(variant)}: the translation key of the variant's pattern. */
    public static String fishTypeName(int variant) {
        return "entity.minecraft.tropical_fish.type." + FISH_PATTERNS[patternVariant(variant) + 6 * baseVariant(variant)];
    }

    /** {@code fish.getPatternTextureLocation()}: the pattern layer texture of the fish's base and pattern. */
    public static Identifier fishPatternTexture(TropicalFish fish) {
        int variant = fishVariant(fish);
        return Identifier.withDefaultNamespace("textures/entity/fish/tropical_" + (baseVariant(variant) == 0 ? "a" : "b") + "_pattern_"
                + (patternVariant(variant) + 1) + ".png");
    }

    /** {@code TropicalFish.COMMON_VARIANTS}: the 22 named variants as 1.16's packed ints, in 1.16's order. */
    public static int[] fishCommonVariants() {
        return TropicalFish.COMMON_VARIANTS.stream().mapToInt(TropicalFish.Variant::getPackedId).toArray();
    }
    // ------------------------------------------------------------------ paintings (1.16 Motive constants; 1.19 a data registry of variants)

    /** Each vanilla 1.16 motive's size in blocks (1.21.1's {@code PaintingVariants.bootstrap}). */
    private static final java.util.Map<String, int[]> MOTIVE_SIZES = java.util.Map.ofEntries(
            java.util.Map.entry("KEBAB", new int[] {1, 1}), java.util.Map.entry("AZTEC", new int[] {1, 1}), java.util.Map.entry("ALBAN", new int[] {1, 1}),
            java.util.Map.entry("AZTEC2", new int[] {1, 1}), java.util.Map.entry("BOMB", new int[] {1, 1}), java.util.Map.entry("PLANT", new int[] {1, 1}),
            java.util.Map.entry("WASTELAND", new int[] {1, 1}), java.util.Map.entry("POOL", new int[] {2, 1}), java.util.Map.entry("COURBET", new int[] {2, 1}),
            java.util.Map.entry("SEA", new int[] {2, 1}), java.util.Map.entry("SUNSET", new int[] {2, 1}), java.util.Map.entry("CREEBET", new int[] {2, 1}),
            java.util.Map.entry("WANDERER", new int[] {1, 2}), java.util.Map.entry("GRAHAM", new int[] {1, 2}), java.util.Map.entry("MATCH", new int[] {2, 2}),
            java.util.Map.entry("BUST", new int[] {2, 2}), java.util.Map.entry("STAGE", new int[] {2, 2}), java.util.Map.entry("VOID", new int[] {2, 2}),
            java.util.Map.entry("SKULL_AND_ROSES", new int[] {2, 2}), java.util.Map.entry("WITHER", new int[] {2, 2}), java.util.Map.entry("FIGHTERS", new int[] {4, 2}),
            java.util.Map.entry("POINTER", new int[] {4, 4}), java.util.Map.entry("PIGSCENE", new int[] {4, 4}), java.util.Map.entry("BURNING_SKULL", new int[] {4, 4}),
            java.util.Map.entry("SKELETON", new int[] {4, 3}), java.util.Map.entry("DONKEY_KONG", new int[] {4, 3}));

    /**
     * {@code Motive.NAME} (1.16's painting types): the vanilla variant of that name. 1.21.1 keeps variants in a data registry with no value before a
     * world loads; the variant is a record, so this one equals the registered vanilla variant of the same size and asset.
     */
    public static net.minecraft.world.entity.decoration.painting.PaintingVariant motive(String name) {
        int[] size = MOTIVE_SIZES.getOrDefault(name, new int[] {1, 1});
        return new net.minecraft.world.entity.decoration.painting.PaintingVariant(size[0], size[1], Identifier.withDefaultNamespace(name.toLowerCase(java.util.Locale.ROOT)));
    }
}
