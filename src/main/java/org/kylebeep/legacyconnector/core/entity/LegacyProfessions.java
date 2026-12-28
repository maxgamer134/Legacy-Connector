package org.kylebeep.legacyconnector.core.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the villager professions of legacy mods (every hosted version up to 1.12.2) have in common as modern professions. They declare no job site, so some
 * unemployed villagers take one when they first appear and their trades restock without a workplace; and their skin was the whole villager, which
 * becomes the clothes layer of the modern model.
 */
public final class LegacyProfessions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Villagers");
    /** A share of unemployed villagers become a modded profession when they first appear. */
    private static final float ADOPTION_CHANCE = 0.3F;

    private record Entry(Identifier key, Supplier<Identifier> skin, Supplier<Identifier> zombieSkin) {}

    private static final Map<VillagerProfession, Entry> ALL = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());
    private static boolean registered;

    private LegacyProfessions() {}

    /**
     * A registered profession of a legacy mod.
     *
     * @param skin the texture of its villagers, or null while the mod named none
     * @param zombieSkin the texture of its zombie villagers; null: they look like any other zombie villager
     */
    public static synchronized void add(VillagerProfession profession, Identifier key, Supplier<Identifier> skin, Supplier<Identifier> zombieSkin) {
        ALL.put(profession, new Entry(key, skin, zombieSkin));
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener(LegacyProfessions::onJoin);
        NeoForge.EVENT_BUS.addListener(LegacyProfessions::onVillagerTick);
        GeneratedPack.addContributor(LegacyProfessions::contribute);
    }

    public static boolean contains(VillagerProfession profession) {
        return profession != null && ALL.containsKey(profession);
    }

    /** Lets a villager whose profession legacy code chose keep it, the game's too: without a job site and without experience it would lose it again. */
    public static void keep(Villager villager) {
        if (villager.getVillagerData().getProfession() != VillagerProfession.NONE && villager.getVillagerXp() < 1) villager.setVillagerXp(1);
    }

    /** Whether villagers of the profession wear a legacy skin: the whole villager, for a model without the modern hat. */
    public static boolean wearsLegacySkin(VillagerProfession profession) {
        Entry e = profession == null ? null : ALL.get(profession);
        return e != null && e.skin().get() != null;
    }

    // ------------------------------------------------------------------ restocking

    /** Restocks per day of a villager at its job site (vanilla: two). */
    private static final long RESTOCK_PERIOD = 12000L;
    private static final String RESTOCK_KEY = "legacyconnector_restock";

    /**
     * A villager of a legacy profession has no job site to work at (legacy professions had none), so vanilla's "go to work and restock" never runs
     * and the offers stayed used up for good: its trades are restocked twice a day, as at a job site. Villagers of vanilla professions keep their own schedule.
     */
    private static void onVillagerTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (ALL.isEmpty() || !(event.getEntity() instanceof Villager villager) || villager.level().isClientSide() || villager.tickCount % 100 != 7) return;
        VillagerProfession profession = villager.getVillagerData().getProfession();
        if (profession == VillagerProfession.NONE || !ALL.containsKey(profession) || villager.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)) return;
        if (villager.offers == null) return; // nobody asked for its trades yet: asking here would make them (up to 1.12.2 only a player's click did)
        long slot = villager.level().getGameTime() / RESTOCK_PERIOD;
        var data = villager.getPersistentData();
        if (data.contains(RESTOCK_KEY) && data.getLongOr(RESTOCK_KEY, 0L) == slot) return;
        data.putLong(RESTOCK_KEY, slot);
        for (MerchantOffer offer : villager.getOffers()) offer.resetUses();
    }

    // ------------------------------------------------------------------ professions of new villagers

    private static void onJoin(EntityJoinLevelEvent event) {
        if (ALL.isEmpty() || event.loadedFromDisk() || event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Villager villager) || villager.isBaby()) return;
        if (villager.getVillagerData().getProfession() != VillagerProfession.NONE) return;
        if (villager.getRandom().nextFloat() >= ADOPTION_CHANCE) return;
        List<VillagerProfession> choices = new ArrayList<>(ALL.keySet());
        var profession = choices.get(villager.getRandom().nextInt(choices.size()));
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        // A villager without a job site and without experience loses its profession again.
        villager.setVillagerXp(1);
    }

    // ------------------------------------------------------------------ skins

    private static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES) return;
        for (Entry e : ALL.values()) {
            String folder = "assets/" + e.key().getNamespace() + "/textures/entity/";
            String file = "/profession/" + e.key().getPath() + ".png";
            Identifier skin = e.skin().get();
            if (skin != null) skin(out, folder + "villager" + file, skin);
            else out.put(folder + "villager" + file, LegacyProfessions::blank);
            Identifier zombie = e.zombieSkin() == null ? null : e.zombieSkin().get();
            // a profession without a layer of its own would be drawn with the missing texture
            if (zombie != null) skin(out, folder + "zombie_villager" + file, zombie);
            else out.put(folder + "zombie_villager" + file, LegacyProfessions::blank);
        }
    }

    private static void skin(Map<String, Supplier<byte[]>> out, String target, Identifier from) {
        out.put(target, () -> withoutHat(read(from)));
        // a legacy skin was the whole villager: the biome type's hat (the swamp's and taiga's hoods) is not drawn over it
        out.put(target + ".mcmeta", () -> "{\"villager\":{\"hat\":\"full\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** A layer that draws nothing. */
    private static byte[] blank() {
        try (var image = new com.mojang.blaze3d.platform.NativeImage(64, 64, true)) {
            return image.asByteArray();
        } catch (java.io.IOException | RuntimeException e) {
            return new byte[0];
        }
    }

    /**
     * The skin with the areas of the modern model's hat (a layer over the head) and hat brim cleared: the legacy villager model had neither, so a
     * skin may have anything there (often an opaque background), which drew a hat and covered the face.
     */
    static byte[] withoutHat(byte[] png) {
        if (png.length == 0) return png;
        try (com.mojang.blaze3d.platform.NativeImage image = com.mojang.blaze3d.platform.NativeImage.read(png)) {
            int scale = Math.max(1, image.getWidth() / 64);
            clear(image, 32 * scale, 0, 64 * scale, 18 * scale);   // hat: texture offset 32,0, box 8x10x8
            clear(image, 30 * scale, 47 * scale, 64 * scale, 64 * scale); // hat brim: texture offset 30,47, box 16x16x1
            return image.asByteArray();
        } catch (java.io.IOException | RuntimeException e) {
            LOG.debug("Villager skin left as it is: {}", e.toString());
            return png;
        }
    }

    private static void clear(com.mojang.blaze3d.platform.NativeImage image, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < Math.min(y1, image.getHeight()); y++) {
            for (int x = x0; x < Math.min(x1, image.getWidth()); x++) image.setPixelABGR(x, y, 0);
        }
    }

    private static byte[] read(Identifier location) {
        try {
            var found = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(location);
            if (found.isPresent()) {
                try (var in = found.get().open()) {
                    return in.readAllBytes();
                }
            }
        } catch (Exception | LinkageError e) {
            LOG.debug("Villager skin {} not readable yet: {}", location, e.toString());
        }
        return new byte[0];
    }
}
