package org.kylebeep.legacyconnector.compat.backport;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixin.EndDragonFightAccessor;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Saved mobs and other entities of the copies become the game's, with their data (keys read from the mod's {@code writeEntityToNBT} and the game's
 * {@code readAdditionalSaveData}). Only a type its mod does not register any more is converted: one the pack keeps on stays the mod's.
 */
public final class BackportEntities {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/BackportWorlds");
    private static final String MOD = "etfuturum:";
    /** The entities by the mod's name and the game's. */
    static final Map<String, String> TYPES = Map.ofEntries(Map.entry("rabbit", "rabbit"), Map.entry("wooden_armorstand", "armor_stand"), Map.entry("endermite", "endermite"),
            Map.entry("tipped_arrow", "arrow"), Map.entry("husk", "husk"), Map.entry("stray", "stray"), Map.entry("lingering_potion", "potion"),
            Map.entry("lingering_effect", "area_effect_cloud"), Map.entry("villager_zombie", "zombie_villager"), Map.entry("end_crystal", "end_crystal"),
            Map.entry("ender_dragon", "ender_dragon"), Map.entry("snow_golem", "snow_golem"), Map.entry("brown_mooshroom", "mooshroom"), Map.entry("new_boat", "boat"),
            Map.entry("chest_boat", "chest_boat"), Map.entry("shulker", "shulker"), Map.entry("shulker_candy", "shulker_bullet"),
            Map.entry("boosting_firework_rocket", "firework_rocket"), Map.entry("bee", "bee"),
            Map.entry("fox", "fox"));
    /** The attributes 1.7.10 had: their values are the mob's own. The others are only the defaults of the layer's host, not those of the game's mob. */
    private static final Set<String> ATTRIBUTES = Set.of("minecraft:generic.max_health", "minecraft:generic.follow_range", "minecraft:generic.knockback_resistance",
            "minecraft:generic.movement_speed", "minecraft:generic.attack_damage");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private BackportEntities() {}

    /** A saved entity the game is about to make in {@code level}, with everything it holds and carries. */
    public static void creating(CompoundTag tag, Level level) {
        if (!BackportWorlds.active()) return;
        boolean dragon = tag.getStringOr("id", "").equals(MOD + "ender_dragon");
        BackportItems.walk(tag, level.registryAccess());
        if (dragon && level instanceof ServerLevel server && org.kylebeep.legacyconnector.core.OldNbt.hasUuid(tag, "UUID") && tag.getStringOr("id", "").equals("minecraft:ender_dragon")) {
            UUID uuid = org.kylebeep.legacyconnector.core.OldNbt.uuid(tag, "UUID");
            server.getServer().execute(() -> joinFight(server, uuid));
        }
    }

    /** Only the id (a spawner asks for the type before it makes the entity). */
    public static String id(String id) {
        if (!id.startsWith(MOD) || !BackportWorlds.active() || BackportItems.registered(id)) return id;
        String to = TYPES.get(id.substring(MOD.length()));
        return to == null ? id : "minecraft:" + to;
    }

    /**
     * The mod's dragon had its own boss bar and was no part of a fight. The game's is one: with a fight that is over it becomes that fight's dragon, as after
     * the game's own ritual. A fight that still has a dragon keeps that one.
     */
    private static void joinFight(ServerLevel level, UUID dragon) {
        if (!(level.getDragonFight() instanceof EndDragonFightAccessor fight) || !fight.legacyconnector$dragonKilled()) return;
        fight.legacyconnector$dragonUUID(dragon);
        fight.legacyconnector$dragonKilled(false);
    }

    /** Rewrites the entity {@code c}; what it holds in the game's form is converted already. */
    static boolean convert(CompoundTag c, String id, HolderLookup.Provider registries) {
        if (!id.startsWith(MOD) || BackportItems.registered(id)) return false;
        String name = id.substring(MOD.length());
        if (name.equals("new_boat_seat")) return seat(c);
        String to = TYPES.get(name);
        if (to == null) return false;
        c.putString("id", "minecraft:" + to);
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, "attributes", Tag.TAG_LIST)) {
            ListTag kept = new ListTag();
            for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(c, "attributes", Tag.TAG_COMPOUND)) if (ATTRIBUTES.contains(((CompoundTag) t).getStringOr("id", ""))) kept.add(t);
            c.put("attributes", kept);
        }
        if (!c.contains("Air")) return true; // a spawner's or a command's: only the type, or the game's own keys
        switch (name) {
            case "bee" -> {
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, "HivePos", Tag.TAG_COMPOUND)) c.put("hive_pos", NbtUtils.writeBlockPos(BackportTiles.position(c.getCompoundOrEmpty("HivePos"))));
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, "FlowerPos", Tag.TAG_COMPOUND)) c.put("flower_pos", NbtUtils.writeBlockPos(BackportTiles.position(c.getCompoundOrEmpty("FlowerPos"))));
                c.putInt("AngerTime", c.getIntOr("Anger", 0));
                try {
                    if (!c.getStringOr("HurtBy", "").isEmpty()) org.kylebeep.legacyconnector.core.OldNbt.putUuid(c, "AngryAt", UUID.fromString(c.getStringOr("HurtBy", "")));
                } catch (IllegalArgumentException e) {
                    // nobody
                }
                remove(c, "HivePos", "FlowerPos", "Anger", "HurtBy", "HasNoGravity");
            }
            case "fox" -> { // the other keys are the game's; whom it trusts was text
                ListTag trusted = new ListTag();
                for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(c, "Trusted", Tag.TAG_STRING)) {
                    try {
                        trusted.add(org.kylebeep.legacyconnector.core.OldNbt.uuidTag(UUID.fromString(org.kylebeep.legacyconnector.core.OldNbt.string(t))));
                    } catch (IllegalArgumentException e) {
                        // nobody
                    }
                }
                c.put("Trusted", trusted);
                remove(c, "FollowOwner");
            }
            case "villager_zombie" -> {
                VillagerProfession job = VillagerBridge.professionOf(c.getIntOr("VillagerType", 0));
                CompoundTag data = new CompoundTag();
                data.putString("type", "minecraft:plains");
                data.putString("profession", BuiltInRegistries.VILLAGER_PROFESSION.getKey(job == null ? VillagerProfession.NONE : job).toString());
                data.putInt("level", 1);
                c.put("VillagerData", data);
                remove(c, "VillagerType");
            }
            case "brown_mooshroom" -> {
                c.putString("Type", "brown");
                CompoundTag own = c.getCompoundOrEmpty("NeoForgeData");
                var effect = PotionBridge.effectOrNull(own.getByteOr("EffectId", (byte) 0) & 255);
                if (effect != null && own.getByteOr("EffectId", (byte) 0) != 0) {
                    CompoundTag stew = new CompoundTag();
                    stew.putString("id", effect.unwrapKey().orElseThrow().identifier().toString());
                    stew.putInt("duration", own.getIntOr("EffectDuration", 0));
                    ListTag list = new ListTag();
                    list.add(stew);
                    c.put("stew_effects", list);
                }
                remove(own, "EffectId", "EffectDuration");
            }
            case "snow_golem" -> {
                c.putBoolean("Pumpkin", c.getBooleanOr("HasPumpkin", false));
                remove(c, "HasPumpkin");
            }
            case "new_boat", "chest_boat" -> boat(c, registries);
            case "tipped_arrow" -> {
                CompoundTag arrow = BackportTiles.item(c.getCompoundOrEmpty("Potion"), registries);
                if (arrow != null) c.put("item", arrow);
                remove(c, "Potion");
            }
            case "lingering_potion" -> {
                CompoundTag potion = BackportTiles.item(c.getCompoundOrEmpty("Potion"), registries);
                if (potion != null) c.put("Item", potion);
                remove(c, "Potion");
            }
            case "lingering_effect" -> cloud(c, registries);
            case "shulker_candy" -> {
                for (String key : new String[] {"Owner", "Target"}) {
                    if (!org.kylebeep.legacyconnector.core.OldNbt.contains(c, key, Tag.TAG_COMPOUND)) continue;
                    CompoundTag who = c.getCompoundOrEmpty(key);
                    org.kylebeep.legacyconnector.core.OldNbt.putUuid(c, key, new UUID(who.getLongOr("M", 0L), who.getLongOr("L", 0L)));
                }
            }
            case "boosting_firework_rocket" -> {
                CompoundTag rocket = org.kylebeep.legacyconnector.core.OldNbt.contains(c, "FireworksItem", Tag.TAG_COMPOUND) ? BackportTiles.item(c.getCompoundOrEmpty("FireworksItem"), registries) : null;
                if (rocket != null) c.put("FireworksItem", rocket);
            }
            default -> {
                // the same keys in both: rabbit, endermite, husk, stray, shulker, armour stand, crystal, dragon
            }
        }
        return true;
    }

    private static void remove(CompoundTag c, String... keys) {
        for (String key : keys) c.remove(key);
    }

    /** The second place of a boat was an entity of its own; whoever sat there is kept, the seat is part of the game's boat. */
    private static boolean seat(CompoundTag c) {
        ListTag riders = org.kylebeep.legacyconnector.core.OldNbt.list(c, "Passengers", Tag.TAG_COMPOUND);
        if (riders.isEmpty()) return false;
        CompoundTag rider = riders.getCompoundOrEmpty(0);
        for (String key : java.util.List.copyOf(c.keySet())) c.remove(key);
        c.merge(rider);
        return true;
    }

    private static void boat(CompoundTag c, HolderLookup.Provider registries) {
        String domain = c.contains("Domain") ? c.getStringOr("Domain", "") : "minecraft", type = c.getStringOr("Type", "");
        if (!domain.equals("minecraft") && LOGGED.add(domain + ":" + type)) LOG.warn("There is no boat of {}:{} in this version: it is an oak boat now", domain, type);
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, "Items", Tag.TAG_LIST)) c.put("Items", BackportTiles.items(org.kylebeep.legacyconnector.core.OldNbt.list(c, "Items", Tag.TAG_COMPOUND), registries));
        remove(c, "Domain", "Seat");
    }

    /** The mod's cloud lasted 600 ticks and shrank with them from 3 blocks to nothing; every use took 100 of them, half a block. */
    private static void cloud(CompoundTag c, HolderLookup.Provider registries) {
        int ticks = Mth.clamp(c.getIntOr("Ticks", 0), 0, 600);
        CompoundTag potion = BackportTiles.item(c.getCompoundOrEmpty("Potion"), registries);
        c.putInt("Age", ticks);
        c.putInt("Duration", 600);
        c.putInt("WaitTime", 0);
        c.putInt("ReapplicationDelay", 20);
        c.putFloat("Radius", 3F * (600 - ticks) / 600);
        c.putFloat("RadiusOnUse", -0.5F);
        c.putFloat("RadiusPerTick", -3F / 600);
        CompoundTag contents = potion == null ? new CompoundTag() : potion.getCompoundOrEmpty("components").getCompoundOrEmpty("minecraft:potion_contents");
        if (c.getIntOr("colorOverride", 0) > 0) contents.putInt("custom_color", c.getIntOr("colorOverride", 0));
        if (!contents.isEmpty() && PotionContents.CODEC.parse(NbtOps.INSTANCE, contents).isSuccess()) c.put("potion_contents", contents);
        remove(c, "Potion", "Ticks", "colorOverride");
    }
}
