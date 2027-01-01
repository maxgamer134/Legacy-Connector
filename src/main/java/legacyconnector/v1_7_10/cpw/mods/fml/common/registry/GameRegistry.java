package legacyconnector.v1_7_10.cpw.mods.fml.common.registry;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IFuelHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FuelBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.WorldGenBridge;

public class GameRegistry {
    public enum Type {
        BLOCK, ITEM
    }

    /** Forge's private registry of generators; DragonAPI's retrogen settings read it reflectively. */
    /** FML's list of fuel handlers, the one the furnaces ask: a mod may put its own list here by reflection (to override other mods' fuel values). */
    private static java.util.List<legacyconnector.v1_7_10.cpw.mods.fml.common.IFuelHandler> fuelHandlers = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static java.util.List<legacyconnector.v1_7_10.cpw.mods.fml.common.IFuelHandler> mcc$fuelHandlers() {
        return fuelHandlers;
    }

    private static final java.util.Set<IWorldGenerator> worldGenerators = new java.util.LinkedHashSet<>();
    private static final java.util.Map<IWorldGenerator, Integer> worldGeneratorIndex = new java.util.HashMap<>();
    /** Forge's generator list sorted by weight (read reflectively like {@code worldGenerators}). */
    private static final java.util.List<IWorldGenerator> sortedGeneratorList = new java.util.ArrayList<>();

    /** Forge recomputes {@code sortedGeneratorList} from the registered generators; callers invoke it reflectively. */
    private static void computeSortedGeneratorList() {
        java.util.List<IWorldGenerator> sorted = new java.util.ArrayList<>(worldGenerators);
        sorted.sort(java.util.Comparator.comparingInt(g -> worldGeneratorIndex.getOrDefault(g, 0)));
        sortedGeneratorList.clear();
        sortedGeneratorList.addAll(sorted);
    }

    public static void registerWorldGenerator(IWorldGenerator generator, int modGenerationWeight) {
        synchronized (worldGenerators) {
            // a set in FML: a second registration of the same generator only changes its weight (WorldGenBridge)
            worldGenerators.add(generator);
            worldGeneratorIndex.put(generator, modGenerationWeight);
            computeSortedGeneratorList();
        }
        WorldGenBridge.register(generator, modGenerationWeight);
        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.generatorRegistered();
    }

    /**
     * Runs every registered world generator for one chunk with FML's per-chunk seeding. Forge called it from {@code Chunk.populateChunk};
     * here the engine does that itself, so this is for mods that run the generators on a chunk of their own making (retrogen, structures).
     */
    public static void generateWorld(int chunkX, int chunkZ, legacyconnector.v1_7_10.net.minecraft.world.World world,
            legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider chunkGenerator, legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider chunkProvider) {
        long worldSeed = world.getSeed();
        java.util.Random fmlRandom = new java.util.Random(worldSeed);
        long xSeed = fmlRandom.nextLong() >> 2 + 1L;
        long zSeed = fmlRandom.nextLong() >> 2 + 1L;
        long chunkSeed = (xSeed * chunkX + zSeed * chunkZ) ^ worldSeed;
        java.util.List<IWorldGenerator> generators;
        synchronized (worldGenerators) {
            generators = new java.util.ArrayList<>(sortedGeneratorList);
        }
        for (IWorldGenerator generator : generators) {
            fmlRandom.setSeed(chunkSeed);
            generator.generate(fmlRandom, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        }
    }

    /** FML 1.7.2's announced but never written id alias: the method was empty there too. */
    public static void addAlias(String alias, String forName, Type type) {
    }

    /** What each registry has a substitute for already (FML's persistent substitutions), by type and name. */
    private static final java.util.Map<Type, java.util.Map<String, Object>> SUBSTITUTIONS = new java.util.EnumMap<>(Type.class);

    /**
     * Puts {@code object}, a block or item of a subclass of the one it replaces and not registered itself, in place of the block or item named
     * {@code nameToSubstitute}: the same swap as writing the registry's tables, with FML's checks and exceptions.
     */
    public static synchronized void addSubstitutionAlias(String nameToSubstitute, Type type, Object object) throws ExistingSubstitutionException {
        var substitutions = SUBSTITUTIONS.computeIfAbsent(type, t -> new java.util.HashMap<>());
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry");
        if (substitutions.containsKey(nameToSubstitute) || substitutions.containsValue(object)) {
            log.error("The substitution of {} has already occured. You cannot duplicate substitutions", nameToSubstitute);
            throw new ExistingSubstitutionException(nameToSubstitute, object);
        }
        var registry = type == Type.BLOCK ? Block.blockRegistry : Item.itemRegistry;
        Object original = registry.containsKey(nameToSubstitute) ? registry.getObject(nameToSubstitute) : null;
        if (original == null) throw new NullPointerException("The replacement target is not present. This won't work");
        if (!original.getClass().isAssignableFrom(object.getClass())) {
            log.error("The substitute {} for {} (type {}) is type incompatible. This won't work", object.getClass().getName(), nameToSubstitute,
                    original.getClass().getName());
            throw new IncompatibleSubstitutionException(nameToSubstitute, object, original);
        }
        if (registry.getIDForObject(object) != -1) {
            log.error("The substitute {} for {} is registered into the game independently. This won't work", object.getClass().getName(), nameToSubstitute);
            throw new IllegalArgumentException("The object substitution is already registered. This won't work");
        }
        substitutions.put(nameToSubstitute, object);
        registry.putObject(nameToSubstitute, object);
    }

    public static void registerFuelHandler(IFuelHandler handler) {
        FuelBridge.register(handler);
    }

    public static void registerItem(Item item, String name) {
        registerItem(item, name, null);
    }

    public static Item registerItem(Item item, String name, String modId) {
        ItemBridge.register(item, name, BlockBridge.givenModId(modId));
        BlockBridge.aliasGivenModId(item, null, modId);
        return item;
    }

    public static Block registerBlock(Block block, String name) {
        return registerBlock(block, ItemBlock.class, name);
    }

    public static Block registerBlock(Block block, Class<? extends ItemBlock> itemclass, String name) {
        return registerBlock(block, itemclass, name, (String) null);
    }

    public static Block registerBlock(Block block, Class<? extends ItemBlock> itemclass, String name, String modId, Object... itemCtorArgs) {
        BlockBridge.register(block, itemclass, name, BlockBridge.givenModId(modId), itemCtorArgs);
        BlockBridge.aliasGivenModId(null, block, modId);
        return block;
    }

    public static Block registerBlock(Block block, Class<? extends ItemBlock> itemclass, String name, Object... itemCtorArgs) {
        return registerBlock(block, itemclass, name, null, itemCtorArgs);
    }

    public static void registerTileEntity(Class<? extends TileEntity> tileEntityClass, String id) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.addMapping(tileEntityClass, id);
    }

    public static void registerTileEntityWithAlternatives(Class<? extends TileEntity> tileEntityClass, String id, String... alternatives) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.addMapping(tileEntityClass, id);
        for (String alt : alternatives) TileEntityBridge.addAlias(alt, id);
    }

    public static void addRecipe(ItemStack output, Object... params) {
        addShapedRecipe(output, params);
    }

    public static IRecipe addShapedRecipe(ItemStack output, Object... params) {
        // Forge's GameRegistry.addShapedRecipe is CraftingManager.addRecipe: it answers vanilla ShapedRecipes (MCHeli casts the answer).
        // A recipe naming ore dictionary entries keeps the ore recipe, which the plain recipe cannot express.
        boolean plain = output != null && params != null && params.length > 0;
        if (plain) {
            int i = params[0] instanceof String[] ? 1 : 0;
            while (i < params.length && params[i] instanceof String) i++;
            if (i == params.length) plain = false;
            for (int k = i + 1; plain && k < params.length; k += 2) {
                if (!(params[k] instanceof ItemStack || params[k] instanceof legacyconnector.v1_7_10.net.minecraft.item.Item
                        || params[k] instanceof legacyconnector.v1_7_10.net.minecraft.block.Block)) plain = false;
            }
        }
        if (plain) {
            try {
                return legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance().addRecipe(output, params);
            } catch (RuntimeException e) {
                // a pattern the plain list cannot hold: the ore recipe takes it
            }
        }
        return RecipeBridge.addShaped(output, params, true);
    }

    public static void addShapelessRecipe(ItemStack output, Object... params) {
        RecipeBridge.addShapeless(output, params);
    }

    public static void addRecipe(IRecipe recipe) {
        RecipeBridge.add(recipe);
    }

    // As in 1.7.10 these go through the smelting list, so lookups and removals (MineTweaker's furnace.remove) see them.
    public static void addSmelting(Block input, ItemStack output, float xp) {
        FurnaceRecipes.smelting().addSmeltingRecipe(new ItemStack(input, 1, Short.MAX_VALUE), output, xp);
    }

    public static void addSmelting(Item input, ItemStack output, float xp) {
        FurnaceRecipes.smelting().addSmeltingRecipe(new ItemStack(input, 1, Short.MAX_VALUE), output, xp);
    }

    public static void addSmelting(ItemStack input, ItemStack output, float xp) {
        FurnaceRecipes.smelting().addSmeltingRecipe(input, output, xp);
    }

    public static int getFuelValue(ItemStack stack) {
        return FuelBridge.burnTime(stack);
    }

    public static Block findBlock(String modId, String name) {
        Block found = BlockBridge.byName(modId + ":" + name);
        if (found == null) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("block", modId + ":" + name);
        return found;
    }

    public static Item findItem(String modId, String name) {
        Item found = ItemBridge.byName(modId + ":" + name);
        if (found == null) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("item", modId + ":" + name);
        return found;
    }

    public static ItemStack findItemStack(String modId, String name, int stackSize) {
        ItemStack custom = ItemBridge.customStack(modId, name, stackSize);
        Item item = custom != null ? null : findItem(modId, name);
        ItemStack found = custom != null ? custom : item == null ? null : new ItemStack(item, stackSize, 0);
        if (found != null) ItemStack.mcc$set$stackSize(found, Math.min(stackSize, found.getMaxStackSize()));
        return found;
    }

    /**
     * A stack of the item registered as {@code itemName} ("modid:name") with metadata and size, its tag parsed from
     * {@code nbtString} (Mojangson, as JsonToNBT reads it) when given; null when the item does not exist.
     */
    public static ItemStack makeItemStack(String itemName, int meta, int stackSize, String nbtString) {
        if (itemName == null) throw new IllegalArgumentException("The itemName cannot be null");
        Item item = ItemBridge.byName(itemName);
        if (item == null) return null;
        ItemStack stack = new ItemStack(item, 1, meta); // FML never used the size it was given
        if (nbtString != null && !nbtString.isEmpty()) {
            legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase tag;
            try {
                tag = legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT.func_150315_a(nbtString);
            } catch (legacyconnector.v1_7_10.net.minecraft.nbt.NBTException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Encountered an exception parsing ItemStack NBT string {}", nbtString, e);
                throw new RuntimeException(e);
            }
            if (!(tag instanceof legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound compound)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").warn("Unexpected NBT string - multiple values {}", nbtString);
                throw new RuntimeException("Invalid NBT JSON");
            }
            stack.setTagCompound(compound);
        }
        return stack;
    }

    public static void registerCustomItemStack(String name, ItemStack stack) {
        ItemBridge.registerCustomStack(name, stack);
    }

    public static UniqueIdentifier findUniqueIdentifierFor(Block block) {
        String name = BlockBridge.nameOf(block);
        return name == null ? null : new UniqueIdentifier(name);
    }

    public static UniqueIdentifier findUniqueIdentifierFor(Item item) {
        String name = ItemBridge.nameOf(item);
        return name == null ? null : new UniqueIdentifier(name);
    }

    public static final class UniqueIdentifier {
        public final String modId;
        public final String name;

        public UniqueIdentifier(String modId, String name) {
            this.modId = modId;
            this.name = name;
        }

        public UniqueIdentifier(String full) {
            int colon = full.indexOf(':');
            this.modId = colon < 0 ? "minecraft" : full.substring(0, colon);
            this.name = colon < 0 ? full : full.substring(colon + 1);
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

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.TYPE, ElementType.FIELD})
    public @interface ObjectHolder {
        String value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface ItemStackHolder {
        String value();

        int meta() default 0;

        String nbt() default "";
    }
}
