package legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;

public class GameRegistry {
    public static void registerTileEntity(Class<? extends TileEntity> tileEntityClass, String id) {
        if (mcc$foreign(tileEntityClass, id)) return;
        TileEntityBridge1122.registerClass(tileEntityClass, id);
    }

    /** An add-on's tile entity class that extends another version's tile entity (its hybrid block's): registered with that version. */
    private static boolean mcc$foreign(Class<?> tileEntityClass, String id) {
        if (tileEntityClass == null || TileEntity.class.isAssignableFrom(tileEntityClass)) return false;
        var host = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.hybridHostOfClass(tileEntityClass);
        if (host == null) return false;
        host.registerTileClass(tileEntityClass, id);
        return true;
    }

    /**
     * 1.11.2: the id plus the ids older versions of the mod saved the tile under. Only the id is registered: the old ids only mattered for
     * loading worlds saved by those versions, which this host never reads.
     */
    public static void registerTileEntityWithAlternatives(Class<? extends TileEntity> tileEntityClass, String id, String... alternatives) {
        registerTileEntity(tileEntityClass, id);
    }

    public static void registerTileEntity(Class<? extends TileEntity> tileEntityClass, ResourceLocation key) {
        if (mcc$foreign(tileEntityClass, key.toString())) return;
        TileEntityBridge1122.registerClass(tileEntityClass, key.toString());
        TileEntityBridge1122.registerClass(tileEntityClass, key.getPath());
    }

    @SuppressWarnings("unchecked")
    public static <T extends IForgeRegistryEntry<T>> IForgeRegistry<T> findRegistry(Class<T> registryType) {
        // the shim's own profession class types the profession registry (it starts untyped, typed by the first class asked for)
        if (registryType == VillagerRegistry.VillagerProfession.class) org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.VILLAGER_PROFESSIONS.mcc$type("net.minecraftforge.fml.common.registry.VillagerRegistry$VillagerProfession");
        for (IForgeRegistry<?> reg : new IForgeRegistry<?>[] {ForgeRegistries.BLOCKS, ForgeRegistries.ITEMS, ForgeRegistries.POTIONS, ForgeRegistries.ENCHANTMENTS,
                ForgeRegistries.SOUND_EVENTS, ForgeRegistries.RECIPES, ForgeRegistries.BIOMES, ForgeRegistries.ENTITIES, ForgeRegistries.VILLAGER_PROFESSIONS,
                ForgeRegistries.POTION_TYPES}) {
            if (reg.getRegistrySuperType() == registryType) return (IForgeRegistry<T>) reg;
        }
        for (IForgeRegistry<?> reg : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.customRegistries()) {
            if (reg.getRegistrySuperType() == registryType) return (IForgeRegistry<T>) reg;
        }
        for (IForgeRegistry<?> reg : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.customRegistries()) {
            if (reg.getRegistrySuperType() != null && reg.getRegistrySuperType().getName().equals(registryType.getName())) return (IForgeRegistry<T>) reg;
        }
        String synthPrefix = "legacyconnector_synth.v1_12_2.";
        if (registryType.getName().startsWith(synthPrefix)) {
            // a registry typed by a synthesized class: typed by its legacy name when first asked for
            String legacy = registryType.getName().substring(synthPrefix.length());
            for (var reg : new org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.Reg<?>[] {
                    org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.VILLAGER_PROFESSIONS, org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.POTION_TYPES}) {
                if (reg.getRegistrySuperType() == null) reg.mcc$type(legacy);
                if (reg.getRegistrySuperType() != null && reg.getRegistrySuperType().getName().equals(registryType.getName())) return (IForgeRegistry<T>) reg;
            }
        }
        for (IForgeRegistry<?> reg : new IForgeRegistry<?>[] {ForgeRegistries.VILLAGER_PROFESSIONS, ForgeRegistries.POTION_TYPES}) {
            if (reg.getRegistrySuperType() != null && reg.getRegistrySuperType().getName().equals(registryType.getName())) return (IForgeRegistry<T>) reg;
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").warn("No registry for {}", registryType.getName());
        return null;
    }

    /** 1.8 to 1.10: the registry name of a block (null when it has none). */
    public static UniqueIdentifier findUniqueIdentifierFor(Block block) {
        var name = block == null ? null : block.getRegistryName();
        return name == null ? null : new UniqueIdentifier(name.getNamespace(), name.getPath());
    }

    /** 1.8 to 1.10: the registry name of an item (null when it has none). */
    public static UniqueIdentifier findUniqueIdentifierFor(Item item) {
        var name = item == null ? null : item.getRegistryName();
        return name == null ? null : new UniqueIdentifier(name.getNamespace(), name.getPath());
    }

    /**
     * 1.8 to 1.11: puts the mod's block or item in the place of a vanilla one. A block whose states do not fit the vanilla block is registered under the
     * mod's own name instead, as with 1.12's registry overrides (the log says so).
     */
    public static void addSubstitutionAlias(String nameToSubstitute, Type type, Object object) throws ExistingSubstitutionException {
        var name = new ResourceLocation(nameToSubstitute);
        if (type == Type.BLOCK) GameData.getBlockRegistry().mcc$substitute(name, (Block) object);
        else if (type == Type.ITEM) GameData.getItemRegistry().mcc$substitute(name, (Item) object);
    }

    /** 1.8 to 1.11: what a missing mapping or a substitution is about. */
    public enum Type {
        BLOCK, ITEM
    }

    /** 1.8 to 1.10: {@code modId:name} of a registered object. */
    public static final class UniqueIdentifier {
        public final String modId;
        public final String name;

        public UniqueIdentifier(String modId, String name) {
            this.modId = modId;
            this.name = name;
        }

        /** {@code modId:name}; without a colon it failed with this exception too. */
        public UniqueIdentifier(String string) {
            String[] parts = string.split(":");
            this.modId = parts[0];
            this.name = parts[1];
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof UniqueIdentifier u && u.modId.equals(modId) && u.name.equals(name);
        }

        @Override
        public int hashCode() {
            return modId.hashCode() * 31 + name.hashCode();
        }

        @Override
        public String toString() {
            return modId + ":" + name;
        }
    }

    /** Fills a static field with the registry object of that name once the registry events ran. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE})
    public @interface ObjectHolder {
        String value();
    }

    /** A named item stack populated after registry events and again before post-initialization. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface ItemStackHolder {
        String value();
        int meta() default 0;
        String nbt() default "";
    }

    public static void addShapedRecipe(ResourceLocation name, ResourceLocation group, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output, Object... params) {
        // the game's class, though it reads ore names too
        var primer = legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.parseShaped(params);
        var recipe = new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes(group == null ? "" : group.toString(), primer.width, primer.height, primer.input, output);
        recipe.setRegistryName(name);
        ForgeRegistries.RECIPES.register(recipe);
    }

    public static void addShapelessRecipe(ResourceLocation name, ResourceLocation group, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output,
            legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient... components) {
        var list = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.<legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient>create();
        for (var c : components) list.add(c);
        var recipe = new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes(group == null ? "" : group.toString(), output, list);
        recipe.setRegistryName(name);
        ForgeRegistries.RECIPES.register(recipe);
    }

    public static void addSmelting(legacyconnector.v1_12_2.net.minecraft.item.ItemStack input, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output, float xp) {
        legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.instance().addSmeltingRecipe(input, output, xp);
    }

    public static void addSmelting(Item input, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output, float xp) {
        addSmelting(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(input, 1, 32767), output, xp);
    }

    public static void addSmelting(Block input, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output, float xp) {
        addSmelting(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(input, 1, 32767), output, xp);
    }

    private static final java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.IFuelHandler> FUEL_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator> WORLD_GENERATORS = new java.util.ArrayList<>();
    private static final java.util.Map<legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator, Integer> WORLD_GENERATOR_WEIGHTS = new java.util.IdentityHashMap<>();
    /** Forge's name of the list in the order they run: mods read it by reflection. */
    private static java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator> sortedGeneratorList = WORLD_GENERATORS;

    /** The handler is asked for every fuel the modern furnaces look up (see {@code Fuel1122}). */
    public static void registerFuelHandler(legacyconnector.v1_12_2.net.minecraftforge.fml.common.IFuelHandler handler) {
        if (handler != null) FUEL_HANDLERS.add(handler);
    }

    /** The highest burn time any registered fuel handler gives the stack. */
    public static int getFuelValue(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        int value = 0;
        for (var h : FUEL_HANDLERS) value = Math.max(value, h.getBurnTime(stack));
        return value;
    }

    /** The handlers' burn time for a furnace whose own table names the stack or not: those that were asked last have no say then. */
    public static int mcc$fuelValue(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, boolean named, boolean gamesOwn) {
        int value = 0;
        for (var h : FUEL_HANDLERS) {
            if (named && mcc$askedLast(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(h.getClass()), gamesOwn)) continue;
            value = Math.max(value, h.getBurnTime(stack));
        }
        return value;
    }

    /** Whether the furnace of that version asked the handlers after its own table (Forge's patches of TileEntityFurnace). */
    public static boolean mcc$askedLast(String version, boolean gamesOwn) {
        return version.startsWith("1.8") || version.startsWith("1.9") || version.startsWith("1.10") || version.startsWith("1.11") && gamesOwn;
    }

    public static boolean mcc$hasFuelHandlers() {
        return !FUEL_HANDLERS.isEmpty();
    }

    /** Kept in Forge's order (by weight, then registration); they run once the layer generates 1.12 chunks. */
    public static synchronized void registerWorldGenerator(legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator generator, int modGenerationWeight) {
        if (generator == null || WORLD_GENERATOR_WEIGHTS.containsKey(generator)) return;
        WORLD_GENERATOR_WEIGHTS.put(generator, modGenerationWeight);
        WORLD_GENERATORS.add(generator);
        WORLD_GENERATORS.sort(java.util.Comparator.comparingInt(WORLD_GENERATOR_WEIGHTS::get));
    }

    public static synchronized java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator> mcc$worldGenerators() {
        return new java.util.ArrayList<>(WORLD_GENERATORS);
    }

    /**
     * Runs every registered world generator on one chunk, each with Forge's per-chunk random (seeded from the world seed and the chunk
     * position); mods call it to populate chunks of their own dimensions. A generator that throws is skipped (world generation must not fail).
     */
    public static void generateWorld(int chunkX, int chunkZ, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator chunkGenerator,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider chunkProvider) {
        if (world == null) return;
        long worldSeed = world.getSeed();
        java.util.Random fmlRandom = new java.util.Random(worldSeed);
        long xSeed = fmlRandom.nextLong() >> 2 + 1L;
        long zSeed = fmlRandom.nextLong() >> 2 + 1L;
        long chunkSeed = (xSeed * chunkX + zSeed * chunkZ) ^ worldSeed;
        for (var generator : mcc$worldGenerators()) {
            fmlRandom.setSeed(chunkSeed);
            try {
                generator.generate(fmlRandom, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
            } catch (RuntimeException | LinkageError e) {
                mcc$logGeneratorFailure(generator, e);
            }
        }
    }

    private static final java.util.Set<Class<?>> MCC$FAILED_GENERATORS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void mcc$logGeneratorFailure(Object generator, Throwable e) {
        if (MCC$FAILED_GENERATORS.add(generator.getClass())) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("World generator {} failed (reported once): {}", generator.getClass().getName(), e.toString());
        }
    }

    /** A stack of a named item ("modid:name"), with metadata, size and an NBT tag in JSON form (null or empty for none). */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack makeItemStack(String itemName, int meta, int stackSize, String nbtString) {
        if (itemName == null) throw new IllegalArgumentException("The itemName cannot be null");
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(itemName));
        if (item == null) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, stackSize, meta);
        if (nbtString != null && !nbtString.isEmpty()) {
            try {
                stack.setTagCompound(legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT.getTagFromJson(nbtString));
            } catch (legacyconnector.v1_12_2.net.minecraft.nbt.NBTException e) {
                throw new RuntimeException("Encountered an exception parsing ItemStack NBT string " + nbtString, e);
            }
        }
        return stack;
    }

    private static final java.util.Map<String, legacyconnector.v1_12_2.net.minecraftforge.fml.common.IEntitySelectorFactory> ENTITY_SELECTORS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Registers a mod's own target selector arguments (a selector with them is filtered by the factory's predicates). */
    public static void registerEntitySelector(legacyconnector.v1_12_2.net.minecraftforge.fml.common.IEntitySelectorFactory factory, String... args) {
        for (String arg : args) ENTITY_SELECTORS.put(arg, factory);
    }

    /** The factories of the mods' selector arguments, by argument. */
    public static java.util.Map<String, legacyconnector.v1_12_2.net.minecraftforge.fml.common.IEntitySelectorFactory> mcc$entitySelectors() {
        return ENTITY_SELECTORS;
    }
}
