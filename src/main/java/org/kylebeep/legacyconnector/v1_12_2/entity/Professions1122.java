package org.kylebeep.legacyconnector.v1_12_2.entity;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.kylebeep.legacyconnector.core.entity.LegacyProfessions;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.slf4j.LoggerFactory;

/**
 * The villager professions 1.8.9 to 1.12.2 mods register become modern ones under the same id, with the mod's villager and zombie skins (see
 * {@link LegacyProfessions}). As in those versions each of their villagers also has one of the profession's careers, kept in its data, which decides its
 * trades ({@link VillagerTrades1122}) and its name.
 */
public final class Professions1122 {
    private static final Map<VillagerRegistry.VillagerProfession, VillagerProfession> MODERN = new IdentityHashMap<>();
    private static final Map<VillagerProfession, VillagerRegistry.VillagerProfession> LEGACY = new IdentityHashMap<>();

    private Professions1122() {}

    /** A mod registered a profession (the registry's callback; not called for the vanilla ones). */
    public static synchronized void registered(VillagerRegistry.VillagerProfession legacy) {
        var name = legacy.getRegistryName();
        if (name == null || MODERN.containsKey(legacy)) return;
        ResourceLocation key = name.mcc$modern();
        try {
            var profession = LegacyProfessions.withoutWorkplace(key.getPath());
            VillagerProfession modern = LegacyRegistrar.register(BuiltInRegistries.VILLAGER_PROFESSION, key, profession);
            if (modern != profession) return; // the id is another mod's
            if (MODERN.isEmpty()) GeneratedPack.addContributor(Professions1122::names);
            MODERN.put(legacy, modern);
            LEGACY.put(modern, legacy);
            LegacyProfessions.add(modern, key, () -> texture(legacy.getSkin()), () -> texture(legacy.getZombieSkin()));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Villagers").warn("Could not register villager profession {}: {}", key, e.toString());
        }
    }

    /** Villagers saved while a numbered profession had its number for a name keep their job. */
    public static void alias(String old, String now) {
        ResourceLocation from = ResourceLocation.tryParse(old), to = ResourceLocation.tryParse(now);
        if (from == null || to == null) return;
        try {
            BuiltInRegistries.VILLAGER_PROFESSION.addAlias(from, to);
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Villagers").debug("No alias {} for {}: {}", old, now, e.toString());
        }
    }

    private static ResourceLocation texture(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) {
        return location == null || location.getPath().isEmpty() ? null : location.mcc$modern();
    }

    /** The modern profession of a mod's, or null. */
    public static synchronized VillagerProfession modern(VillagerRegistry.VillagerProfession legacy) {
        return MODERN.get(legacy);
    }

    /** The mod's profession behind a modern one, or null. */
    public static synchronized VillagerRegistry.VillagerProfession legacy(VillagerProfession modern) {
        return LEGACY.get(modern);
    }

    /** The modern profession a career is traded by: a vanilla career is a modern profession of its own, any other belongs to its profession. */
    public static VillagerProfession modern(VillagerRegistry.VillagerCareer career) {
        VillagerRegistry.VillagerProfession profession = career.getProfession();
        VillagerProfession own = profession.mcc$modern();
        if (own == null || modern(profession) != null) return own;
        VillagerProfession vanilla = VANILLA_CAREERS.get(career.getName());
        return vanilla != null ? vanilla : own;
    }

    private static final Map<String, VillagerProfession> VANILLA_CAREERS = Map.ofEntries(Map.entry("farmer", VillagerProfession.FARMER),
            Map.entry("fisherman", VillagerProfession.FISHERMAN), Map.entry("shepherd", VillagerProfession.SHEPHERD), Map.entry("fletcher", VillagerProfession.FLETCHER),
            Map.entry("librarian", VillagerProfession.LIBRARIAN), Map.entry("cartographer", VillagerProfession.CARTOGRAPHER), Map.entry("cleric", VillagerProfession.CLERIC),
            Map.entry("armor", VillagerProfession.ARMORER), Map.entry("weapon", VillagerProfession.WEAPONSMITH), Map.entry("tool", VillagerProfession.TOOLSMITH),
            Map.entry("butcher", VillagerProfession.BUTCHER), Map.entry("leather", VillagerProfession.LEATHERWORKER), Map.entry("nitwit", VillagerProfession.NITWIT));

    private static final String CAREER = "legacyconnector_career";
    /** Beside it its place among the careers of the profession, which is all 1.12.2 saved: a later version of the mod may name it differently. */
    private static final String CAREER_NUMBER = "legacyconnector_career_number";

    /**
     * The career of a villager: of a mod's profession the one it was given, or a random one it keeps from now on; of a vanilla profession the career
     * that became it. Null when its profession has none.
     */
    public static VillagerRegistry.VillagerCareer career(Villager villager) {
        VillagerProfession modern = villager.getVillagerData().getProfession();
        VillagerRegistry.VillagerProfession legacy = legacy(modern);
        if (legacy == null) {
            for (var profession : VillagerRegistry.mcc$professions()) {
                if (modern(profession) != null) continue;
                for (var career : profession.mcc$careers()) if (modern(career) == modern) return career;
            }
            return null;
        }
        var careers = legacy.mcc$careers();
        if (careers.isEmpty()) return null;
        var data = villager.getPersistentData();
        String saved = data.getString(CAREER);
        for (int i = 0; i < careers.size(); i++) {
            if (!careers.get(i).getName().equals(saved)) continue;
            if (!data.contains(CAREER_NUMBER, 99) || data.getInt(CAREER_NUMBER) != i) data.putInt(CAREER_NUMBER, i); // also of one saved without it
            return careers.get(i);
        }
        if (!saved.isEmpty() && data.contains(CAREER_NUMBER, 99)) { // as VillagerProfession.getCareer: the first for a number that is none
            int number = data.getInt(CAREER_NUMBER);
            return careers.get(number >= 0 && number < careers.size() ? number : 0);
        }
        // the client is not told; it only has something to say when there is no choice
        if (villager.level() != null && villager.level().isClientSide()) return careers.size() == 1 ? careers.get(0) : null;
        var career = legacy.getCareer(legacy.getRandomCareer(new java.util.Random(villager.getRandom().nextLong())));
        career(villager, career);
        return career;
    }

    /** Gives a villager a career of its profession; null: it takes a random one when next asked. */
    public static void career(Villager villager, VillagerRegistry.VillagerCareer career) {
        var data = villager.getPersistentData();
        data.remove(CAREER_NUMBER);
        if (career == null) {
            data.remove(CAREER);
            return;
        }
        data.putString(CAREER, career.getName());
        var legacy = legacy(villager.getVillagerData().getProfession());
        int number = legacy == null ? -1 : legacy.mcc$careers().indexOf(career);
        if (number >= 0) data.putInt(CAREER_NUMBER, number);
    }

    /** The name of a villager with a career of a mod's profession, or null: the profession's name is right. */
    public static net.minecraft.network.chat.Component name(Villager villager) {
        var legacy = legacy(villager.getVillagerData().getProfession());
        if (legacy == null || legacy.mcc$careers().size() < 2) return null;
        var career = career(villager);
        return career == null ? null : net.minecraft.network.chat.Component.translatable(nameKey(legacy) + "." + career.getName());
    }

    private static String nameKey(VillagerRegistry.VillagerProfession legacy) {
        ResourceLocation key = legacy.getRegistryName().mcc$modern();
        return "entity.minecraft.villager." + (key.getNamespace().equals("minecraft") ? "" : key.getNamespace() + ".") + key.getPath();
    }

    /** The names (1.12: {@code entity.Villager.<career>} in the mod's lang files), read late: careers are added after the registration. */
    private static synchronized void names(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES || MODERN.isEmpty()) return;
        Map<String, JsonObject> byLanguage = new TreeMap<>();
        LEGACY.values().forEach(legacy -> {
            ResourceLocation key = legacy.getRegistryName().mcc$modern();
            String modern = nameKey(legacy);
            var careers = legacy.mcc$careers();
            name(byLanguage, key, modern, careers.isEmpty() ? key.getPath() : careers.get(0).getName());
            if (careers.size() > 1) for (var career : careers) name(byLanguage, key, modern + "." + career.getName(), career.getName());
        });
        byLanguage.forEach((file, json) -> {
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("assets/legacyconnector_villagers/lang/" + file, () -> bytes);
        });
    }

    private static void name(Map<String, JsonObject> byLanguage, ResourceLocation profession, String key, String career) {
        byLanguage.computeIfAbsent("en_us.json", l -> new JsonObject()).addProperty(key, readable(career));
        translations(profession.getNamespace(), "entity.Villager." + career)
                .forEach((file, name) -> byLanguage.computeIfAbsent(file, l -> new JsonObject()).addProperty(key, name));
    }

    /** What the mod's own (converted) lang files say for the key, by file name. */
    private static Map<String, String> translations(String mod, String key) {
        Map<String, String> found = new TreeMap<>();
        var info = net.neoforged.fml.ModList.get() == null ? null : net.neoforged.fml.ModList.get().getModFileById(mod);
        var folder = info == null ? null : info.getFile().findResource("assets", mod, "lang");
        if (folder == null || !Files.isDirectory(folder)) return found;
        try (var files = Files.newDirectoryStream(folder, "*.json")) {
            for (var file : files) {
                try (var in = Files.newInputStream(file)) {
                    net.minecraft.locale.Language.loadFromJson(in, (k, v) -> {
                        if (k.equals(key)) found.put(file.getFileName().toString(), v);
                    });
                } catch (IOException | RuntimeException e) {
                    // a broken lang file names nothing
                }
            }
        } catch (IOException | RuntimeException e) {
            // no lang files to read
        }
        return found;
    }

    /** A career's id as words ("mymod.jam_seller" is "Jam Seller"). */
    static String readable(String career) {
        var out = new StringBuilder();
        String last = career.substring(Math.max(career.lastIndexOf('.'), career.lastIndexOf(':')) + 1);
        for (String word : last.replaceAll("([a-z])([A-Z])", "$1 $2").split("[_ -]+")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.length() == 0 ? "Villager" : out.toString();
    }
}
