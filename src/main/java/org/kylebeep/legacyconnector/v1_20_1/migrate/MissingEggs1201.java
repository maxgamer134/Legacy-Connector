package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import org.kylebeep.legacyconnector.core.degraded.Ledgers;
import org.kylebeep.legacyconnector.core.host.HostProperties;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.slf4j.LoggerFactory;

/**
 * Spawn eggs for the mobs of 1.13 to 1.20.1 mods whose mod registered none, as {@code LegacySpawnEggs.registerMissing} makes them for older mods. The id is
 * always {@code <mob>_spawn_egg}, so a server and a client with the same mods agree. A mod that still ships the name or the model of an egg it no longer
 * registers gets them back, and the egg is listed in the Spawn Eggs tab; any other egg is in no tab. The middle click on a mob gives what the mod's
 * version gave ({@link #listed}).
 */
public final class MissingEggs1201 {
    private MissingEggs1201() {}

    private static final List<Egg> EGGS = new CopyOnWriteArrayList<>();

    public static void install(IEventBus modBus) {
        // the registries are still open, and every mod has registered its items and given its mobs their attributes
        modBus.addListener(EventPriority.LOWEST, MissingEggs1201::onAttributes);
        modBus.addListener(MissingEggs1201::addToTab);
        GeneratedPack.addContributor(MissingEggs1201::models);
    }

    private static void onAttributes(EntityAttributeModificationEvent event) {
        List<EntityType<?>> mobs = new ArrayList<>();
        // what is no mob has no follow range: Mob.createMobAttributes adds it to what every living entity has, and Mob.finalizeSpawn needs it
        for (var type : event.getTypes()) if (event.has(type, Attributes.FOLLOW_RANGE)) mobs.add(type);
        try {
            register(mobs, Forge1201Runtime.contentModIds());
        } catch (RuntimeException | LinkageError e) {
            Ledgers.swallowed("spawn eggs for mobs without one", null, e);
        }
    }

    private static void register(Collection<EntityType<?>> mobs, Set<String> mods) {
        List<EntityType<?>> wanted = new ArrayList<>();
        for (EntityType<?> type : mobs) {
            if (type.getCategory() != MobCategory.MISC && mods.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) wanted.add(type);
        }
        if (wanted.isEmpty() || BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> items && items.frozen) return;
        Set<EntityType<?>> known = eggTypes();
        Map<String, Set<String>> itemPaths = new HashMap<>();
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            Identifier id = entry.getKey().identifier();
            if (isEgg(id.getPath(), entry.getValue() instanceof SpawnEggItem)) itemPaths.computeIfAbsent(id.getNamespace(), k -> new HashSet<>()).add(id.getPath());
        }
        Map<String, Leftovers> leftovers = new HashMap<>();
        wanted.sort(Comparator.comparing(BuiltInRegistries.ENTITY_TYPE::getKey)); // the same order in every game
        for (EntityType<?> type : wanted) {
            Identifier mob = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (known.contains(type) || eggOf(mob.getPath(), itemPaths.getOrDefault(mob.getNamespace(), Set.of())) != null) continue;
            Identifier id = mob.withSuffix("_spawn_egg");
            if (BuiltInRegistries.ITEM.containsKey(id)) continue;
            Leftovers own = leftovers.computeIfAbsent(mob.getNamespace(), Leftovers::of);
            Egg egg = new Egg(type, id, eggOf(mob.getPath(), own.names), eggOf(mob.getPath(), own.models.keySet()), own);
            net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id, egg);
            EGGS.add(egg);
        }
        if (!EGGS.isEmpty()) {
            LoggerFactory.getLogger("LegacyConnector/Forge1201").info("Legacy Connector: spawn eggs for {} mob(s) whose mod registered none, {} of them named or drawn by the mod",
                    EGGS.size(), EGGS.stream().filter(e -> e.fromMod).count());
        }
    }

    /**
     * The mobs an egg item spawns, asked of every egg: the game's own map of the eggs whose type comes late is filled after the registries are closed. An
     * egg that cannot answer yet is found by its name ({@link #eggOf}).
     */
    private static Set<EntityType<?>> eggTypes() {
        Set<EntityType<?>> out = new HashSet<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof SpawnEggItem egg)) continue;
            EntityType<?> type = typeOf(egg);
            if (type != null) out.add(type);
        }
        return out;
    }

    /** An item that spawns a mob, also one of a class of the mod's own; an egg that is laid, hatched or eaten ({@code crocodile_egg}) is none. */
    static boolean isEgg(String path, boolean spawnEggItem) {
        return spawnEggItem || plain(path).contains("spawnegg");
    }

    static EntityType<?> typeOf(SpawnEggItem egg) {
        try {
            return egg.getType(new ItemStack(egg));
        } catch (RuntimeException | LinkageError e) {
            return null; // its type is not there yet
        }
    }

    /**
     * The one of {@code names} that is an egg of the mob, or null: {@code <mob>_spawn_egg}, {@code spawn_egg_<mob>} or {@code <mob>_egg}, also where the two
     * are spelt a little differently ({@code spellbreaker_spawn_egg} of {@code spell_breaker}).
     */
    static String eggOf(String mob, Collection<String> names) {
        if (names.contains(mob + "_spawn_egg")) return mob + "_spawn_egg";
        String plain = plain(mob);
        Set<String> found = new TreeSet<>();
        for (String name : names) {
            String egg = plain(name);
            if (egg.equals(plain + "spawnegg") || egg.equals("spawnegg" + plain) || egg.equals(plain + "egg")) found.add(name);
        }
        return found.isEmpty() ? null : found.stream().min(Comparator.comparing((String n) -> !plain(n).contains("spawnegg")).thenComparing(n -> n)).get();
    }

    private static String plain(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** The names and models of spawn eggs a mod ships; a model's value tells whether it is drawn as the game's egg, in the item's two colours. */
    record Leftovers(Set<String> names, Map<String, Boolean> models) {
        static Leftovers of(String mod) {
            var file = ModList.get().getModFileById(mod);
            if (file == null) return new Leftovers(Set.of(), Map.of());
            return read(file.getFile().findResource("assets", mod), mod);
        }

        static Leftovers read(Path assets, String mod) {
            Set<String> names = new HashSet<>();
            Map<String, Boolean> models = new HashMap<>();
            JsonObject lang = json(assets.resolve("lang").resolve("en_us.json"));
            String start = "item." + mod + ".";
            if (lang != null) {
                for (String key : lang.keySet()) if (key.startsWith(start) && key.contains("spawn_egg")) names.add(key.substring(start.length()));
            }
            Path folder = assets.resolve("models").resolve("item");
            if (Files.isDirectory(folder)) {
                try (var files = Files.list(folder)) {
                    for (Path file : (Iterable<Path>) files::iterator) {
                        String name = file.getFileName().toString();
                        if (!name.endsWith(".json") || !name.contains("spawn_egg")) continue;
                        JsonObject model = json(file);
                        if (model == null) continue;
                        var parent = model.get("parent");
                        models.put(name.substring(0, name.length() - 5), parent != null && parent.isJsonPrimitive() && parent.getAsString().endsWith("item/template_spawn_egg"));
                    }
                } catch (IOException | java.io.UncheckedIOException e) {
                    Ledgers.swallowed("reading a mod's spawn egg models", mod, e);
                }
            }
            return new Leftovers(names, models);
        }

        private static JsonObject json(Path file) {
            if (!Files.isRegularFile(file)) return null;
            try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(in) instanceof JsonObject o ? o : null;
            } catch (IOException | RuntimeException e) {
                return null; // the game reports a broken file itself
            }
        }
    }

    /** An egg of the mod's own that came late wins its place in the tab. */
    private static void addToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.SPAWN_EGGS) return;
        for (Egg egg : EGGS) if (egg.fromMod && !(SpawnEggItem.byId(egg.type) instanceof SpawnEggItem other && other != egg)) event.accept(egg);
    }

    private static void models(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES) return;
        for (Egg egg : EGGS) {
            if (egg.id.getPath().equals(egg.model)) continue; // the mod's own file
            String parent = egg.model == null ? "minecraft:item/template_spawn_egg" : egg.id.getNamespace() + ":item/" + egg.model;
            byte[] file = ("{\"parent\":\"" + parent + "\"}").getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + egg.id.getNamespace() + "/models/item/" + egg.id.getPath() + ".json", () -> file);
        }
    }

    /** What the middle click on a mob gives, without the eggs made here: the mod's version gave nothing there. */
    public static ItemStack listed(ItemStack picked) {
        return picked != null && picked.getItem() instanceof Egg ? null : picked;
    }

    private static final class Egg extends DeferredSpawnEggItem {
        private final EntityType<?> type;
        private final Identifier id;
        /** The file name of the mod's own model for the egg, or null. */
        private final String model;
        private final String nameKey;
        private final boolean fromMod;
        private final int[] colors;

        @SuppressWarnings("unchecked")
        Egg(EntityType<?> type, Identifier id, String name, String model, Leftovers own) {
            super(() -> (EntityType<? extends Mob>) type, 0, 0, HostProperties.item());
            this.type = type;
            this.id = id;
            this.model = model;
            this.nameKey = name == null ? null : "item." + id.getNamespace() + "." + name;
            this.fromMod = name != null || model != null;
            // a picture of the mod's own is drawn as it is
            this.colors = model != null && !own.models.get(model) ? new int[] {0xFFFFFF, 0xFFFFFF}
                    : org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.madeColors(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
            if (nameKey == null) org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.computed(net.minecraft.util.Util.makeDescriptionId("item", id), () -> madeName().getString());
        }

        @Override
        public int getColor(int layer) {
            return 0xFF000000 | colors[layer == 0 ? 0 : 1];
        }

        @Override
        public String getDescriptionId() {
            return nameKey != null ? nameKey : super.getDescriptionId();
        }

        @Override
        public Component getName(ItemStack stack) {
            return nameKey != null ? super.getName(stack) : madeName();
        }

        private Component madeName() {
            return Component.translatable("legacyconnector.spawn_egg", type.getDescription());
        }
    }
}
