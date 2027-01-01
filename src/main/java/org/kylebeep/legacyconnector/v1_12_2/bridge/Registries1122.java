package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The 1.12.2 Forge registries mods register into from {@code RegistryEvent.Register}: each keeps the legacy objects by name
 * and hands a new entry to a bridge that creates and registers the modern block or item.
 */
public final class Registries1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Registry");

    /** Namespaces of modern mods that stand in for a legacy library (see LibraryBridges): their items can be looked up in the legacy item registry. */
    private static final java.util.Set<String> BRIDGED_NAMESPACES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Makes the items of a modern mod visible to legacy code by name (wrapped on first lookup). */
    public static void bridgeModernItems(String namespace) {
        BRIDGED_NAMESPACES.add(namespace);
        ITEMS.mcc$namesMoved();
    }

    public static final Reg<Block> BLOCKS =new Reg<>(Block.class, BlockBridge1122::register);
    public static final Reg<Item> ITEMS = new Reg<>(Item.class, ItemBridge1122::register);
    public static final Reg<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> RECIPES =
            new Reg<>(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe.class, RecipeBridge1122::add);
    /** Registries whose entry classes only the synthesizer provides (biomes, entities, villager professions, potion types): typed when their event is posted. */
    public static final Reg<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome> BIOMES =
            new Reg<>(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class, b -> {});
    public static final Reg<legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry> ENTITIES =
            new Reg<>(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry.class, e -> org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.register(e));

    static {
        RECIPES.vanilla = GameRecipes1122::fill;
        RECIPES.hidden = GameRecipes1122::gone;
        RECIPES.trailing = ModernRecipes1122::iterated;
        ENTITIES.vanilla = Registries1122::vanillaEntities;
        // the vanilla biomes register themselves when the constants class loads: a mod walking Biome.REGISTRY (BiomeDictionary spawn setups) must see them
        BIOMES.vanilla = reg -> {
            try {
                Class.forName("legacyconnector.v1_12_2.net.minecraft.init.Biomes", true, Registries1122.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                // only the mods' biomes then
            }
        };
    }

    /** 1.12 entity ids the 1.13+ renames changed (legacy -> modern). */
    private static final Map<String, String> ENTITY_RENAMES = Map.ofEntries(
            Map.entry("zombie_pigman", "zombified_piglin"), Map.entry("snowman", "snow_golem"),
            Map.entry("villager_golem", "iron_golem"), Map.entry("commandblock_minecart", "command_block_minecart"),
            Map.entry("xp_orb", "experience_orb"), Map.entry("xp_bottle", "experience_bottle"),
            Map.entry("ender_crystal", "end_crystal"), Map.entry("evocation_illager", "evoker"),
            Map.entry("vindication_illager", "vindicator"), Map.entry("illusion_illager", "illusioner"),
            Map.entry("evocation_fangs", "evoker_fangs"), Map.entry("fireworks_rocket", "firework_rocket"),
            Map.entry("eye_of_ender_signal", "eye_of_ender"));

    /** The modern id of a 1.12 entity id (mods' ids and unchanged ones are returned as they are). */
    public static String modernEntityId(String id) {
        String path = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id.indexOf(':') < 0 ? id : null;
        String renamed = path == null ? null : ENTITY_RENAMES.get(path);
        return renamed == null ? id : "minecraft:" + renamed;
    }

    /** The registry key of a native entity as exposed by the legacy entity registry. */
    public static ResourceLocation legacyEntityKey(net.minecraft.world.entity.EntityType<?> type) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (id == null) return null;
        String path = id.getPath();
        if ("minecraft".equals(id.getNamespace())) {
            for (var rename : ENTITY_RENAMES.entrySet()) {
                if (rename.getValue().equals(path)) { path = rename.getKey(); break; }
            }
        }
        return new ResourceLocation(id.getNamespace(), path);
    }

    private static final java.util.Set<String> MISC_MOBS = java.util.Set.of("villager", "iron_golem", "snow_golem", "wandering_trader");

    /** Use the same concrete 1.12 class as the view of a modern vanilla entity. */
    static Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> vanillaEntityClass(net.minecraft.world.entity.EntityType<?> type) {
        var name = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.mcc$legacyNameOf(type);
        return vanillaEntityClassByName(name);
    }

    /** The class the view of an entity of this type has, or the closest of its base classes. */
    public static Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> viewClass(net.minecraft.world.entity.EntityType<?> type) {
        var concrete = vanillaEntityClass(type);
        return concrete != null ? concrete : entityBase(type);
    }

    static Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> vanillaEntityClassByName(String name) {
        if (name == null) return null;
        Class<?> cls = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.mcc$legacyClass(name);
        return cls == null ? null : cls.asSubclass(legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
    }

    /** Fallback when no concrete 1.12 shim exists: mobs are EntityLiving (EnderIO lists mobs by it). */
    @SuppressWarnings("unchecked")
    private static Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityBase(net.minecraft.world.entity.EntityType<?> type) {
        String path = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        boolean mob = type.getCategory() != net.minecraft.world.entity.MobCategory.MISC || MISC_MOBS.contains(path)
                || path.equals("ender_dragon") || path.equals("wither");
        if (mob) {
            for (String prefix : new String[] {"legacyconnector.v1_12_2.", "legacyconnector_synth.v1_12_2."}) {
                try {
                    return (Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity>) Class.forName(prefix + "net.minecraft.entity.EntityLiving",
                            false, Thread.currentThread().getContextClassLoader());
                } catch (ClassNotFoundException | LinkageError | ClassCastException e) {
                    // next
                }
            }
            return legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
        }
        return legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    }

    /**
     * 1.12's entity entries kept the names from before the ids ({@code EntityEntry.getName}, {@code EntityList.getEntityString} and
     * {@code getTranslationName}: "entity.Zombie.name"). Mods look entities up by them (Thaumcraft's aspects of each mob).
     */
    private static final Map<String, String> ENTITY_NAMES = new java.util.HashMap<>();

    static {
        String[] names = ("Item item XPOrb xp_orb AreaEffectCloud area_effect_cloud ElderGuardian elder_guardian WitherSkeleton wither_skeleton "
            + "Stray stray ThrownEgg egg LeashKnot leash_knot Painting painting Arrow arrow Snowball snowball Fireball fireball "
            + "SmallFireball small_fireball ThrownEnderpearl ender_pearl EyeOfEnderSignal eye_of_ender_signal ThrownPotion potion "
            + "ThrownExpBottle xp_bottle ItemFrame item_frame WitherSkull wither_skull PrimedTnt tnt FallingSand falling_block "
            + "FireworksRocketEntity fireworks_rocket Husk husk SpectralArrow spectral_arrow ShulkerBullet shulker_bullet "
            + "DragonFireball dragon_fireball ZombieVillager zombie_villager SkeletonHorse skeleton_horse ZombieHorse zombie_horse "
            + "ArmorStand armor_stand Donkey donkey Mule mule EvocationFangs evocation_fangs EvocationIllager evocation_illager Vex vex "
            + "VindicationIllager vindication_illager IllusionIllager illusion_illager MinecartCommandBlock commandblock_minecart Boat boat "
            + "MinecartRideable minecart MinecartChest chest_minecart MinecartFurnace furnace_minecart MinecartTNT tnt_minecart "
            + "MinecartHopper hopper_minecart MinecartSpawner spawner_minecart Creeper creeper Skeleton skeleton Spider spider Giant giant "
            + "Zombie zombie Slime slime Ghast ghast PigZombie zombie_pigman Enderman enderman CaveSpider cave_spider Silverfish silverfish "
            + "Blaze blaze LavaSlime magma_cube EnderDragon ender_dragon WitherBoss wither Bat bat Witch witch Endermite endermite "
            + "Guardian guardian Shulker shulker Pig pig Sheep sheep Cow cow Chicken chicken Squid squid Wolf wolf MushroomCow mooshroom "
            + "SnowMan snowman Ozelot ocelot VillagerGolem villager_golem Horse horse Rabbit rabbit PolarBear polar_bear Llama llama "
            + "LlamaSpit llama_spit Parrot parrot Villager villager EnderCrystal ender_crystal").split(" ");
        for (int i = 0; i < names.length; i += 2) ENTITY_NAMES.put(names[i + 1], names[i]);
    }

    /** The name of a vanilla entry by its 1.12 path; one 1.12 did not have goes by its path. */
    static String vanillaEntityName(String path) {
        return ENTITY_NAMES.getOrDefault(path, path);
    }

    /** Whether 1.12.2 itself had an entity of this path ("zombie_pigman", "villager_golem"). */
    public static boolean isVanillaEntity(String path) {
        return ENTITY_NAMES.containsKey(path);
    }

    /** Whether minecraft:path is a mob of 1.12.2 or of today's game: the entity registry legacy code sees holds both. */
    public static boolean isGameEntity(String path) {
        var id = net.minecraft.resources.ResourceLocation.tryParse("minecraft:" + path);
        return isVanillaEntity(path) || id != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id);
    }

    /** Whether this name is a mob of today that has no class of its own in the shim ({@code EntityEntry.mcc$hasStandInClass}). */
    public static boolean hasStandInClass(String name) {
        var entry = ENTITIES.getValue(new ResourceLocation(name));
        return entry != null && entry.mcc$hasStandInClass();
    }

    /** Vanilla entity types as legacy entries (Bountiful lists them by name), under their 1.12 ids. */
    private static void vanillaEntities(Reg<legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry> reg) {
        Map<String, String> legacyName = new java.util.HashMap<>();
        ENTITY_RENAMES.forEach((legacy, modern) -> legacyName.put(modern, legacy));
        for (var type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!"minecraft".equals(id.getNamespace())) continue;
            String path = legacyName.getOrDefault(id.getPath(), id.getPath());
            var concrete = vanillaEntityClass(type);
            var entry = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry(viewClass(type), vanillaEntityName(path));
            entry.mcc$setConcreteVanillaClass(concrete != null);
            entry.setRegistryName(new ResourceLocation("minecraft", path));
            reg.registerVanilla(entry);
        }
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final Reg VILLAGER_PROFESSIONS = new Reg(null, o -> {
        if (o instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession p) {
            org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.registered(p);
        }
    });
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final Reg POTION_TYPES = new Reg(null, o -> {
        if (o instanceof legacyconnector.v1_12_2.net.minecraft.potion.PotionType t) org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.register(t);
    });

    static {
        // the one registry GameData.init built with disableOverrides()
        VILLAGER_PROFESSIONS.allowOverrides = false;
        // the game's own are there before any mod runs: a mod adds its trades to the librarian while it registers its items (Epic Knights lost every
        // item to a null profession), and reads potion types in preInit
        VILLAGER_PROFESSIONS.vanilla = r -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.mcc$registerVanilla();
        POTION_TYPES.vanilla = r -> Registries1122R.registerVanillaPotionTypes();
        // and those it built with disableSaving()
        RECIPES.mcc$saved = false;
    }
    public static final Reg<legacyconnector.v1_12_2.net.minecraft.potion.Potion> POTIONS = new Reg<>(legacyconnector.v1_12_2.net.minecraft.potion.Potion.class, org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122::register);
    public static final Reg<legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment> ENCHANTMENTS =
            new Reg<>(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class, e -> {});

    static {
        POTIONS.vanillaIds(1, "speed slowness haste mining_fatigue strength instant_health instant_damage jump_boost nausea regeneration resistance "
                + "fire_resistance water_breathing invisibility blindness night_vision hunger weakness poison wither health_boost absorption "
                + "saturation glowing levitation luck unluck");
        ENCHANTMENTS.vanillaIds(0, "protection fire_protection feather_falling blast_protection projectile_protection respiration aqua_affinity thorns "
                + "depth_strider frost_walker binding_curse - - - - - sharpness smite bane_of_arthropods knockback fire_aspect looting sweeping - - - - - - - - - "
                + "efficiency silk_touch unbreaking fortune - - - - - - - - - - - - power punch flame infinity - - - - - - - - - luck_of_the_sea lure "
                + "- - - - - - - mending vanishing_curse");
    }
    public static final Reg<legacyconnector.v1_12_2.net.minecraft.util.SoundEvent> SOUND_EVENTS =
            new Reg<>(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.class, s -> {});

    static {
        // in a game a mod's constructor can ask for a sound before the mods' preInit: the name must give the constant, with its original number
        SOUND_EVENTS.vanilla = Registries1122R::vanillaSoundEvents;
    }


    /** ForgeRegistries.DATA_SERIALIZERS: a serializer is numbered when its entry is made (DataSerializerEntry), registering only records it. */
    public static final Reg<legacyconnector.v1_12_2.net.minecraftforge.registries.DataSerializerEntry> DATA_SERIALIZERS =
            new Reg<>(legacyconnector.v1_12_2.net.minecraftforge.registries.DataSerializerEntry.class, e -> {});

    static {
        DATA_SERIALIZERS.mcc$saved = false;
    }

    private static final java.util.List<Reg<?>> CUSTOM =new java.util.ArrayList<>();

    /** A registry a mod made with RegistryBuilder. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static synchronized <V extends IForgeRegistryEntry<V>> Reg<V> custom(ResourceLocation name, Class<V> type) {
        return custom(name, type, null);
    }

    public static synchronized <V extends IForgeRegistryEntry<V>> Reg<V> custom(ResourceLocation name, Class<V> type,
            legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry.DummyFactory<V> factory) {
        Reg<V> reg = new Reg<>(type, v -> {}, factory);
        CUSTOM.add(reg);
        if (name != null) CUSTOM_NAMES.put(reg, name);
        return reg;
    }

    private static final Map<Reg<?>, ResourceLocation> CUSTOM_NAMES = new java.util.IdentityHashMap<>();

    /** The name a mod gave its own registry (RegistryManager.getName), or null. */
    public static synchronized ResourceLocation customName(Object registry) {
        return CUSTOM_NAMES.get(registry);
    }

    public static synchronized java.util.List<Reg<?>> customRegistries() {
        return new java.util.ArrayList<>(CUSTOM);
    }

    /** The mods' own registries are complete: their validate callbacks look at every entry (Forge did so before the worlds could open). */
    public static void validateCustom() {
        for (Reg<?> reg : customRegistries()) {
            try {
                reg.mcc$validate();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").error("The registry {} of a mod says one of its entries is not valid", customName(reg), e);
            }
        }
    }

    /** Forge's {@code freezeData}, after the last loading phase: a mod that registers in a mod's own registry from now on is told that it is too late. */
    public static void freezeCustom() {
        for (Reg<?> reg : customRegistries()) reg.freeze();
    }

    private static final ResourceLocation AIR = new ResourceLocation("air"), EMPTY = new ResourceLocation("empty");

    /**
     * A legacy-style numbered view of a Forge registry (Item.REGISTRY, Block.REGISTRY, ...), live over the registered objects. A null
     * {@code defaultKey} is a registry without a default (Forge's NamespacedWrapper): an unknown name answers null.
     */
    public static <V extends legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<V>>
            legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, V> view(Reg<V> reg, String defaultKey) {
        return new legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, V>(
                defaultKey == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(defaultKey)) {
            @Override
            public V getObject(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
                V v = reg.find(name);
                if (v != null) return v;
                // super reads the view's own map under the view's lock; only a mod's own put gives it entries
                V fallback = registryObjects.isEmpty() ? null : super.getObject(name);
                if (fallback != null) return fallback;
                v = reg.getValue(name); // Forge's wrappers ask the registry itself: a renamed entry is found by its old name
                return v != null || defaultKey == null ? v : reg.getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(defaultKey));
            }

            @Override
            public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getNameForObject(V value) {
                return reg.getKey(value);
            }

            @Override
            public synchronized java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> getKeys() {
                return reg.getKeys();
            }

            @Override
            public int getIDForObject(V value) {
                return reg.getID(value);
            }

            @Override
            public V getObjectById(int id) {
                return reg.getValue(id);
            }

            @Override
            public boolean containsKey(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key) {
                return reg.containsKey(key);
            }

            @Override
            public java.util.Iterator<V> iterator() {
                return reg.iterator();
            }
        };
    }

    private static final Map<Reg<?>, legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey<?, ?>> WRAPPERS = new IdentityHashMap<>();

    /**
     * Forge's {@code GameData.getWrapper}: the legacy numbered view of a registry, the same object the vanilla class holds (Block.REGISTRY,
     * Item.REGISTRY, Potion.REGISTRY, ...) and one view per other registry (professions, data serializers, entities, mods' own).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey wrapper(Reg<?> reg) {
        // the vanilla professions are registered on first use of the villager registry: a walk of the wrapper must see them
        if (reg == VILLAGER_PROFESSIONS) legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.mcc$registerVanilla();
        var known = WRAPPERS.get(reg);
        if (known != null) return known;
        Object own = reg == BLOCKS ? Block.REGISTRY : reg == ITEMS ? Item.REGISTRY
                : reg == POTIONS ? legacyconnector.v1_12_2.net.minecraft.potion.Potion.REGISTRY
                : reg == ENCHANTMENTS ? legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY
                : reg == SOUND_EVENTS ? legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.REGISTRY
                : reg == BIOMES ? legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.REGISTRY
                : reg == RECIPES ? legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.REGISTRY
                : reg == POTION_TYPES ? legacyconnector.v1_12_2.net.minecraft.potion.PotionType.REGISTRY : null;
        var view = own instanceof legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey<?, ?> v ? v : view((Reg) reg, null);
        WRAPPERS.put(reg, view);
        return view;
    }

    /** The open world's tables, null for the numbers of the start. Replaced as a whole: chunk threads read numbers while a world opens. */
    private static volatile Map<Reg<?>, World> world = Map.of();

    /** {@code earlier}: the numbers a build from before the tables gave ({@link Reg#mcc$earlier}), of a world that was played with one. They go first. */
    private record World(org.kylebeep.legacyconnector.core.numbers.WorldNumbers table, Map<ResourceLocation, Integer> earlier, ResourceLocation[] earlierAt) {
        static World of(org.kylebeep.legacyconnector.core.numbers.WorldNumbers table, org.kylebeep.legacyconnector.core.numbers.WorldNumbers earlier) {
            Map<ResourceLocation, Integer> numbers = new java.util.HashMap<>();
            if (earlier != null) earlier.saved().numbers().forEach((name, n) -> {
                if (n >= 0 && n < 1 << 20) numbers.put(new ResourceLocation(name), n);
            });
            var at = new ResourceLocation[numbers.isEmpty() ? 0 : java.util.Collections.max(numbers.values()) + 1];
            numbers.forEach((name, n) -> at[n] = name);
            return new World(table, numbers, at);
        }

        ResourceLocation earlierAt(int id) {
            return id < earlierAt.length ? earlierAt[id] : null;
        }
    }

    static void useNumbers(Map<String, org.kylebeep.legacyconnector.core.numbers.WorldNumbers> tables) {
        if (tables == null) {
            world = Map.of();
            return;
        }
        var now = new IdentityHashMap<Reg<?>, World>();
        now.put(BLOCKS, World.of(tables.get("block"), tables.get(Numbers1122.EARLIER_BLOCKS)));
        now.put(ITEMS, World.of(tables.get("item"), tables.get(Numbers1122.EARLIER_ITEMS)));
        now.put(POTIONS, World.of(tables.get("potion"), null));
        now.put(ENCHANTMENTS, World.of(tables.get("enchantment"), null));
        world = now;
    }

    static {
        BLOCKS.gameNumbers(VanillaNumbers1122.BLOCKS, 256);
        ITEMS.gameNumbers(VanillaNumbers1122.ITEMS, 4096);
    }

    private Registries1122() {}

    /** Registers Forge's legacy-only universal bucket before item registry events, outside registry locks. */
    public static void registerForgeBucket() {
        if (!legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.isUniversalBucketEnabled()) return;
        var bucket = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.mcc$get$universalBucket(null);
        ITEMS.registerVanilla(bucket);
    }


    /** The item registered for a block (its ItemBlock), or null. */
    public static Item itemOf(Block block) {
        return ItemBridge1122.itemOf(block);
    }

    /** The game's item of this name for an answer the layer gives by itself ({@link Reg#mcc$unasked}). */
    public static Item gamesItem(String path) {
        Item item = ITEMS.mcc$unasked(new ResourceLocation("minecraft", path));
        return item == null ? legacyconnector.v1_12_2.net.minecraft.init.Items.AIR : item;
    }

    public static final class Reg<V extends IForgeRegistryEntry<V>> extends legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry<V> {
        private Class<V> type;
        private final Map<ResourceLocation, V> byName = new LinkedHashMap<>() {
            @Override
            public V put(ResourceLocation key, V value) {
                V old = super.put(key, value);
                changed();
                return old;
            }

            @Override
            public V putIfAbsent(ResourceLocation key, V value) {
                V old = super.putIfAbsent(key, value);
                changed();
                return old;
            }

            @Override
            public V remove(Object key) {
                V old = super.remove(key);
                changed();
                return old;
            }
        };
        private final SharedIdentityMap<V, ResourceLocation> byValue = new SharedIdentityMap<>();

        /** Moves on with every name this registry gets or loses; written under its lock. */
        private volatile int changes;
        /** Names of blocks and items {@link #find} answered since the last change, for the next who asks: threads that make the world ask all the time. */
        private final Map<ResourceLocation, V> asked = new java.util.concurrent.ConcurrentHashMap<>();
        private final AbsentNames<ResourceLocation> absent = new AbsentNames<>(() -> changes);

        /** Under the lock, after the change: who reads {@link #asked} meanwhile has the answer from before it. */
        private void changed() {
            changes++;
            asked.clear();
        }

        synchronized void mcc$namesMoved() {
            changed();
        }

        /** Mods' own kinds of names may compare in their own way. */
        private boolean remembers(ResourceLocation key) {
            return (type == Block.class || type == Item.class) && key != null && key.getClass() == ResourceLocation.class;
        }
        private final Consumer<V> onRegister;
        /** Adds the vanilla entries on first read, for registries whose vanilla objects nobody names through a constant. */
        Consumer<Reg<V>> vanilla;
        /** RegistryBuilder's allowOverrides (true unless the registry was built with disableOverrides()). */
        boolean allowOverrides = true;

        /** {@code RegistryBuilder.disableOverrides()}: a later registration under a taken name is refused (warned about) again. */
        public void mcc$disableOverrides() {
            allowOverrides = false;
        }

        /** An entry that only a walk of the registry sees, after the registered ones; null from the supplier for none. */
        java.util.function.Supplier<V> trailing;

        /** Entries that a walk and a lookup by name leave out for now; null for none. */
        java.util.function.Predicate<V> hidden;

        /** Puts the vanilla entries in now, so what mods register comes after them. */
        public synchronized void mcc$fill() {
            ensureVanilla();
        }

        /** What stands under the name now, hidden or not, without a look at the game; null for nothing. */
        synchronized V registered(ResourceLocation key) {
            return byName.get(key);
        }

        /** The names mods registered: not the game's, nor what a lookup made. */
        private final Set<ResourceLocation> own = new java.util.LinkedHashSet<>();

        @Override
        protected void mcc$added(V value) {
            if (mcc$saved) {
                synchronized (this) {
                    ResourceLocation name = byValue.get(value);
                    if (name != null) own.add(name);
                }
            }
            if (value instanceof Block block) Block.mcc$askStates(block);
            super.mcc$added(value);
        }

        /** What mods registered, by name ({@link MissingContent1122}). */
        synchronized Map<ResourceLocation, V> mcc$own() {
            Map<ResourceLocation, V> out = new LinkedHashMap<>();
            for (ResourceLocation name : own) if (byName.containsKey(name)) out.put(name, byName.get(name));
            return out;
        }

        /** What was registered so far; the vanilla entries only if they are in already. */
        synchronized java.util.List<V> recorded() {
            return vanilla == null ? getValues() : new ArrayList<>(byName.values());
        }

        private java.util.Iterator<V> walk() {
            java.util.List<V> values = getValues();
            if (hidden != null) values = values.stream().filter(v -> !hidden.test(v)).toList();
            V last = trailing == null ? null : trailing.get();
            if (last == null) return values.iterator();
            return java.util.stream.Stream.concat(values.stream(), java.util.stream.Stream.of(last)).iterator();
        }

        Reg(Class<V> type, Consumer<V> onRegister) {
            this(type, onRegister, null);
        }

        Reg(Class<V> type, Consumer<V> onRegister,
                legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry.DummyFactory<V> factory) {
            super(factory);
            this.type = type;
            this.onRegister = onRegister;
        }

        /** Adds a vanilla object so lookups by name find it; it is not registered with the modern registries. */
        private void ensureVanilla() {
            var fill = vanilla;
            if (fill == null) return;
            vanilla = null;
            fill.accept(this);
        }

        /** What has the name now; nothing is made for it. */
        synchronized V mcc$has(ResourceLocation name) {
            return byName.get(name);
        }

        public synchronized void registerVanilla(V value) {
            ResourceLocation name = value.getRegistryName();
            byName.putIfAbsent(name, value);
            byValue.putIfAbsent(value, name);
            valuesSnapshot = null;
        }

        /** {@link #registerVanilla} under the game's name {@code path}, which need not be what the value calls itself. */
        synchronized void mcc$registerAs(String path, V value) {
            ResourceLocation name = new ResourceLocation("minecraft", path);
            byName.putIfAbsent(name, value);
            byValue.putIfAbsent(value, name);
            valuesSnapshot = null;
        }

        /** Names two things had one entry under in builds from before the tables: the second one is not counted ({@link #mcc$earlier}). */
        private final java.util.Set<ResourceLocation> shared = new java.util.HashSet<>();

        synchronized void mcc$shared(ResourceLocation name) {
            shared.add(name);
        }

        /**
         * Entries an answer of the layer let in that builds from before the tables did not have (what repairs a wooden tool): no mod asked for them, so they
         * have no number in the worlds of those builds ({@link #mcc$earlier}) until one does, and then the place they would have come to.
         */
        private final Set<ResourceLocation> unasked = new java.util.HashSet<>();

        /** {@link #find} for such an answer. */
        V mcc$unasked(ResourceLocation name) {
            Vanilla1122.ensureLoaded(); // before the locks, see there
            synchronized (makersLock()) {
                synchronized (this) {
                    V known = byName.get(name);
                    if (known != null) return known;
                    V value = find(name);
                    if (byName.containsKey(name)) {
                        unasked.add(name);
                        changed(); // the next who asks gives it its place
                    }
                    return value;
                }
            }
        }

        /** What to hold before this registry's own lock when an entry may have to be made, see {@link #find}. */
        private Object makersLock() {
            return type == Block.class || type == Item.class ? Vanilla1122.class : this;
        }

        /** Names that were entries of their own in builds from before the tables and are none now, with the number of entries before them. */
        private final Map<ResourceLocation, Integer> onlyCounted = new LinkedHashMap<>();

        /** The number of such a name in the worlds of those builds, from now on. */
        synchronized void mcc$onlyCounted(String path) {
            ResourceLocation name = new ResourceLocation("minecraft", path);
            if (byName.containsKey(name) || onlyCounted.containsKey(name)) return;
            int entries = 0;
            for (ResourceLocation known : byName.keySet()) if (!shared.contains(known) && !unasked.contains(known)) entries++;
            onlyCounted.put(name, entries);
        }

        /** Types a registry whose entry class is synthesized: the class is looked up by its legacy name once. */
        @SuppressWarnings("unchecked")
        public void mcc$type(String legacyClass) {
            if (type != null) return;
            try {
                type = (Class<V>) Class.forName("legacyconnector_synth.v1_12_2." + legacyClass, false, Thread.currentThread().getContextClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                try {
                    type = (Class<V>) Class.forName("legacyconnector.v1_12_2." + legacyClass, false, Thread.currentThread().getContextClassLoader());
                } catch (ClassNotFoundException | LinkageError e2) {
                    // stays untyped: its event is not posted
                }
            }
        }

        /** The numbers 1.12 gave vanilla entries, by path (potions and enchantments, which mods name by number). */
        private Map<String, Integer> vanillaIds = Map.of();
        private int numbered;

        /** @param names the vanilla entries in id order from {@code first}, null or empty for a gap */
        void vanillaIds(int first, String names) {
            Map<String, Integer> ids = new java.util.HashMap<>();
            String[] split = names.split(" ", -1);
            for (int i = 0; i < split.length; i++) if (!split[i].equals("-")) ids.put(split[i], first + i);
            vanillaIds = ids;
        }

        /** Whether 1.12.2 itself had this path (potions and enchantments). */
        public boolean mcc$gameHas(String path) {
            return vanillaIds.containsKey(path);
        }

        /**
         * Numeric ids are registration order (after the vanilla numbers, where those are fixed); the numbering is rebuilt after the registry
         * grows, so lookups stay O(1).
         */
        private java.util.List<V> byId;
        private Map<V, Integer> idOf;
        /** The answer of {@link #getValues()} until the next change (cleared by every write to {@link #byName}). */
        private java.util.List<V> valuesSnapshot;

        /**
         * Blocks and items: the game's own have the numbers 1.12.2 gave them, mods' the next free ones in the order they are registered (Forge's
         * {@code ForgeRegistry.add}), and what only the modern game has its place in the modern registry ({@link Numbers1122#MODERN}).
         */
        private Map<String, Integer> game;
        private ResourceLocation[] gameNames;
        private int firstOwn;
        private final Map<ResourceLocation, Integer> ownOf = new java.util.HashMap<>();
        private final java.util.List<ResourceLocation> ownAt = new ArrayList<>();
        private int counted;

        void gameNumbers(Map<String, Integer> numbers, int first) {
            gameNames = new ResourceLocation[java.util.Collections.max(numbers.values()) + 1];
            numbers.forEach((path, n) -> gameNames[n] = new ResourceLocation("minecraft", path));
            game = numbers;
            firstOwn = first;
        }

        /** Gives those registered since the last time their numbers; a name keeps its own when another object takes it. */
        private void countOwn() {
            if (counted == byName.size() + answers.size()) return;
            counted = byName.size() + answers.size();
            byName.forEach(this::countOwn);
            answers.forEach(this::countOwn);
        }

        private void countOwn(ResourceLocation name, V value) {
            if (ownOf.containsKey(name) || gameNumber(name) != null || modernPlace(value) >= 0) return;
            ownOf.put(name, firstOwn + ownAt.size());
            ownAt.add(name);
        }

        /** What is registered under the name, else what {@link #answer} said for it. */
        private V named(ResourceLocation name) {
            V value = byName.get(name);
            return value != null ? value : answers.get(name);
        }

        private Map<String, Integer> earlier;

        /**
         * The numbers builds from before the tables gave: the places in this registry, the game's own things included, as it stands when the first
         * such world is opened. What joined later, when it was first asked for in play, came behind and depended on the play; it moves none of these.
         */
        synchronized Map<String, Integer> mcc$earlier() {
            if (earlier != null) return earlier;
            ensureVanilla();
            Map<String, Integer> out = new LinkedHashMap<>();
            int n = 0, entries = 0;
            for (ResourceLocation name : byName.keySet()) {
                if (shared.contains(name) || unasked.contains(name)) continue;
                n = onlyCounted(out, entries++, n);
                out.put(name.toString(), n++);
            }
            onlyCounted(out, entries, n);
            return earlier = java.util.Collections.unmodifiableMap(out);
        }

        private int onlyCounted(Map<String, Integer> out, int entries, int n) {
            for (var e : onlyCounted.entrySet()) if (e.getValue() == entries) out.put(e.getKey().toString(), n++);
            return n;
        }

        /** Test hook: the next question takes the registry as it stands then. */
        synchronized void mcc$forgetEarlier() {
            earlier = null;
        }

        /** The number of a name while no world is open, -1 for none. */
        synchronized int mcc$startNumber(ResourceLocation name) {
            Integer n = gameNumber(name);
            V value = named(name);
            if (n != null || value == null) return n == null ? -1 : n;
            int place = modernPlace(value);
            if (place >= 0) return Numbers1122.MODERN + place;
            countOwn();
            n = ownOf.get(name);
            return n == null ? -1 : n;
        }

        private Integer gameNumber(ResourceLocation name) {
            return "minecraft".equals(name.getNamespace()) ? game.get(name.getPath()) : null;
        }

        private static Object modernOf(Object value) {
            return value instanceof Item i ? i.mcc$vanillaModern : value instanceof Block b ? b.mcc$modern : null;
        }

        /** The place in the modern registry of what only stands for a modern block or item there, else -1. */
        private int modernPlace(V value) {
            net.minecraft.resources.ResourceLocation key;
            int place;
            if (value instanceof Item i && i.mcc$vanillaModern instanceof net.minecraft.world.item.Item m) {
                key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(m);
                place = net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(m);
            } else if (value instanceof Block b && b.mcc$modern instanceof net.minecraft.world.level.block.Block m
                    && !(m instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) {
                key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(m);
                place = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getId(m);
            } else {
                return -1;
            }
            ResourceLocation name = value.getRegistryName();
            // a mod's own thing that a modern one stands in for goes by its own name
            return name != null && name.getPath().equals(key.getPath()) && name.getNamespace().equals(key.getNamespace()) ? place : -1;
        }

        @SuppressWarnings("unchecked")
        private V modernAt(int place) {
            if (type == Item.class) {
                var modern = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(place);
                return modern == net.minecraft.world.item.Items.AIR || Numbers1122.hosts(modern) ? null : (V) Vanilla1122.itemForModern(modern);
            }
            var modern = net.minecraft.core.registries.BuiltInRegistries.BLOCK.byId(place);
            if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block || modern == net.minecraft.world.level.block.Blocks.AIR) return null;
            Block known = Vanilla1122.legacyBlockOf(modern); // the object a state in the world has
            return (V) (known != null ? known : Vanilla1122.standInBlock(modern));
        }

        /** Mods' own entries with their numbers of the start, for {@link Numbers1122}. */
        synchronized java.util.List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> mcc$ownNumbers() {
            java.util.List<org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry> out = new ArrayList<>();
            if (game != null) {
                countOwn();
                for (int i = 0; i < ownAt.size(); i++) out.add(own(ownAt.get(i), firstOwn + i));
                return out;
            }
            numbering();
            for (var e : byName.entrySet()) {
                boolean fixed = "minecraft".equals(e.getKey().getNamespace()) && vanillaIds.containsKey(e.getKey().getPath());
                if (!fixed) out.add(own(e.getKey(), idOf.get(e.getValue())));
            }
            return out;
        }

        private static org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry own(ResourceLocation name, int number) {
            return new org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry(name.toString(), false, number, number,
                    org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Place.PLAIN);
        }

        private void numbering() {
            ensureVanilla();
            if (byId != null && numbered == byName.size()) return;
            numbered = byName.size();
            idOf = new IdentityHashMap<>();
            if (vanillaIds.isEmpty()) {
                byId = new ArrayList<>(byName.values());
                for (int i = 0; i < byId.size(); i++) idOf.putIfAbsent(byId.get(i), i);
                return;
            }
            int next = java.util.Collections.max(vanillaIds.values()) + 1;
            byId = new ArrayList<>(java.util.Collections.nCopies(next, (V) null));
            for (var e : byName.entrySet()) {
                Integer fixed = "minecraft".equals(e.getKey().getNamespace()) ? vanillaIds.get(e.getKey().getPath()) : null;
                if (fixed == null) {
                    fixed = byId.size();
                    byId.add(e.getValue());
                } else {
                    byId.set(fixed, e.getValue());
                }
                idOf.putIfAbsent(e.getValue(), fixed);
            }
        }

        /** A biome's place among the registered ones, for the biome that finds no number free any more. */
        public int mcc$place(V value) {
            return numberOf(value);
        }

        /** 1.12's {@code Biome.getIdForBiome} is this registry's number: they are one here too, kept by the biomes ({@code Biome.mcc$setId}). */
        @Override
        protected boolean mcc$numberStore() {
            return this == (Reg<?>) BIOMES;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected com.google.common.collect.BiMap<Integer, V> mcc$numbers() {
            return (com.google.common.collect.BiMap<Integer, V>) (Object) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$idTable();
        }

        @Override
        protected java.util.BitSet mcc$taken() {
            return legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$takenIds();
        }

        @Override
        protected void mcc$setNumber(int id, V value) {
            legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$setId(id, (legacyconnector.v1_12_2.net.minecraft.world.biome.Biome) (Object) value);
        }

        @Override
        protected void mcc$dropNumber(int id) {
            legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$dropId(id);
        }

        @Override
        protected void mcc$nameOnly(V value) {
            if (mcc$numberStore()) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$nameOnly((legacyconnector.v1_12_2.net.minecraft.world.biome.Biome) (Object) value);
        }

        @Override
        protected void mcc$dropName(ResourceLocation name) {
            take(name);
        }

        @Override
        public int getID(V value) {
            // not under this registry's lock: the biomes' numbers have their own, and are given while the registry is walked
            if (mcc$numberStore()) {
                legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome = (legacyconnector.v1_12_2.net.minecraft.world.biome.Biome) (Object) value;
                if (biome == null) return -1;
                if (containsValue(value)) return legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(biome);
                Integer known = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$knownId(biome);
                return known == null ? -1 : known;
            }
            // a stand-in joins the registry when it is first asked for: builds from before the tables numbered in that order (mcc$earlier). Not under this
            // registry's lock, adopting takes Vanilla1122's, which registering holds before this one
            if (type == Item.class && value instanceof Item item && !containsValue(value)) Vanilla1122.adoptStandIn(item);
            int id = game == null ? numberOf(value) : gameNumberOf(value);
            if (id < 0) {
                V fallback = mcc$defaultKey != null ? defaultValue() : this == BLOCKS ? find(AIR) : this == POTION_TYPES ? find(EMPTY) : null;
                if (fallback != null && fallback != value) return game == null ? numberOf(fallback) : gameNumberOf(fallback);
            }
            return id;
        }

        private synchronized int numberOf(V value) {
            numbering();
            Integer id = idOf.get(value);
            var now = world.get(this);
            return id == null ? -1 : now == null ? id : now.table.own(id);
        }

        /** A stand-in for a modern item or block has its number whether it is in the registry or not ({@link Vanilla1122#standIn}). */
        private synchronized int gameNumberOf(V value) {
            if (value == null) return -1;
            var now = world.get(this);
            ResourceLocation name = byValue.get(value), old = null, today = null;
            if (name == null && (name = answered.get(value)) != null && byName.containsKey(name)) name = null; // another holds it now
            int place = modernPlace(value);
            if (place >= 0 && value instanceof Item item) {
                // made from the modern item and called by today's name (magma_block): it is what 1.12.2 called magma
                String path = Vanilla1122.oldName((net.minecraft.world.item.Item) item.mcc$vanillaModern);
                if (path != null) old = new ResourceLocation("minecraft", path);
            }
            if (now != null && !now.earlier.isEmpty()) {
                // which of its names an earlier build had it under depended on who asked first
                if (type == Item.class && modernOf(value) instanceof net.minecraft.world.item.Item modern && !Numbers1122.hosts(modern)) {
                    String path = Vanilla1122.oldName(modern);
                    if (path != null) old = new ResourceLocation("minecraft", path);
                    var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern);
                    if (path != null && gameNumber(new ResourceLocation(key.toString())) == null) today = new ResourceLocation(key.toString());
                }
                for (ResourceLocation n : new ResourceLocation[] {name, old, today}) {
                    Integer number = n == null ? null : now.earlier.get(n);
                    if (number != null && isNamed(n, value, place)) return number;
                }
            }
            for (ResourceLocation n : new ResourceLocation[] {name, old}) {
                Integer number = n == null ? null : gameNumber(n);
                if (number == null || !isNamed(n, value, place)) continue;
                if (now == null || now.earlierAt(number) == null) return number;
                // a world of an earlier build has something else there: what that build had not numbered has the table's
                if (place < 0) place = placeOf(modernOf(value));
            }
            if (place >= 0) return now == null ? Numbers1122.MODERN + place : now.table.modern(place);
            if (name == null) return -1;
            countOwn();
            Integer number = ownOf.get(name);
            return number == null ? -1 : now == null ? number : now.table.own(number);
        }

        /** The modern game uses some of the old names for other things (its pumpkin has no face): the number is the one's that holds the name here. */
        private boolean isNamed(ResourceLocation name, V value, int place) {
            V holder = byName.get(name);
            return place < 0 || holder == null || holder == value || modernOf(holder) == modernOf(value);
        }

        private static int placeOf(Object modern) {
            if (modern instanceof net.minecraft.world.item.Item item) return net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item);
            return modern instanceof net.minecraft.world.level.block.Block block ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getId(block) : -1;
        }

        /** Not under this registry's lock where a stand-in may have to be made: that takes the lock of Vanilla1122, which registering holds before this one. */
        private V gameValue(int id) {
            if (id < 0) return null;
            var now = world.get(this);
            ResourceLocation name = now == null ? null : now.earlierAt(id);
            if (name == null && id < gameNames.length && gameNames[id] != null) {
                name = gameNames[id];
                if (now != null && now.earlier.containsKey(name)) return null; // it has another number in this world, and nobody has this one
            }
            if (name != null) {
                synchronized (this) {
                    V known = byName.get(name);
                    if (known != null) return known;
                }
                return find(name);
            }
            int code = now == null ? 0 : now.table.at(id);
            if (code < 0) return modernAt(-code - 1);
            // nobody has the number in this world: neither has who had it at the start
            int own = code > 0 ? code - 1 : now != null && (now.table.knows(id) || id >= Numbers1122.MODERN) ? -1 : id;
            if (own < 0) return null;
            synchronized (this) {
                countOwn();
                int at = own - firstOwn;
                if (at >= 0 && at < ownAt.size()) return now != null && now.earlier.containsKey(ownAt.get(at)) ? null : named(ownAt.get(at));
            }
            return now == null && own >= Numbers1122.MODERN ? modernAt(own - Numbers1122.MODERN) : null;
        }

        @Override
        public int getID(ResourceLocation name) {
            V v;
            synchronized (this) {
                ensureVanilla();
                v = named(name);
            }
            if (v == null) v = defaultValue();
            return v == null ? -1 : getID(v);
        }

        @Override
        public V getValue(int id) {
            if (mcc$numberStore()) return biomeOf(id);
            V v = game != null ? gameValue(id) : numberedValue(id);
            return v != null ? v : defaultValue();
        }

        /** The entry of the builder's default key (Forge's setDefaultKey): the answer for what is unknown; null without one. */
        private V defaultValue() {
            return mcc$defaultKey == null ? null : find(mcc$defaultKey);
        }

        @SuppressWarnings("unchecked")
        private V biomeOf(int id) {
            return (V) (Object) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getBiomeForId(id);
        }

        private synchronized V numberedValue(int id) {
            numbering();
            var now = world.get(this);
            if (now != null) id = now.table.at(id) > 0 ? now.table.at(id) - 1 : now.table.knows(id) ? -1 : id;
            return id >= 0 && id < byId.size() ? byId.get(id) : null;
        }

        @Override
        public boolean isLocked() {
            return locked;
        }

        /** Only a mod's own registry is ever locked: the game's take what a mod registers late, as the bridges do with it what still can be done. */
        private volatile boolean locked;

        @Override
        public void freeze() {
            locked = CUSTOM.contains(this);
        }

        @Override
        public void unfreeze() {
            locked = false;
        }

        @Override
        public synchronized void mcc$unasked(Runnable write) {
            boolean was = locked;
            locked = false;
            try {
                write.run();
            } finally {
                locked = was;
            }
        }

        @Override
        public V remove(ResourceLocation key) {
            if (locked) throw new IllegalStateException("Attempted to remove from the registry to late.");
            V v = take(key);
            if (v != null && mcc$numberStore()) {
                Integer id = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$knownId((legacyconnector.v1_12_2.net.minecraft.world.biome.Biome) (Object) v);
                if (id != null) mcc$dropNumber(id);
            }
            return v;
        }

        @Override
        public void clear() {
            if (locked) throw new IllegalStateException("Attempted to clear the registry to late.");
            super.clear();
        }

        private synchronized V take(ResourceLocation key) {
            shared.remove(key);
            own.remove(key);
            V v = byName.remove(key);
            if (v != null) byValue.remove(v);
            byId = null;
            counted = -1;
            valuesSnapshot = null;
            return v;
        }

        @Override
        public Class<V> getRegistrySuperType() {
            return type;
        }

        @Override
        protected synchronized void mcc$register(V value) {
            if (value == null) return; // a synthesized builder that produced nothing
            ResourceLocation name = value.getRegistryName();
            if (name == null) {
                LOG.warn("Ignoring an unnamed {} registration: {}", type.getSimpleName(), value);
                return;
            }
            if (locked) {
                V there = byName.get(name);
                // the same object again, or another under a name that may not change hands, had their own answers before the lock was asked
                if (there != value && (there == null || allowOverrides)) {
                    throw new IllegalStateException(String.format("The object %s (name %s) is being added too late.", value, name));
                }
            }
            // Another version's hybrid block or its plain item block (an add-on's block extending a 1.7.10 mod's): registered through that version,
            // under this name; the registry keeps the view, so the add-on's lookups find it (Hybrid)
            if (!byValue.containsKey(value) && (value instanceof HybridBlock1122 hb && hb.register(name)
                    || value instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock ib && ItemBridge1122.registerHybridItemBlock(ib, name))) {
                byName.put(name, value);
                byValue.put(value, name);
                byId = null;
                counted = -1;
                valuesSnapshot = null;
                mcc$added(value);
                return;
            }
            // the game's sounds were registered before any mod was made: a sound registered in a mod's constructor comes after them
            if (type == legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.class) ensureVanilla();
            // as its recipes and potion types: a mod's under one of their names takes its place
            if ((this == RECIPES || this == POTION_TYPES) && "minecraft".equals(name.getNamespace())) ensureVanilla();
            // A lookup may have exposed a native block before the legacy registration event arrived.
            // Keep the original registration callback and its position in the legacy registry.
            if ("minecraft".equals(name.getNamespace())) vanillaFirst();
            V seen = byName.get(name);
            boolean replacesStandIn = seen instanceof Vanilla1122.StandIn && !"minecraft".equals(name.getNamespace());
            if (replacesStandIn) {
                byValue.remove(seen);
                byId = null;
                counted = -1;
            } else if (seen != null) {
                V first = seen;
                // A mod's block, item or potion under a vanilla name replaced the vanilla entry in 1.12 (Forge's override): the vanilla modern
                // block or effect runs the mod's object from now on, and the name, its id and the vanilla constants answer it (VanillaSwap1122)
                if (first != value && "minecraft".equals(name.getNamespace()) && allowOverrides && vanillaSwap(first, value)) {
                    byName.put(name, value);
                    byValue.remove(first);
                    byValue.put(value, name);
                    byId = null;
                    counted = -1;
                    valuesSnapshot = null;
                    if (first instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> old) replaced(old, value);
                    mcc$added(value);
                    return;
                }
                // The fallback, where the vanilla block cannot hold the mod's (another set of states, tile entities): the mod's block is registered in
                // the mod's own namespace, so the mod's items and code that use it work as they did (the world's vanilla block does not run it).
                if (first != value && name.getNamespace().equals("minecraft") && value instanceof legacyconnector.v1_12_2.net.minecraft.block.Block
                        && value instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> impl
                        && (first.getClass().getName().startsWith("legacyconnector.v1_12_2.net.minecraft.") || first instanceof Vanilla1122.StandIn)) {
                    String modId = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
                    ResourceLocation alias = new ResourceLocation(modId, name.getResourcePath());
                    if (!modId.equals("minecraft") && !byName.containsKey(alias)) {
                        LOG.info("Block {} of {} overrides the vanilla block of that name; registered as {}", value.getClass().getName(), modId, alias);
                        ReplacedBlocks1122.replaced(name.getResourcePath(), (legacyconnector.v1_12_2.net.minecraft.block.Block) value);
                        impl.mcc$overrideName(alias);
                        name = alias;
                    }
                }
            }
            if (!replacesStandIn && byName.containsKey(name) && overrides(byName.get(name), value, name)) {
                V first = byName.get(name);
                // Forge 1.12's ForgeRegistry.add on a registry that allows overrides (blocks and items): the later object takes the name and
                // the first one's numeric id (byName keeps the key's place, so the numbering does not move); the first one's delegate follows
                byName.put(name, value);
                byValue.remove(first);
                byValue.put(value, name);
                byId = null;
                counted = -1;
                valuesSnapshot = null;
                if (first instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> old) replaced(old, value);
                // the modern block, item, effect or entity type made for the first object now runs the later one (no second modern entry
                // under the id); registries whose bridge reads the registry later (recipes, biomes, sounds, enchantments, mods' own) take it as
                // a new registration, the first one is no longer in the registry
                if (value instanceof legacyconnector.v1_12_2.net.minecraft.block.Block b) BlockBridge1122.adoptOverride((legacyconnector.v1_12_2.net.minecraft.block.Block) first, b);
                else if (value instanceof Item i) ItemBridge1122.adoptOverride((Item) first, i);
                else if (value instanceof legacyconnector.v1_12_2.net.minecraft.potion.Potion p) {
                    org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.adoptOverride((legacyconnector.v1_12_2.net.minecraft.potion.Potion) first, p);
                } else if (value instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry e) {
                    org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.adoptOverride((legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry) first, e);
                } else {
                    LOG.info("Registry override: {} {} now {} in place of {} (by {})", type == null ? "entry" : type.getSimpleName(), name,
                            value.getClass().getName(), first.getClass().getName(),
                            legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId());
                    onRegister.accept(value);
                }
                mcc$added(value);
                if (value instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry entry) entry.mcc$registered();
                if (value instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$registered(biome);
                return;
            }
            if (!replacesStandIn && byName.containsKey(name)) {
                V first = byName.get(name);
                if (first != value && this == ENTITIES && "minecraft".equals(name.getNamespace())) {
                    // a mod's class under the name of one of 1.12.2's mobs: the game's keeps the name, and the mod's mobs get a type they are saved with
                    LOG.info("{} {} stays the game's; the one a mod registers under the name has a type of its own", type.getSimpleName(), name);
                    onRegister.accept(value);
                    return;
                }
                // the same object registered again (a mod that fills the event from two paths) is a no-op, as in Forge
                if (first != value) LOG.warn("{} {} registered twice; keeping the first (other instance of {}, first was {})", type.getSimpleName(), name, value.getClass().getName(), first.getClass().getName());
                return;
            }
            byName.put(name, value);
            byValue.put(value, name);
            valuesSnapshot = null;
            onRegister.accept(value);
            mcc$added(value);
            if (value instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry entry) entry.mcc$registered();
            if (value instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$registered(biome);
        }

        /**
         * Whether {@code value} replaces {@code first} under {@code name}: Forge's registries allowed overrides (RegistryBuilder's default;
         * GameData built only the villager professions with disableOverrides()). A mod's object never replaces the game's own (the
         * vanilla-name rule above), except a recipe (GameRecipes1122 writes it in the game's place), and the same object again is a no-op.
         */
        private boolean overrides(V first, V value, ResourceLocation name) {
            if (first == value) return false;
            // (an entity under a name 1.12.2 itself did not have is a mod's, GameNamed1122)
            boolean gameNamed = "minecraft".equals(name.getNamespace());
            if (gameNamed && this != RECIPES && !(this == ENTITIES && !isVanillaEntity(name.getPath()))) return false;
            // a vanilla stand-in or a modern item's view: nothing of a mod's to rebind
            if (first instanceof Vanilla1122.StandIn || first instanceof Item i && i.mcc$vanillaModern != null) return false;
            if (!allowOverrides) return false;
            // both of the registry's type (a block and an item never replace each other)
            return type == null || type.isInstance(first) && type.isInstance(value);
        }

        /**
         * A mod's registration under a vanilla name: the vanilla entries and constants go in first, so the mod's object replaces the vanilla
         * one and the constants it repoints are the ones the game keeps (as in Forge, where vanilla was registered before any mod). Answers
         * whether this registry has vanilla constants to load.
         */
        private boolean vanillaFirst() {
            String owner = this == BLOCKS ? "Blocks" : this == ITEMS ? "Items" : this == POTIONS ? "MobEffects" : null;
            if (owner == null) return false;
            try {
                Class.forName("legacyconnector.v1_12_2.net.minecraft.init." + owner, true, legacyconnector.v1_12_2.net.minecraft.potion.Potion.class.getClassLoader());
                return true;
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        }

        /** A mod's object under a vanilla name: whether the vanilla modern entry now runs it (VanillaSwap1122). */
        private static boolean vanillaSwap(Object first, Object value) {
            if (first instanceof legacyconnector.v1_12_2.net.minecraft.block.Block o && value instanceof legacyconnector.v1_12_2.net.minecraft.block.Block r) {
                return VanillaSwap1122.adoptBlock(o, r);
            }
            if (first instanceof legacyconnector.v1_12_2.net.minecraft.potion.Potion o && value instanceof legacyconnector.v1_12_2.net.minecraft.potion.Potion r) {
                return VanillaSwap1122.adoptPotion(o, r);
            }
            if (first instanceof legacyconnector.v1_12_2.net.minecraft.potion.PotionType o && value instanceof legacyconnector.v1_12_2.net.minecraft.potion.PotionType r) {
                VanillaSwap1122.adoptPotionType(o, r);
                return true;
            }
            if (first instanceof Item o && value instanceof Item r && o.mcc$vanillaModern != null) {
                VanillaSwap1122.adoptItem(o, r);
                return true;
            }
            return false;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void replaced(legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> old, legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<?> value) {
            ((legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl) old).mcc$replacedBy(value);
        }

        @SafeVarargs
        @Override
        public final void registerAll(V... values) {
            for (V v : values) register(v);
        }

        @Override
        public boolean containsKey(ResourceLocation key) {
            return find(key) != null;
        }

        @Override
        public synchronized boolean containsValue(V value) {
            return byValue.containsKey(value);
        }

        /** The block registry has a default: an unknown name gave air in 1.12, never null (Bonsai Trees builds states from missing blocks). */
        @Override
        public V getValue(ResourceLocation key) {
            V v = find(key);
            if (v == null && key != null) {
                ResourceLocation aliased = mcc$dealias(key);
                if (aliased != null && !aliased.equals(key)) v = find(aliased);
            }
            if (v == null && mcc$defaultKey != null) return defaultValue();
            if (v == null && key != null && this == POTION_TYPES) return find(EMPTY); // the other registry of the game with a default
            return v == null && key != null && type == Block.class ? find(new ResourceLocation("minecraft", "air")) : v;
        }

        /** What {@link #answer} says for names nothing is registered under. */
        private final Map<ResourceLocation, V> answers = new LinkedHashMap<>();
        private final Map<V, ResourceLocation> answered = new IdentityHashMap<>();

        /**
         * The name finds this value while nothing is registered under it; the value is no entry: not listed, no modern counterpart. A block or item has a
         * number like a registered one, which it was in the original mod: a stack an add-on saves by number would be nothing when it is read.
         */
        public synchronized void answer(ResourceLocation key, V value) {
            answers.put(key, value);
            answered.put(value, key);
            changed();
        }

        /** What is registered under the name, or null. */
        public V find(ResourceLocation key) {
            boolean remembers = remembers(key);
            if (remembers) {
                V known = asked.get(key);
                if (known != null) return known;
                if (absent.has(key)) return null;
            }
            Object asking = remembers ? absent.asking() : null;
            synchronized (this) {
                ensureVanilla();
                V known = byName.get(key);
                // one only the layer asked for so far gets its place now that somebody else does, in make
                if (known != null && !unasked.contains(key) && (hidden == null || !hidden.test(known))) {
                    if (remembers && hidden == null) asked.put(key, known);
                    return known;
                }
            }
            // Making a vanilla wrapper takes Vanilla1122's lock, whose own methods hold it while they take this registry's: taken in the other
            // order here, the render thread (tooltips for the search tree) and the server thread froze each other for good.
            Vanilla1122.ensureLoaded(); // the same for the constants' initializers, which make waits for
            synchronized (makersLock()) {
                V made = make(key);
                // an item of a bridged mod may get another name while a world loads (the game's aliases)
                if (made == null && remembers && !BRIDGED_NAMESPACES.contains(key.getNamespace())) absent.add(key, asking);
                return made;
            }
        }

        @SuppressWarnings("unchecked")
        private synchronized V make(ResourceLocation key) {
            Vanilla1122.ensureLoaded();
            V v = byName.get(key);
            if (v != null && !unasked.isEmpty() && unasked.remove(key)) {
                byName.remove(key);
                byName.put(key, v);
                valuesSnapshot = null;
            }
            if (v != null && hidden != null && hidden.test(v)) v = null;
            if (v == null) v = answers.get(key);
            if (v == null && key != null && "minecraft".equals(key.getNamespace()) && type == legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class) {
                // the constant's own name, which earlier builds of the layer answered as the registry name (a config file written then)
                v = byName.get(new ResourceLocation("minecraft", VanillaBiomeNames1122.registryPath(key.getPath())));
            }
            if (v == null && key != null && "minecraft".equals(key.getNamespace()) && (type == Block.class || type == Item.class)) {
                // a vanilla name nobody asked for through Blocks/Items yet
                Object made = type == Block.class ? Vanilla1122.blockByName(key.getPath()) : Vanilla1122.itemByName(key.getPath());
                v = (V) made;
            }
            if (v == null && key != null && type == Block.class && !"minecraft".equals(key.getNamespace())) {
                var id = net.minecraft.resources.ResourceLocation.tryBuild(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(key.getNamespace()), key.getPath());
                var host = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
                if (id != null && host.containsKey(id)) {
                    var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(host, id);
                    // Reading a native registry entry must not register its wrapper back into the host.
                    if (!(modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) {
                        v = (V) Vanilla1122.standInBlock(modern);
                        registerVanilla(v);
                    }
                }
            }
            if (v == null && key != null && type == Item.class && !BRIDGED_NAMESPACES.isEmpty() && BRIDGED_NAMESPACES.contains(key.getNamespace())) {
                // an item of a modern mod a bridge stands in for a legacy library with (Patchouli's guide book): wrapped like a vanilla one
                var id = net.minecraft.resources.ResourceLocation.tryBuild(key.getNamespace(), key.getPath());
                var modern = id == null ? java.util.Optional.<net.minecraft.world.item.Item>empty() : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id);
                if (modern.isPresent()) v = (V) Vanilla1122.itemForModern(modern.get());
            }
            if (v == null && key != null && type == Item.class && !"minecraft".equals(key.getNamespace())) {
                // an item of any other mod of today, as its blocks above: the object a stack of it has
                var id = net.minecraft.resources.ResourceLocation.tryBuild(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(key.getNamespace()), key.getPath());
                var host = net.minecraft.core.registries.BuiltInRegistries.ITEM;
                var modern = id == null || !host.containsKey(id) ? null : org.kylebeep.legacyconnector.core.host.HostRegistries.get(host, id);
                if (modern != null && !Numbers1122.hosts(modern) && org.kylebeep.legacyconnector.core.crossversion.CrossVersion.foreignBase("1.12.2", modern) == modern) {
                    Object[] variant = Vanilla1122.legacyVariant(modern);
                    // not registered: who walks the registry sees what it saw before
                    if (variant == null) v = (V) Vanilla1122.standIn(modern);
                    else if (Integer.valueOf(0).equals(variant[1])) v = (V) variant[0];
                    if (v != null && hidden == null && remembers(key)) asked.put(key, v);
                }
            }
            if (v == null && key != null && type == legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe.class) {
                // a recipe of the game (vanilla's were in 1.12's registry): its view, not registered (the recipes change with every reload)
                v = (V) GameRecipe1122.byName(key);
            }
            if (v == null && key != null && "minecraft".equals(key.getNamespace()) && type == legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.class) {
                // a vanilla sound nobody asked for through SoundEvents yet (a packet names it): wrap the modern event
                var id = net.minecraft.resources.ResourceLocation.tryBuild("minecraft", key.getPath());
                var modern = id == null ? null : org.kylebeep.legacyconnector.core.host.HostRegistries.get(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT, id);
                if (modern != null) {
                    var legacy = new legacyconnector.v1_12_2.net.minecraft.util.SoundEvent(key);
                    legacy.mcc$modern = modern;
                    legacy.setRegistryName(key);
                    v = (V) legacy;
                    registerVanilla(v);
                }
            }
            return v;
        }

        /** Forge's registries with a default name it for an object they do not have (and for null): "air" for blocks, "empty" for potion types. */
        @Override
        public ResourceLocation getKey(V value) {
            ResourceLocation key = mcc$name(value);
            return key != null ? key : mcc$defaultKey != null ? mcc$defaultKey : this == BLOCKS ? AIR : this == POTION_TYPES ? EMPTY : null;
        }

        /** The name the object is registered under, null when it is not. */
        public ResourceLocation mcc$name(V value) {
            ResourceLocation known = AbsentNames.closed() ? byValue.published(value) : null;
            return known != null ? known : keyOf(value);
        }

        private synchronized ResourceLocation keyOf(V value) {
            ensureVanilla();
            ResourceLocation key = byValue.get(value);
            if (key == null && value instanceof GameRecipe1122 game) return game.getRegistryName();
            // a stand-in for a modern vanilla item 1.12.2 never had (copper ingot) is named but joins the registry only once its numeric id is
            // asked: mods that hash their stacks by registry name (NTM's ComparableStack) would otherwise swap it for a stick
            if (key == null && value instanceof Item item && item.mcc$vanillaModern != null) return item.getRegistryName();
            // the same for the stand-in of a modern block the world holds (moss, azalea, cave vines): mods name every state they meet
            // (a map mod's block colours read Block.REGISTRY.getNameForObject and failed on each such block)
            if (key == null && value instanceof legacyconnector.v1_12_2.net.minecraft.block.Block block
                    && block.mcc$modern instanceof net.minecraft.world.level.block.Block
                    && !(block.mcc$modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return block.getRegistryName();
            return key;
        }

        /**
         * The game's potions and enchantments by their numbers, as 1.12.2 lists them, and behind them the mods' as they came. Blocks and items stay in the
         * order they joined: an item of a block joins when it is first asked for, so a mod that walks the blocks while it loads decides that order, and
         * with it the numbers of worlds of earlier builds ({@link #mcc$earlier}).
         */
        private java.util.List<Map.Entry<ResourceLocation, V>> inGameOrder() {
            return inOrderOf(vanillaIds);
        }

        /** Blocks or items by 1.12.2's numbers: for a list that is only shown (a creative tab). */
        public synchronized java.util.List<V> mcc$shownOrder() {
            ensureVanilla();
            java.util.List<V> out = new ArrayList<>(byName.size());
            for (var e : inOrderOf(game)) out.add(e.getValue());
            return out;
        }

        private java.util.List<Map.Entry<ResourceLocation, V>> inOrderOf(Map<String, Integer> numbers) {
            java.util.List<Map.Entry<ResourceLocation, V>> out = new ArrayList<>(byName.entrySet());
            if (numbers.isEmpty()) return out;
            out.sort(java.util.Comparator.comparingInt(e -> "minecraft".equals(e.getKey().getNamespace()) ? numbers.getOrDefault(e.getKey().getPath(), Integer.MAX_VALUE) : Integer.MAX_VALUE));
            return out;
        }

        /** A mod goes through it: too early for an item that lists its subtypes while the mods load. */
        private void walked() {
            if (this == BLOCKS || this == ITEMS) org.kylebeep.legacyconnector.core.RegistryWalk.starts();
        }

        /** The entries in {@code getKeys}' order: built with {@link #valuesSnapshot} and as old as it. */
        private java.util.List<Map.Entry<ResourceLocation, V>> entriesSnapshot;
        /** The values of {@link #valuesSnapshot} without the second name of one that has two, and the snapshot they are of. */
        private java.util.List<V> distinct, distinctOf;

        /** The entries as they are now, never changed afterwards: every change of the registry clears {@link #valuesSnapshot}. */
        private synchronized java.util.List<Map.Entry<ResourceLocation, V>> entriesNow() {
            ensureVanilla();
            // one immutable snapshot per change of the registry: mods scan it per call (EntityList.getKey per entity per tick), and a copy per call
            // was a fifth of the server thread of a 1.12.2 pack
            if (valuesSnapshot == null) {
                java.util.List<Map.Entry<ResourceLocation, V>> entries = new ArrayList<>(byName.size());
                java.util.List<V> values = new ArrayList<>(byName.size());
                for (var e : inGameOrder()) {
                    entries.add(new java.util.AbstractMap.SimpleImmutableEntry<>(e.getKey(), e.getValue()));
                    values.add(e.getValue());
                }
                entriesSnapshot = entries;
                valuesSnapshot = Collections.unmodifiableList(values);
            }
            return entriesSnapshot;
        }

        private synchronized java.util.List<V> distinctValues() {
            entriesNow();
            if (distinctOf != valuesSnapshot) {
                distinct = new ArrayList<>(new java.util.LinkedHashSet<>(valuesSnapshot));
                distinctOf = valuesSnapshot;
            }
            return distinct;
        }

        private synchronized int names() {
            ensureVanilla();
            return byName.size();
        }

        private synchronized boolean hasName(Object name) {
            ensureVanilla();
            return byName.containsKey(name);
        }

        private synchronized boolean hasEntry(Object o) {
            ensureVanilla();
            return o instanceof Map.Entry<?, ?> e && e.getValue() != null && e.getValue().equals(byName.get(e.getKey()));
        }

        private synchronized boolean hasValue(Object value) {
            ensureVanilla();
            ResourceLocation name = byValue.get(value);
            // a value under two names may be held by the other one
            return name != null && (byName.get(name) == value || byName.containsValue(value));
        }

        /**
         * Forge 1.12.2's {@code getKeys}, {@code getValuesCollection} and {@code getEntries} were read-only views of its table: one a mod keeps shows what
         * is registered later. A walk goes over the entries as they were when it began (a lookup in it may add one); size and lookup ask the table.
         */
        private <T> Set<T> view(java.util.function.Supplier<java.util.Iterator<T>> walk, java.util.function.IntSupplier size,
                java.util.function.Predicate<Object> holds) {
            return Collections.unmodifiableSet(new java.util.AbstractSet<T>() {
                @Override
                public java.util.Iterator<T> iterator() {
                    walked();
                    return walk.get();
                }

                @Override
                public int size() {
                    return size.getAsInt();
                }

                @Override
                public boolean contains(Object o) {
                    return holds.test(o);
                }
            });
        }

        @Override
        public synchronized Set<ResourceLocation> getKeys() {
            ensureVanilla();
            return view(() -> entriesNow().stream().map(Map.Entry::getKey).iterator(), this::names, this::hasName);
        }

        /** A copy, as Forge's ({@code ImmutableList.copyOf}). */
        @Override
        public synchronized java.util.List<V> getValues() {
            walked();
            entriesNow();
            return valuesSnapshot;
        }

        @Override
        public synchronized java.util.Collection<V> getValuesCollection() {
            ensureVanilla();
            return view(() -> distinctValues().iterator(), () -> distinctValues().size(), this::hasValue);
        }

        @Override
        public java.util.Iterator<V> iterator() {
            walked();
            return walk();
        }

        @Override
        public synchronized Set<Map.Entry<ResourceLocation, V>> getEntries() {
            ensureVanilla();
            return view(() -> entriesNow().iterator(), this::names, this::hasEntry);
        }
    }
}
