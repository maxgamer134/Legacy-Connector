package org.kylebeep.legacyconnector.v1_20_1;

import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Registry ids Forge 1.20.1 had that 1.21.1 renamed or dropped, kept answering the way Forge's registrations answered them. The data converter rewrites
 * these ids in the JSON it understands; a mod's own codec (a gem file, a config, a command) still names the Forge id, and Forge resolved it.
 * <ul>
 * <li>Forge's attributes ({@code forge:entity_reach}, {@code forge:block_reach}, {@code forge:step_height_addition}, {@code forge:swim_speed},
 * {@code forge:entity_gravity}, {@code forge:nametag_distance}): aliases of the vanilla / NeoForge attribute that took their place.</li>
 * <li>Forge's loot condition {@code forge:loot_table_id}: an alias of NeoForge's.</li>
 * <li>Forge's NBT ingredients ({@code forge:nbt}, {@code forge:partial_nbt}, and the {@code neoforge:} spelling the id mapping writes): ingredient
 * types of the layer with Forge's own tests ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.PartialNbtIngredient1201},
 * {@link org.kylebeep.legacyconnector.v1_20_1.migrate.StrictNbtIngredient1201}).</li>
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

    static final ResourceLocation STRICT_NBT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge_nbt");
    static final ResourceLocation PARTIAL_NBT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge_partial_nbt");
    static final Map<String, ResourceLocation> INGREDIENTS = Map.of(
            "forge:nbt", STRICT_NBT, "neoforge:nbt", STRICT_NBT, "forge:strict_nbt", STRICT_NBT, "neoforge:strict_nbt", STRICT_NBT,
            "forge:partial_nbt", PARTIAL_NBT, "neoforge:partial_nbt", PARTIAL_NBT);

    static final IngredientType<?> STRICT_TYPE = org.kylebeep.legacyconnector.v1_20_1.migrate.StrictNbtIngredient1201.TYPE;
    static final IngredientType<?> PARTIAL_TYPE = org.kylebeep.legacyconnector.v1_20_1.migrate.PartialNbtIngredient1201.TYPE;

    /**
     * Mod bus listener, with or without a 1.20.1 mod: the types the data converter writes. It also converts the recipes of a copied 1.20.1 {@code kubejs}
     * folder, which needs no old mod, and there a recipe with one of these types was refused as unknown.
     */
    public static void onRegisterTypes(RegisterEvent event) {
        if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, STRICT_NBT, () -> STRICT_TYPE);
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, PARTIAL_NBT, () -> PARTIAL_TYPE);
            for (var e : INGREDIENTS.entrySet()) alias(NeoForgeRegistries.INGREDIENT_TYPES, ResourceLocation.parse(e.getKey()), e.getValue());
        } else if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.FLUID_INGREDIENT_TYPES)) {
            event.register(NeoForgeRegistries.Keys.FLUID_INGREDIENT_TYPES, org.kylebeep.legacyconnector.v1_20_1.migrate.OldFluidData1201.ID,
                    () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldFluidData1201.Type.TYPE);
        } else if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.CONDITION_CODECS)) {
            event.register(NeoForgeRegistries.Keys.CONDITION_CODECS, ResourceLocation.parse(org.kylebeep.legacyconnector.v1_20_1.migrate.ConditionsInOrder1201.ID),
                    () -> org.kylebeep.legacyconnector.v1_20_1.migrate.ConditionsInOrder1201.CODEC);
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_FUNCTION_TYPE)) {
            event.register(net.minecraft.core.registries.Registries.LOOT_FUNCTION_TYPE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_attributes"),
                    () -> org.kylebeep.legacyconnector.v1_20_1.migrate.OldAttributesLoot1201.TYPE);
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE)) {
            event.register(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_place"),
                    () -> org.kylebeep.legacyconnector.v1_18_2.migrate.OldPlace1182.TYPE);
            event.register(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "entity_has_properties"),
                    () -> org.kylebeep.legacyconnector.v1_13_2.migrate.HasProperties1132.TYPE);
        }
    }

    /** Mod bus listener with a hosted mod: the old names mods look up. */
    public static void onRegister(RegisterEvent event) {
        aliasVanilla(event.getRegistryKey());
        if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.CONDITION_CODECS)) {
            if (net.neoforged.fml.ModList.get().isLoaded("fabric_resource_conditions_api_v1")) org.kylebeep.legacyconnector.fabric.v1_20_1.FabricConditions.registerInOrder();
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.ATTRIBUTE)) {
            aliasAttributes();
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE)) {
            for (var e : LOOT_CONDITIONS.entrySet()) alias(BuiltInRegistries.LOOT_CONDITION_TYPE, ResourceLocation.parse(e.getKey()), ResourceLocation.parse(e.getValue()));
        }
    }

    static void aliasVanilla(net.minecraft.resources.ResourceKey<? extends Registry<?>> key) {
        Map<String, String> renamed = VANILLA.get(key);
        Registry<?> registry = renamed == null ? null : BuiltInRegistries.REGISTRY.get(key.location());
        if (registry == null) return;
        renamed.forEach((from, to) -> alias(registry, ResourceLocation.withDefaultNamespace(from), ResourceLocation.withDefaultNamespace(to)));
    }

    static void aliasAttributes() {
        for (var e : ATTRIBUTES.entrySet()) alias(BuiltInRegistries.ATTRIBUTE, ResourceLocation.parse(e.getKey()), ResourceLocation.parse(e.getValue()));
    }

    private static void alias(Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        try {
            registry.addAlias(from, to);
        } catch (IllegalArgumentException e) {
            // another mod already aliased the name elsewhere: its mapping stands
        }
    }
}
