package org.kylebeep.legacyconnector.v1_20_1;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * Registry ids Forge 1.20.1 had that 1.21.1 renamed or dropped, kept answering the way Forge's registrations answered them. The data converter rewrites
 * these ids in the JSON it understands; a mod's own codec (a gem file, a config, a command) still names the Forge id, and Forge resolved it.
 * <ul>
 * <li>Forge's attributes ({@code forge:entity_reach}, {@code forge:block_reach}, {@code forge:step_height_addition}, {@code forge:swim_speed},
 * {@code forge:entity_gravity}, {@code forge:nametag_distance}): aliases of the vanilla / NeoForge attribute that took their place.</li>
 * <li>Forge's loot condition {@code forge:loot_table_id}: an alias of NeoForge's.</li>
 * <li>Forge's NBT ingredients ({@code forge:nbt}, {@code forge:partial_nbt}, and the {@code neoforge:} spelling the id mapping writes): ingredient
 * types of the layer, decoded as the data converter decodes them ({@link MiscCompat#legacyNbtIngredient}, a data component ingredient), so the
 * decoded ingredient is a NeoForge one and encodes and syncs as such.</li>
 * </ul>
 * <p>The same for vanilla's own ids that a version after 1.13.2 renamed ({@link #VANILLA}): Forge and the game resolved them in the version the mod was made
 * for, in recipes, loot, tags and a lookup by name alike. 1.13.2's {@code minecraft:stone_slab} (today's smooth stone slab) is not among them: the name is
 * another block's now.
 * Aliases resolve only names the registry does not hold, so a mod that registers one of these names itself keeps it.
 */
public final class ForgeIds1201 {
    private ForgeIds1201() {}

    static final Map<String, String> ATTRIBUTES = Map.of(
            "forge:step_height_addition", org.kylebeep.legacyconnector.v1_20_1.migrate.StepHeightAddition1201.ID,
            "forge:entity_gravity", "minecraft:generic.gravity",
            "forge:swim_speed", "neoforge:swim_speed",
            "forge:block_reach", "minecraft:player.block_interaction_range",
            "forge:entity_reach", "minecraft:player.entity_interaction_range",
            // the names of the two reach attributes up to 1.19.2
            "forge:reach_distance", "minecraft:player.block_interaction_range",
            "forge:attack_range", "minecraft:player.entity_interaction_range",
            "forge:nametag_distance", "neoforge:nametag_distance",
            // 1.20.1's horse-only jump attribute is the generic one in 1.21.1
            "minecraft:horse.jump_strength", "minecraft:generic.jump_strength");

    static final Map<String, String> LOOT_CONDITIONS = Map.of("forge:loot_table_id", "neoforge:loot_table_id",
            "forge:can_tool_perform_action", "neoforge:can_item_perform_ability");

    /** Vanilla's renamed ids, by registry: the old path and the 1.21.1 one. */
    static final Map<net.minecraft.resources.ResourceKey<? extends Registry<?>>, Map<String, String>> VANILLA = Map.of(
            net.minecraft.core.registries.Registries.BLOCK, Map.of("grass", "short_grass", "grass_path", "dirt_path", "sign", "oak_sign", "wall_sign", "oak_wall_sign"),
            net.minecraft.core.registries.Registries.ITEM, Map.of("grass", "short_grass", "grass_path", "dirt_path", "sign", "oak_sign", "scute", "turtle_scute",
                    "rose_red", "red_dye", "dandelion_yellow", "yellow_dye", "cactus_green", "green_dye", "zombie_pigman_spawn_egg", "zombified_piglin_spawn_egg"),
            net.minecraft.core.registries.Registries.ENTITY_TYPE, Map.of("zombie_pigman", "zombified_piglin"),
            net.minecraft.core.registries.Registries.SOUND_EVENT, Map.of("entity.zombie_pigman.ambient", "entity.zombified_piglin.ambient",
                    "entity.zombie_pigman.angry", "entity.zombified_piglin.angry", "entity.zombie_pigman.death", "entity.zombified_piglin.death",
                    "entity.zombie_pigman.hurt", "entity.zombified_piglin.hurt"),
            net.minecraft.core.registries.Registries.CUSTOM_STAT, Map.of("play_one_minute", "play_time"));

    static final Identifier STRICT_NBT = Identifier.fromNamespaceAndPath("legacyconnector", "forge_nbt");
    static final Identifier PARTIAL_NBT = Identifier.fromNamespaceAndPath("legacyconnector", "forge_partial_nbt");
    static final Map<String, Identifier> INGREDIENTS = Map.of(
            "forge:nbt", STRICT_NBT, "neoforge:nbt", STRICT_NBT, "forge:strict_nbt", STRICT_NBT, "neoforge:strict_nbt", STRICT_NBT,
            "forge:partial_nbt", PARTIAL_NBT, "neoforge:partial_nbt", PARTIAL_NBT);

    static final IngredientType<ICustomIngredient> STRICT_TYPE = new IngredientType<>(nbtCodec("forge:nbt"));
    static final IngredientType<ICustomIngredient> PARTIAL_TYPE = new IngredientType<>(nbtCodec("forge:partial_nbt"));

    /** Mod bus listener. */
    public static void onRegister(RegisterEvent event) {
        aliasVanilla(event.getRegistryKey());
        if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, STRICT_NBT, () -> STRICT_TYPE);
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, PARTIAL_NBT, () -> PARTIAL_TYPE);
            for (var e : INGREDIENTS.entrySet()) alias(NeoForgeRegistries.INGREDIENT_TYPES, Identifier.parse(e.getKey()), e.getValue());
        } else if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.CONDITION_CODECS)) {
            event.register(NeoForgeRegistries.Keys.CONDITION_CODECS, Identifier.parse(org.kylebeep.legacyconnector.v1_20_1.migrate.ConditionsInOrder1201.ID),
                    () -> org.kylebeep.legacyconnector.v1_20_1.migrate.ConditionsInOrder1201.CODEC);
            if (net.neoforged.fml.ModList.get().isLoaded("fabric_resource_conditions_api_v1")) org.kylebeep.legacyconnector.fabric.v1_20_1.FabricConditions.registerInOrder();
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.ATTRIBUTE)) {
            aliasAttributes();
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_FUNCTION_TYPE)) {
            event.register(net.minecraft.core.registries.Registries.LOOT_FUNCTION_TYPE, Identifier.fromNamespaceAndPath("legacyconnector", "old_attributes"),
                    () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldAttributesLoot1201.TYPE);
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE)) {
            event.register(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE, Identifier.fromNamespaceAndPath("legacyconnector", "old_place"),
                    () -> org.kylebeep.legacyconnector.v1_18_2.migrate.OldPlace1182.TYPE);
            for (var e : LOOT_CONDITIONS.entrySet()) alias(BuiltInRegistries.LOOT_CONDITION_TYPE, Identifier.parse(e.getKey()), Identifier.parse(e.getValue()));
        }
    }

    static void aliasVanilla(net.minecraft.resources.ResourceKey<? extends Registry<?>> key) {
        Map<String, String> renamed = VANILLA.get(key);
        Registry<?> registry = renamed == null ? null : BuiltInRegistries.REGISTRY.getValue(key.identifier());
        if (registry == null) return;
        renamed.forEach((from, to) -> alias(registry, Identifier.withDefaultNamespace(from), Identifier.withDefaultNamespace(to)));
    }

    static void aliasAttributes() {
        for (var e : ATTRIBUTES.entrySet()) alias(BuiltInRegistries.ATTRIBUTE, Identifier.parse(e.getKey()), Identifier.parse(e.getValue()));
    }

    private static void alias(Registry<?> registry, Identifier from, Identifier to) {
        try {
            registry.addAlias(from, to);
        } catch (IllegalArgumentException e) {
            // another mod already aliased the name elsewhere: its mapping stands
        }
    }

    /**
     * A map codec that reads Forge's NBT ingredient fields ({@code item} or {@code items}, {@code nbt}) as the given Forge type. The ingredient it makes
     * is NeoForge's own (its type is NeoForge's), so this codec is never asked to encode.
     */
    static MapCodec<ICustomIngredient> nbtCodec(String forgeType) {
        return new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of("item", "items", "nbt").map(ops::createString);
            }

            @Override
            public <T> DataResult<ICustomIngredient> decode(DynamicOps<T> ops, MapLike<T> input) {
                try {
                    JsonObject json = new JsonObject();
                    input.entries().forEach(p -> {
                        String key = ops.getStringValue(p.getFirst()).result().orElse(null);
                        if (key != null && !key.equals("type")) json.add(key, ops.convertTo(JsonOps.INSTANCE, p.getSecond()));
                    });
                    json.addProperty("type", forgeType);
                    var ingredient = MiscCompat.legacyNbtIngredient((JsonElement) json);
                    ICustomIngredient custom = ingredient == null ? null : ingredient.getCustomIngredient();
                    return custom == null ? DataResult.error(() -> "Not a Forge NBT ingredient: " + json) : DataResult.success(custom);
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "Forge NBT ingredient: " + e.getMessage());
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(ICustomIngredient value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return prefix.withErrorsFrom(DataResult.error(() -> "A Forge NBT ingredient is encoded as the NeoForge ingredient it became"));
            }
        };
    }
}
