package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.MissingContent;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/**
 * Entities and potions a mod registered under a name without its own namespace: {@code new ResourceLocation("EntityB_Bullet")} is
 * {@code minecraft:entityb_bullet}, and Forge took it (GVCLib and GVCReversion2 name all their entities so, #785). The legacy registry keeps that name; the
 * modern type gets the id of the mod that registers it, so it is not taken for one of the game's, and the old name is an alias of it for saved worlds,
 * spawners and commands.
 *
 * <p>Only names 1.12.2 itself did not have: {@code minecraft:zombie} stays the game's zombie, and a mod's class registered under it has a type without an alias. When two mods use the
 * same name, each mob has a type of its own; the name belongs to the later one, as in Forge's registry.
 */
public final class GameNamed1122 {
    private GameNamed1122() {}

    /** The namespace of the modern id: the name's own, or for {@code minecraft} the mod that is loading. */
    public static String owner(String namespace, String activeMod) {
        if (!"minecraft".equals(namespace)) return UnitIds1122.modernModId(namespace);
        return activeMod == null || "minecraft".equals(activeMod) ? "legacyconnector" : UnitIds1122.modernModId(activeMod);
    }

    /** When all mods have loaded: the name of each entity, potion and potion type of the legacy registry leads to its modern type. */
    public static void aliases() {
        for (var entry : Registries1122.ENTITIES.getValues()) {
            var name = entry.getRegistryName();
            // (a mob of 1.12.2's under its own name stays the game's for saved worlds and commands, also one a mod replaced)
            boolean games = name != null && "minecraft".equals(name.getNamespace()) && Registries1122.isVanillaEntity(name.getPath());
            var info = name == null || games || !entry.mcc$ofMod() ? null : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(entry.getEntityClass());
            if (info != null) alias(BuiltInRegistries.ENTITY_TYPE, name.getNamespace(), Ids.normalizePath(name.getPath()).replace('/', '_'), info.id());
        }
        for (var potion : Registries1122.POTIONS.getValues()) {
            var name = potion.getRegistryName();
            if (name == null || !"minecraft".equals(name.getNamespace()) || Registries1122.POTIONS.mcc$gameHas(name.getPath())) continue;
            var holder = org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.holder(potion);
            if (holder != null) holder.unwrapKey().ifPresent(key -> alias(BuiltInRegistries.MOB_EFFECT, "minecraft", Ids.normalizePath(name.getPath()).replace('/', '_'), key.location()));
        }
        for (Object o : Registries1122.POTION_TYPES.getValues()) {
            var holder = o instanceof legacyconnector.v1_12_2.net.minecraft.potion.PotionType t ? org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.holder(t) : null;
            if (holder == null) continue;
            var name = ((legacyconnector.v1_12_2.net.minecraft.potion.PotionType) o).getRegistryName();
            holder.unwrapKey().ifPresent(key -> alias(BuiltInRegistries.POTION, name.getNamespace(), Ids.normalizePath(name.getPath()).replace('/', '_'), key.location()));
        }
    }

    /** The name the mod gave the type {@code id} answers too, unless the modern game has something of its own there. */
    static void alias(Registry<?> registry, String namespace, String path, ResourceLocation id) {
        if ("minecraft".equals(namespace)) MissingContent.alias(registry, ResourceLocation.withDefaultNamespace(path), id);
    }
}
