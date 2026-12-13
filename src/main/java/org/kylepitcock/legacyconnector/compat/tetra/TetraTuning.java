package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.regex.Pattern;
import org.kylepitcock.legacyconnector.compat.MetalCatalog;

/**
 * Puts a generated material on Tetra's scale and gives it traits, by rules on the metal's own stats (and a few words of its name, which any
 * mod's metal may carry): no table of particular metals or mods. The trait set and texture variants follow what Tetra's own materials and
 * the Tetranomicon add-on use for other mods' materials.
 *
 * <p>Rebalance: a metal's numbers come from its own mod's scale (Tinkers' durabilities, energy tools' "unbreakable", fast nether metals), so
 * each is clamped around Tetra's own material of the same tool level (iron 5 damage / 250 uses / speed 6, diamond 6 / 1561 / 8, netherite
 * 7.24 / 2031 / 9; stones: Tetra's stone, blackstone, obsidian), a little above it: the metal's durability plus a quarter, damage half a
 * point and speed one step over its own. Below netherite level the result stays near Tetra's (at most 1.5 times its uses, +1 damage, +3
 * speed); only end-game (netherite-level) materials may go far past it (4 times the uses, +3.5 damage, +10 speed) and get stronger traits.
 *
 * <p>First trait, the first rule that fits:
 * <ul>
 * <li>"ender" in the name: Ender Reverb (struck targets are teleported about), stronger from diamond level.</li>
 * <li>a fire word (blaze, fire, flame, infern, lava, magma, molten, nether): Fiery Self.</li>
 * <li>enchantability 18 or more (precious, magical metals): Intuit, 2 from 25.</li>
 * <li>speed well above its level (2 or more over Tetra's): Critical Strike.</li>
 * <li>durability well above its level (1.2 times or more): Stabilizing.</li>
 * <li>a soft metal (below iron's durability at iron level or under): Workable.</li>
 * </ul>
 * Energized, besides those, for energy tools (a material its own mod made unbreakable) and flux or energy metals: the tool holds Forge
 * Energy and spends it instead of durability ({@link EnergizedTools}). Second trait, the first that fits: Unbreaking for a material its
 * own mod made unbreakable, Stun for storm words, Backstab
 * for shadow words, Crushing for a heavy material (damage above its level, speed at or below), Armor Penetration for a netherite-level
 * metal at least as durable as netherite.
 *
 * <p>Textures: heavy materials use Tetra's {@code heavy} variant, precious ones (enchantability 18 or more) its {@code shiny} metal.
 */
final class TetraTuning {
    private TetraTuning() {}

    private static final Pattern FIRE = Pattern.compile(".*(blaze|fire|flame|infern|lava|magma|molten|nether|hellfire|ember).*");
    private static final Pattern STORM = Pattern.compile(".*(thunder|storm|lightning|electr|volt|spark|shock).*");
    private static final Pattern ENERGY = Pattern.compile(".*(flux|energ|charged|powered).*");
    private static final Pattern SHADOW = Pattern.compile(".*(shadow|dark|sculk|night|umbra|shade|dusk|void).*");

    private record Anchor(float damage, int uses, float speed) {}

    private static Anchor anchor(String category, String level) {
        // Tetra's stones: stone 4 / 131 / 4, blackstone (iron) 4.5 / 500 / 5, obsidian (diamond) 6 / 580 / 9
        if (category.equals("stone")) return switch (level) {
            case "wood", "gold", "stone" -> new Anchor(4.0F, 131, 4.0F);
            case "iron" -> new Anchor(4.5F, 500, 5.0F);
            case "diamond" -> new Anchor(6.0F, 580, 9.0F);
            default -> new Anchor(7.0F, 800, 10.0F);
        };
        return switch (level) {
            case "wood", "gold" -> new Anchor(3.0F, 59, 4.0F);
            case "stone" -> new Anchor(4.0F, 131, 4.0F);
            case "iron" -> new Anchor(5.0F, 250, 6.0F);
            case "diamond" -> new Anchor(6.0F, 1561, 8.0F);
            default -> new Anchor(7.24F, 2031, 9.0F);
        };
    }

    /** Rebalances the generated material, adds its traits and picks its texture variant. */
    static void apply(String name, MetalCatalog.Stats s, String category, java.util.Map<String, String> traits, JsonObject o) {
        Anchor a = anchor(category, s.level());
        // mod materials are meant to be worth the trip: a little above Tetra's own of the same level (more uses, half a point of
        // damage, a step of speed). Only end-game (netherite-level) materials may go far past Tetra's best.
        boolean endgame = s.level().equals("netherite");
        int uses = Math.round(clamp(s.uses() * 1.25F, a.uses * 0.75F, a.uses * (endgame ? 4.0F : 1.5F)));
        float damage = clamp(s.damage() + 3.5F, a.damage - 1.0F, a.damage + (endgame ? 3.5F : 1.0F));
        float speed = clamp(s.speed() + 1.0F, a.speed - 1.0F, a.speed + (endgame ? 10.0F : 3.0F));
        o.addProperty("primary", round(damage));
        o.addProperty("durability", Math.max(1, uses));
        o.addProperty("toolEfficiency", round(speed));

        String n = name.toLowerCase(Locale.ROOT);
        boolean high = s.level().equals("diamond") || endgame;
        boolean heavy = s.damage() + 3.0F >= a.damage + 1.0F && s.speed() <= a.speed;
        boolean precious = s.enchantability() >= 18;
        JsonObject effects = new JsonObject();
        JsonObject improvements = new JsonObject();
        if (n.contains("ender")) {
            pair(effects, "enderReverb", endgame ? 8 : high ? 6 : 4, 0.3F);
        } else if (FIRE.matcher(n).matches()) {
            pair(effects, "fierySelf", endgame ? 4 : high ? 3 : 2, 0.1F);
        } else if (precious) {
            effects.addProperty("intuit", s.enchantability() >= 25 ? 2 : 1);
        } else if (s.speed() >= a.speed + 2.0F) {
            pair(effects, "criticalStrike", endgame ? 30 : high ? 20 : 10, high ? 2.0F : 1.5F);
        } else if (s.uses() >= a.uses * 1.2F) {
            effects.addProperty("stabilizing", endgame ? 25 : high ? 15 : 10);
        } else if (s.uses() < 250 && !high) {
            improvements.addProperty("workable", 1);
        }
        if (s.source().contains("unbreakable")) {
            effects.addProperty("unbreaking", 1);
        } else if (STORM.matcher(n).matches()) {
            pair(effects, "stun", endgame ? 25 : 15, 2.0F);
        } else if (SHADOW.matcher(n).matches()) {
            effects.addProperty("backstab", endgame ? 5 : 3);
        } else if (heavy) {
            effects.addProperty("crushing", endgame ? 4 : 2);
        } else if (s.level().equals("netherite") && s.uses() >= a.uses && !category.equals("stone")) {
            effects.addProperty("armorPenetration", 25);
        }
        // energy tools (their own mod made them unbreakable because energy paid their wear) and flux or energy metals hold Forge Energy
        if (s.source().contains("unbreakable") || ENERGY.matcher(n).matches()) {
            effects.addProperty(EnergizedTools.EFFECT, endgame ? 2 : 1);
        }
        personal(n, traits, endgame, s, a, effects, o);
        if (effects.size() > 0) o.add("effects", effects);
        if (improvements.size() > 0) o.add("improvements", improvements);

        JsonArray textures = new JsonArray();
        String[] variant = switch (category) {
            case "stone" -> heavy ? new String[] {"heavy", "grainy", "crude", "default"} : new String[] {"grainy", "crude", "default"};
            case "gem" -> new String[] {"shiny", "crude"};
            default -> heavy ? new String[] {"heavy", "metal", "default"}
                    : precious ? new String[] {"shiny", "metal", "default"} : new String[] {"metal", "default"};
        };
        for (String t : variant) textures.add(t);
        o.add("textures", textures);
    }

    private static final Pattern FROST = Pattern.compile("(.*_)?ice(_.*)?|.*(frost|cryo|gelid|glacial|frozen).*");
    private static final Pattern RADIANT = Pattern.compile(".*(uranium|plutonium|thorium).*");
    private static final Pattern HOLY = Pattern.compile(".*(silver|holy|blessed).*");
    private static final Pattern BLOOD = Pattern.compile(".*(blood|vampir).*");

    /**
     * The material's own traits beyond Tetra's stock rules ({@link TetraTraits} implements them), from its data: Tinkers' reinforced
     * (Unbreaking), stonebound (Stonebound: mines faster as it wears; negative: Jagged, hits harder as it wears) and ability (Writable and
     * Thaumic gave an extra modifier, here an extra point of integrity; Tasty: Satiating; Holy: Smiting); the word families of its name; and
     * what its source mod adds to its own material ({@link SourceSpecials}). A material with none of these keeps only the stat rules above.
     */
    private static void personal(String n, java.util.Map<String, String> traits, boolean endgame, MetalCatalog.Stats s, Anchor a,
            JsonObject effects, JsonObject o) {
        int lv = endgame ? 2 : 1;
        if (traits != null) {
            int reinforced = intOf(traits.get("reinforced"));
            if (reinforced > 0 && !effects.has("unbreaking")) effects.addProperty("unbreaking", Math.min(3, reinforced));
            float stonebound = floatOf(traits.get("stonebound"));
            if (stonebound > 0) effects.addProperty(TetraTraits.STONEBOUND, Math.max(1, Math.round(stonebound)));
            else if (stonebound < 0) effects.addProperty(TetraTraits.JAGGED, Math.max(1, Math.round(-stonebound)));
            String ability = traits.getOrDefault("ability", "").toLowerCase(Locale.ROOT);
            if (ability.contains("writable") || ability.contains("thaumic")) {
                o.addProperty("integrityGain", (o.has("integrityGain") ? o.get("integrityGain").getAsInt() : 0) + 1);
            }
            if (ability.contains("tasty")) effects.addProperty("satiating", 1);
            if (ability.contains("holy")) effects.addProperty(TetraTraits.SMITING, lv);
        }
        // only words with one clear meaning: anything else stays without a name trait
        String key = FROST.matcher(n).matches() ? TetraTraits.FROSTBITE : RADIANT.matcher(n).matches() ? TetraTraits.IRRADIATED
                : HOLY.matcher(n).matches() ? TetraTraits.SMITING : BLOOD.matcher(n).matches() ? TetraTraits.VAMPIRIC : null;
        if (key != null && !effects.has(key)) effects.addProperty(key, lv);
        SourceSpecials.apply(n, traits, effects);
    }

    private static int intOf(String v) {
        try {
            return v == null ? 0 : Math.round(Float.parseFloat(v));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static float floatOf(String v) {
        try {
            return v == null ? 0 : Float.parseFloat(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** A gem's socket (as Tetra's socket_diamond, socket_emerald): the gem's own first effect, else extra attack damage as a diamond socket. */
    static JsonObject socket(JsonObject gem, String name, String hex, boolean high) {
        JsonObject o = new JsonObject();
        o.addProperty("key", "socket_" + name);
        o.addProperty("hidden", true);
        o.addProperty("category", "socket");
        o.addProperty("primary", 0);
        o.addProperty("secondary", 0);
        o.addProperty("tertiary", 0);
        o.addProperty("durability", high ? 512 : 64);
        o.addProperty("integrityCost", 1);
        o.addProperty("integrityGain", 0);
        o.addProperty("magicCapacity", 0);
        o.addProperty("toolLevel", 0);
        o.addProperty("toolEfficiency", 0);
        JsonObject gemEffects = gem.has("effects") ? gem.getAsJsonObject("effects") : null;
        if (gemEffects != null && gemEffects.size() > 0) {
            var first = gemEffects.entrySet().iterator().next();
            JsonObject e = new JsonObject();
            e.add(first.getKey(), first.getValue().deepCopy());
            o.add("effects", e);
        } else {
            JsonObject attr = new JsonObject();
            attr.addProperty("**generic.attack_damage", high ? 0.15F : 0.1F);
            o.add("attributes", attr);
        }
        JsonObject tints = new JsonObject();
        tints.addProperty("glyph", hex);
        tints.addProperty("texture", hex);
        o.add("tints", tints);
        JsonArray textures = new JsonArray();
        textures.add("default");
        o.add("textures", textures);
        o.addProperty("experienceCost", high ? 5 : 2);
        o.add("material", gem.get("material").deepCopy());
        return o;
    }

    private static void pair(JsonObject group, String key, float level, float strength) {
        JsonArray pair = new JsonArray();
        pair.add(level);
        pair.add(strength);
        group.add(key, pair);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float round(float v) {
        return Math.round(v * 100.0F) / 100.0F;
    }
}
