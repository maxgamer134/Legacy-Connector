package org.kylebeep.legacyconnector.v1_9_4.bridge;

import java.lang.reflect.Constructor;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a Minecraft 1.9.x / 1.10.x mod calls that the 1.12.2 shim does not have, and what the rows of {@code forward/1.9-1.10/} point at (the loader's
 * {@code ForwardRedirects} and {@code ForwardCalls} rewrite the mod's bytecode to call here; see docs/wiki/Legacy-1.9.4.md). Same idea as
 * {@link Redirects1112}, one stage further back: the registration calls 1.11 removed ({@code GameRegistry.registerBlock}, {@code registerItem},
 * {@code findItem}), the string-named entity registry ({@code EntityList.NAME_TO_CLASS}, {@code registerModEntity} without a registry name) and a few members whose
 * signature changed.
 */
public final class Redirects194 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.9.4");

    private Redirects194() {}

    // ------------------------------------------------------------------ trees

    private static final Class<?>[] LEAVES_ARGS = {legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class};

    /**
     * {@code Block.canBeReplacedByLeaves(state, world, pos)} up to Forge for 1.9.4: everything that is not a full block (Forge for 1.10 and later: only air
     * and leaves, which the 1.12.2 shim answers). A block whose class has its own answer is asked.
     */
    public static boolean canBeReplacedByLeaves(Object block, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (answersLeaves((Block) block)) return ((Block) block).canBeReplacedByLeaves(state, world, pos);
        return superCanBeReplacedByLeaves(block, state, world, pos);
    }

    /** {@code super.canBeReplacedByLeaves(state, world, pos)} in a 1.9.4 block. */
    public static boolean superCanBeReplacedByLeaves(Object block, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return !state.isFullBlock();
    }

    /** Whether the block's class has its own {@code canBeReplacedByLeaves} (a 1.8 one carries the 1.12.2 shape through its bridge method). */
    public static boolean answersLeaves(Block block) {
        return org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.overrides(block, "canBeReplacedByLeaves", LEAVES_ARGS);
    }

    // ------------------------------------------------------------------ chat

    /** 1.9/1.10 {@code EntityPlayer.addChatComponentMessage(component)}: the message went to the action bar (1.11: {@code sendStatusMessage(component, actionBar)}). */
    public static void sendStatusMessage(Object player, ITextComponent component) {
        if (player instanceof EntityPlayer p) p.sendStatusMessage(component, true);
    }

    // ------------------------------------------------------------------ registration

    private static ResourceLocation qualify(String name) {
        String n = name == null ? "unnamed" : name;
        return n.indexOf(':') >= 0 ? new ResourceLocation(n) : new ResourceLocation(IForgeRegistryEntry.Impl.mcc$activeModId(), n);
    }

    /** {@code GameRegistry.registerBlock(block)}: a block that carries its registry name. */
    public static Block registerBlock(Block block) {
        return registerBlock(block, ItemBlock.class);
    }

    public static Block registerBlock(Block block, Class<?> itemClass) {
        return registerBlock(block, itemClass, null);
    }

    public static void registerItem(Item item) {
        registerItem(item, null);
    }

    /** {@code GameRegistry.registerBlock(block, name)}: the block and its {@code ItemBlock}, named after the active mod. */
    public static Block registerBlock(Block block, String name) {
        return registerBlock(block, ItemBlock.class, name, new Object[0]);
    }

    /** {@code GameRegistry.registerBlock(block, itemClass, name)}. */
    public static Block registerBlock(Block block, Class<?> itemClass, String name) {
        return registerBlock(block, itemClass, name, new Object[0]);
    }

    /** {@code GameRegistry.registerBlock(block, itemClass, name, constructorArguments...)}: the arguments follow the block in the item's constructor. */
    public static Block registerBlock(Block block, Class<?> itemClass, String name, Object[] itemArgs) {
        if (block == null) return null;
        // a mod that named the block itself passes the same name once more
        if (block.getRegistryName() == null) block.setRegistryName(qualify(name));
        ResourceLocation rl = block.getRegistryName();
        Redirects1112.register(block);
        if (itemClass != null) {
            Item item = newBlockItem(block, itemClass, itemArgs);
            if (item != null) {
                if (item.getRegistryName() == null) item.setRegistryName(rl);
                Redirects1112.register(item);
            }
        }
        return block;
    }

    private static Item newBlockItem(Block block, Class<?> itemClass, Object[] itemArgs) {
        Object[] args = new Object[1 + (itemArgs == null ? 0 : itemArgs.length)];
        args[0] = block;
        if (itemArgs != null) System.arraycopy(itemArgs, 0, args, 1, itemArgs.length);
        for (Constructor<?> c : Declared.publicConstructors(itemClass)) {
            Class<?>[] types = c.getParameterTypes();
            if (types.length != args.length) continue;
            boolean fits = true;
            for (int i = 0; i < types.length && fits; i++) fits = args[i] == null ? !types[i].isPrimitive() : wrap(types[i]).isInstance(args[i]);
            if (!fits) continue;
            try {
                return (Item) c.newInstance(args);
            } catch (ReflectiveOperationException e) {
                LOG.warn("The item class {} of the block {} could not be created: {}", itemClass.getName(), block.getRegistryName(), String.valueOf(e.getCause() != null ? e.getCause() : e));
                return null;
            }
        }
        LOG.warn("The item class {} has no constructor for the block {} and {} further argument(s)", itemClass.getName(), block.getRegistryName(), args.length - 1);
        return null;
    }

    private static Class<?> wrap(Class<?> t) {
        if (!t.isPrimitive()) return t;
        if (t == int.class) return Integer.class;
        if (t == boolean.class) return Boolean.class;
        if (t == float.class) return Float.class;
        if (t == double.class) return Double.class;
        if (t == long.class) return Long.class;
        if (t == short.class) return Short.class;
        if (t == byte.class) return Byte.class;
        return Character.class;
    }

    /** {@code GameRegistry.registerItem(item, name)}. */
    public static void registerItem(Item item, String name) {
        if (item == null) return;
        if (item.getRegistryName() == null) item.setRegistryName(qualify(name));
        Redirects1112.register(item);
    }

    /** {@code GameRegistry.registerItem(item, name)} where the call used the returned item (1.8's form). */
    public static Item registerItemReturning(Item item, String name) {
        registerItem(item, name);
        return item;
    }

    /** {@code GameRegistry.findItem(modId, name)}: null when there is no such item. */
    public static Item findItem(String modId, String name) {
        ResourceLocation rl = new ResourceLocation(modId, name);
        return Item.REGISTRY.containsKey(rl) ? Item.REGISTRY.getObject(rl) : null;
    }

    /** {@code GameRegistry.findBlock(modId, name)}: null when there is no such block. */
    public static Block findBlock(String modId, String name) {
        ResourceLocation rl = new ResourceLocation(modId, name);
        return Block.REGISTRY.containsKey(rl) ? Block.REGISTRY.getObject(rl) : null;
    }

    /** {@code MinecraftServer.getServer()} (a static in 1.9 to 1.11). */
    public static legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer minecraftServer() {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
    }

    // ------------------------------------------------------------------ entities: the string-named registry

    /** The vanilla entity names of 1.9 and 1.10 ({@code EntityList.NAME_TO_CLASS} keys) and the 1.11 registry paths that replaced them. */
    private static final Map<String, String> VANILLA = new HashMap<>();
    private static final Map<String, String> VANILLA_REVERSE = new HashMap<>();

    static {
        String[] pairs = {"Item", "item", "XPOrb", "xp_orb", "ThrownEgg", "egg", "LeashKnot", "leash_knot", "Painting", "painting", "Arrow", "arrow",
                "Snowball", "snowball", "Fireball", "fireball", "SmallFireball", "small_fireball", "ThrownEnderpearl", "ender_pearl",
                "EyeOfEnderSignal", "eye_of_ender_signal", "ThrownPotion", "potion", "ThrownExpBottle", "xp_bottle", "ItemFrame", "item_frame",
                "WitherSkull", "wither_skull", "PrimedTnt", "tnt", "FallingSand", "falling_block", "FireworksRocketEntity", "fireworks_rocket",
                "ArmorStand", "armor_stand", "Boat", "boat", "MinecartRideable", "minecart", "MinecartChest", "chest_minecart",
                "MinecartFurnace", "furnace_minecart", "MinecartTNT", "tnt_minecart", "MinecartHopper", "hopper_minecart",
                "MinecartSpawner", "spawner_minecart", "MinecartCommandBlock", "commandblock_minecart", "Creeper", "creeper",
                "Skeleton", "skeleton", "Spider", "spider", "Giant", "giant", "Zombie", "zombie", "Slime", "slime", "Ghast", "ghast",
                "PigZombie", "zombie_pigman", "Enderman", "enderman", "CaveSpider", "cave_spider", "Silverfish", "silverfish", "Blaze", "blaze",
                "LavaSlime", "magma_cube", "EnderDragon", "ender_dragon", "WitherBoss", "wither", "Bat", "bat", "Witch", "witch",
                "Endermite", "endermite", "Guardian", "guardian", "Shulker", "shulker", "Pig", "pig", "Sheep", "sheep", "Cow", "cow",
                "Chicken", "chicken", "Squid", "squid", "Wolf", "wolf", "MushroomCow", "mooshroom", "SnowMan", "snowman", "Ozelot", "ocelot",
                "VillagerGolem", "villager_golem", "EntityHorse", "horse", "Rabbit", "rabbit", "PolarBear", "polar_bear", "Villager", "villager",
                "EnderCrystal", "ender_crystal", "DragonFireball", "dragon_fireball", "ShulkerBullet", "shulker_bullet",
                "AreaEffectCloud", "area_effect_cloud", "SpectralArrow", "spectral_arrow"};
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            VANILLA.put(pairs[i], pairs[i + 1]);
            VANILLA_REVERSE.put(pairs[i + 1], pairs[i]);
        }
    }

    /** The registry key an old entity name stands for: a vanilla name through the table, a name with a namespace as it is, a mod's name after the active mod. */
    static ResourceLocation entityKey(String name) {
        if (name == null) return null;
        String vanilla = VANILLA.get(name);
        if (vanilla != null) return new ResourceLocation("minecraft", vanilla);
        if (name.indexOf(':') >= 0) return new ResourceLocation(name);
        return new ResourceLocation(IForgeRegistryEntry.Impl.mcc$activeModId(), sanitize(name));
    }

    /** The registry key of one of the game's own old names ("PigZombie"), null for any other. */
    public static ResourceLocation gameKey(String name) {
        String path = VANILLA.get(name);
        return path == null ? null : new ResourceLocation("minecraft", path);
    }

    private static String sanitize(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
    }

    /** The old name of a registered entity: the vanilla name, else the name the mod gave {@code registerModEntity}. */
    static String oldName(EntityEntry entry) {
        ResourceLocation key = entry.getRegistryName();
        if (key == null) return null;
        if ("minecraft".equals(key.getNamespace())) {
            String old = VANILLA_REVERSE.get(key.getPath());
            return old != null ? old : key.getPath();
        }
        String given = entry.getName();
        return given != null && !given.isEmpty() ? given : key.toString();
    }

    /** The old name of a registry id ("minecraft:pig" was "Pig"); an unregistered one as it is. */
    public static String oldNameOf(ResourceLocation id) {
        EntityEntry e = ForgeRegistries.ENTITIES.getValue(id);
        String name = e == null ? null : oldName(e);
        return name == null ? id.toString() : name;
    }

    /** The registry id of an old name, or null when nothing is registered under it. */
    public static ResourceLocation keyOfName(String name) {
        EntityEntry e = entryFor(name);
        return e == null ? null : e.getRegistryName();
    }

    private static EntityEntry entryFor(String name) {
        if (name == null) return null;
        ResourceLocation direct = null;
        String vanilla = VANILLA.get(name);
        if (vanilla != null) direct = new ResourceLocation("minecraft", vanilla);
        else if (name.indexOf(':') >= 0) direct = new ResourceLocation(name);
        if (direct != null) {
            EntityEntry e = ForgeRegistries.ENTITIES.getValue(direct);
            if (e != null) return e;
        }
        String lower = sanitize(name);
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            if (e.getRegistryName() == null) continue;
            if (name.equals(e.getName()) || lower.equals(e.getRegistryName().getPath()) || name.equals(e.getRegistryName().toString())) return e;
        }
        return null;
    }

    /** {@code EntityList.NAME_TO_CLASS}: a live view of the entity registry, keyed by the old names. */
    public static final Map<String, Class<?>> NAME_TO_CLASS = new AbstractMap<>() {
        @Override
        public Class<?> get(Object key) {
            EntityEntry e = key instanceof String s ? entryFor(s) : null;
            return e == null ? null : e.getEntityClass();
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Set<Entry<String, Class<?>>> entrySet() {
            Set<Entry<String, Class<?>>> out = new LinkedHashSet<>();
            for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
                String n = oldName(e);
                if (n != null && e.getEntityClass() != null) out.add(new SimpleEntry<>(n, e.getEntityClass()));
            }
            return out;
        }
    };

    /** {@code EntityList.CLASS_TO_NAME}: a live view of the entity registry, keyed by class. */
    public static final Map<Class<?>, String> CLASS_TO_NAME = new AbstractMap<>() {
        @Override
        public String get(Object key) {
            if (!(key instanceof Class<?> c)) return null;
            ResourceLocation rl = EntityList.getKey(castEntity(c));
            return rl == null ? null : oldNameOf(rl);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Set<Entry<Class<?>, String>> entrySet() {
            Set<Entry<Class<?>, String>> out = new LinkedHashSet<>();
            for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
                String n = oldName(e);
                if (n != null && e.getEntityClass() != null) out.add(new SimpleEntry<>(e.getEntityClass(), n));
            }
            return out;
        }
    };

    @SuppressWarnings("unchecked")
    private static Class<? extends Entity> castEntity(Class<?> c) {
        return Entity.class.isAssignableFrom(c) ? (Class<? extends Entity>) c : Entity.class;
    }

    /** {@code EntityList.getEntityStringFromClass(class)}. */
    public static String getEntityStringFromClass(Class<?> cls) {
        return CLASS_TO_NAME.get(cls);
    }

    /** The same asked with {@code entity.getClass()}: mobs the old game had no class for share one, and have a name all the same. */
    public static String mcc$getEntityStringForInstance(Object object) {
        return java.util.Objects.requireNonNull(object) instanceof Entity entity ? getEntityString(entity) : null;
    }

    /** {@code EntityList.getEntityString(entity)}: up to 1.10 the kinds 1.11 made entities of their own shared one name. */
    public static String getEntityString(Entity entity) {
        return nameBefore111(EntityList.getEntityString(entity));
    }

    /**
     * {@code EntityList.createEntityFromNBT(tag, world)}: the id in the tag is an old name ("PigZombie", a mod's "mod.Thing"), or one of today's mobs.
     * What shared a name with others comes back as what it was ({@link #noteKind}).
     */
    public static Entity createEntityFromNBT(NBTTagCompound tag, World world) {
        String now = tag == null ? null : presentId(tag.mcc$modern());
        if (now == null || now.equals(tag.getString("id"))) return EntityList.createEntityFromNBT(tag, world);
        var named = tag.copy();
        named.setString("id", now);
        return EntityList.createEntityFromNBT(named, world);
    }

    /** The id behind the name up to 1.10 in a saved entity's tag, or null when the name says nothing. */
    public static String presentId(net.minecraft.nbt.CompoundTag tag) {
        String name = tag.getString("id"), noted = org.kylebeep.legacyconnector.core.entity.SavedKind.id(tag, name);
        if (noted != null) return noted;
        ResourceLocation key = keyOfName(name);
        if (key != null) return key.toString();
        var type = org.kylebeep.legacyconnector.core.entity.MobNames.type(name);
        return type == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static net.minecraft.world.entity.EntityType<?> presentType(net.minecraft.nbt.CompoundTag tag) {
        String id = presentId(tag);
        return id == null ? null : EntityList.mcc$modernType(new ResourceLocation(id));
    }

    /** {@code entity.writeToNBTOptional(tag)} and the like gave the old name as the id. */
    public static boolean writeToNBTOptional(Object entity, NBTTagCompound tag) {
        return ((Entity) entity).writeToNBTOptional(tag) && named((Entity) entity, tag);
    }

    /** {@code entity.writeToNBTAtomically(tag)}, in 1.8 {@code writeMountToNBT}. */
    public static boolean writeToNBTAtomically(Object entity, NBTTagCompound tag) {
        return ((Entity) entity).writeToNBTAtomically(tag) && named((Entity) entity, tag);
    }

    /** Forge's {@code entity.serializeNBT()}. */
    public static NBTTagCompound serializeNBT(Object entity) {
        NBTTagCompound tag = ((Entity) entity).serializeNBT();
        if (tag != null) named((Entity) entity, tag);
        return tag;
    }

    /** {@code entity.writeToNBT(tag)}: the data alone. A mod that catches a mob may put the name from {@code EntityList} beside it (Cyclic's magic net). */
    public static NBTTagCompound writeToNBT(Object view, NBTTagCompound tag) {
        Entity entity = (Entity) view;
        NBTTagCompound written = entity.writeToNBT(tag);
        if (written != null && entity.mcc$entity != null) noteKind(entity, getEntityString(entity), written);
        return written;
    }

    /** The same in 1.8, which gave nothing back. */
    public static void writeToNBTOnly(Object entity, NBTTagCompound tag) {
        writeToNBT(entity, tag);
    }

    /** Puts the old name into the tag, where the entity is found by it again; an id a mod's own writing gave stays. */
    private static boolean named(Entity entity, NBTTagCompound tag) {
        String id = entity.getEntityString(), old = id == null || entity.mcc$entity == null ? null : getEntityString(entity);
        if (old == null || !tag.getString("id").equals(id)) return true;
        tag.setString("id", old);
        noteKind(entity, old, tag);
        if (presentType(tag.mcc$modern()) == entity.mcc$entity.getType()) return true;
        org.kylebeep.legacyconnector.core.entity.SavedKind.forget(tag.mcc$modern());
        tag.setString("id", id);
        return true;
    }

    /** {@code entity.getEntityString()}. */
    public static String entityString(Object entity) {
        return getEntityString((Entity) entity);
    }

    /** Notes in the data of a saved mob what it is, where the name up to 1.10 says less (a husk is a "Zombie"). */
    private static void noteKind(Entity entity, String name, NBTTagCompound tag) {
        var modern = tag.mcc$modern();
        org.kylebeep.legacyconnector.core.entity.SavedKind.forget(modern);
        if (name == null) return;
        if (!entity.mcc$hosted()) org.kylebeep.legacyconnector.core.entity.SavedKind.number(modern, name, entity.mcc$entity.getType(),
                name.equals("Zombie") ? org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.getZombieType(entity).getId() : 0);
        var byName = new net.minecraft.nbt.CompoundTag();
        byName.putString("id", name);
        org.kylebeep.legacyconnector.core.entity.SavedKind.note(modern, name, presentType(byName), entity.mcc$entity.getType());
    }

    static String nameBefore111(String name) {
        return name == null ? null : switch (name) {
            case "Horse", "Donkey", "Mule", "SkeletonHorse", "ZombieHorse" -> "EntityHorse";
            case "WitherSkeleton", "Stray" -> "Skeleton";
            case "Husk", "ZombieVillager" -> "Zombie";
            case "ElderGuardian" -> "Guardian";
            default -> name;
        };
    }

    /** {@code EntityList.createEntityByName(name, world)}. */
    public static Entity createEntityByName(String name, World world) {
        ResourceLocation key = entityKey(name);
        EntityEntry e = entryFor(name);
        if (e != null && e.getRegistryName() != null) key = e.getRegistryName();
        Entity made = key == null ? null : EntityList.createEntityByIDFromName(key, world);
        if (made != null && made.mcc$entity != null && !made.mcc$hosted()) {
            made.mcc$madeByOldName = name;
            org.kylebeep.legacyconnector.core.EntityKinds.made(made.mcc$entity);
        }
        return made;
    }

    /**
     * Up to 1.10 a donkey was a horse by name, and told from one by its data. A mob made by its name or class that reads the data of a relative before it
     * is spawned becomes what they are of: by the number a mod has changed there, else what this layer noted.
     */
    public static void becomeSaved(Entity entity, NBTTagCompound tag) {
        if (tag == null || !notSpawned(entity)) return;
        var type = org.kylebeep.legacyconnector.core.entity.SavedKind.mob(tag.mcc$modern(), getEntityString(entity));
        if (type != null && type != entity.mcc$entity.getType()) org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.become(entity, type);
    }

    /** {@code copyDataFromOld(old)} of one made by the old name of {@code old}: the way to another dimension, the game's and mods' (Ender Utilities). */
    @SuppressWarnings("unchecked")
    public static void becomeLike(Entity entity, Entity old) {
        if (entity.mcc$madeByOldName == null || !notSpawned(entity) || !(old.mcc$entity instanceof net.minecraft.world.entity.Mob) || old.mcc$hosted()
                || old.mcc$entity.getType() == entity.mcc$entity.getType() || !entity.mcc$madeByOldName.equals(getEntityString(old))) return;
        org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.become(entity,
                (net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob>) old.mcc$entity.getType());
    }

    /** After a {@code new EntityHorse(world)} (a zombie, skeleton, guardian) in a mod for 1.8 to 1.10: one class and one name for all of its kinds. */
    public static void madeThen(Object made) {
        if (notSpawned((Entity) made)) ((Entity) made).mcc$madeByOldName = getEntityString((Entity) made);
    }

    private static boolean notSpawned(Entity entity) {
        return entity.mcc$entity != null && !entity.mcc$hosted() && org.kylebeep.legacyconnector.core.EntityKinds.unspawned(entity.mcc$entity);
    }

    /** {@code EntityList.getEntityNameList()}: the old names of every registered entity. */
    public static List<String> getEntityNameList() {
        List<String> out = new ArrayList<>();
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            String n = oldName(e);
            if (n != null) out.add(n);
        }
        return out;
    }

    /** {@code EntityRegistry.registerModEntity(class, name, id, mod, trackingRange, updateFrequency, sendsVelocityUpdates)}: 1.11 asked for the registry name. */
    public static void registerModEntity(Class<?> entityClass, String name, int id, Object mod, int trackingRange, int updateFrequency, boolean sendsVelocityUpdates) {
        EntityRegistry.registerModEntity(modEntityKey(name), castEntity(entityClass), name, id, mod, trackingRange, updateFrequency, sendsVelocityUpdates);
    }

    /** The same with spawn egg colours. */
    public static void registerModEntity(Class<?> entityClass, String name, int id, Object mod, int trackingRange, int updateFrequency, boolean sendsVelocityUpdates,
            int eggPrimary, int eggSecondary) {
        EntityRegistry.registerModEntity(modEntityKey(name), castEntity(entityClass), name, id, mod, trackingRange, updateFrequency, sendsVelocityUpdates, eggPrimary, eggSecondary);
    }

    private static ResourceLocation modEntityKey(String name) {
        return new ResourceLocation(IForgeRegistryEntry.Impl.mcc$activeModId(), sanitize(name == null ? "entity" : name));
    }

    /** {@code DungeonHooks.getRandomDungeonMob(random)}: the old name of the mob ("Skeleton"), as {@code setEntityName} takes it. */
    public static String getRandomDungeonMob(java.util.Random random) {
        return oldNameOf(legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.getRandomDungeonMob(random));
    }

    public static float addDungeonMob(String name, int rarity) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.addDungeonMob(dungeonKey(name), rarity);
    }

    public static int removeDungeonMob(String name) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.removeDungeonMob(dungeonKey(name));
    }

    private static ResourceLocation dungeonKey(String name) {
        ResourceLocation key = keyOfName(name);
        return key != null ? key : entityKey(name);
    }

    /** {@code MobSpawnerBaseLogic.setEntityName(name)} (1.11: {@code setEntityId(ResourceLocation)}). */
    public static void setEntityName(Object logic, String name) {
        if (logic instanceof MobSpawnerBaseLogic l && name != null) {
            EntityEntry e = entryFor(name);
            l.setEntityId(e != null && e.getRegistryName() != null ? e.getRegistryName() : entityKey(name));
        }
    }

    // ------------------------------------------------------------------ recipes and stacks (1.9/1.10 shapes)

    /** {@code ShapelessOreRecipe.getInput()} answered an ArrayList before 1.11. */
    public static java.util.ArrayList<Object> shapelessInputs(Object recipe) {
        java.util.ArrayList<Object> out = new java.util.ArrayList<>();
        if (recipe instanceof legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe r) out.addAll(r.getInput());
        return out;
    }

    /** 1.10's remaining-item arrays: an empty slot is null. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] asArray(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list) {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] out = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack[list.size()];
        for (int i = 0; i < out.length; i++) {
            var s = list.get(i);
            out[i] = s == null || s.isEmpty() ? null : s;
        }
        return out;
    }

    /** {@code ForgeHooks.defaultRecipeGetRemainingItems(crafting)}. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] defaultRecipeGetRemainingItems(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv) {
        return asArray(legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.defaultRecipeGetRemainingItems(inv));
    }

    /** {@code CraftingManager.getInstance().getRemainingItems(crafting, world)} (an instance method before 1.12; the receiver is ignored). */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] getRemainingItemsOf(Object manager, legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv, World world) {
        return asArray(legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.getRemainingItems(inv, world));
    }

    /** {@code recipe.getRemainingItems(crafting)} of 1.9/1.10 (an array with null for nothing). */
    /** 1.9's {@code skeleton.getSkeletonType()} (an int: 0 skeleton, 1 wither skeleton): read from the entity class. */
    public static int getSkeletonType(Object skeleton) {
        return org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.getSkeletonType(skeleton) == legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.WITHER ? 1 : 0;
    }

    /** {@code skeleton.setSkeletonType(int)}: a vanilla skeleton becomes the modern entity of that type. */
    public static void setSkeletonType(Object skeleton, int type) {
        org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.setSkeletonType(skeleton, legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.byId(type));
    }

    /** {@code zombie.setVillagerType(int)}: a vanilla zombie becomes a zombie villager of that profession. */
    public static void setVillagerType(Object zombie, int type) {
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie z) z.setVillagerType(type);
    }

    /** A 1.9/1.10 {@code getRemainingItems} answer (an array, null for an empty slot) as the 1.12 list. */
    public static Object remainingToList(Object array) {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] stacks = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack[]) array;
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> out =
                legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(stacks == null ? 0 : stacks.length, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        for (int i = 0; stacks != null && i < stacks.length; i++) out.set(i, stacks[i] == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stacks[i]);
        return out;
    }

    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] recipeRemainingItems(Object recipe, legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inv) {
        if (recipe instanceof legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe r) return asArray(r.getRemainingItems(inv));
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack[0];
    }

    /** {@code TextureMap.setTextureEntry(name, sprite)}: the sprite knows its name; a name that is taken keeps its sprite, as before 1.11. */
    public static boolean setTextureEntry(Object map, String name, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
        var atlas = (legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap) map;
        return atlas.getTextureExtry(name) == null && atlas.setTextureEntry(sprite);
    }

    /** {@code TileEntity.addMapping(class, name)}: 1.11's {@code register(name, class)}. */
    public static void addMapping(Class<? extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> type, String name) {
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.register(name, type);
    }

    /** {@code GuiNewChat.clearChatMessages()}: the sent messages went too. */
    public static void clearChatMessages(Object chat) {
        ((legacyconnector.v1_12_2.net.minecraft.client.gui.GuiNewChat) chat).clearChatMessages(true);
    }

    /** A write of {@code ItemStack.animationsToGo} (the pop of a picked up stack). */
    public static void setAnimationsToGo(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, int ticks) {
        stack.setAnimationsToGo(ticks);
    }

    // ------------------------------------------------------------------ members 1.11 or 1.12 moved

    /** {@code start.getBiomeProvider()} of a village's start piece: 1.10 left only the field. */
    public static legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider villageBiomeProvider(
            legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Start start) {
        return start.biomeProvider;
    }

    /** {@code zombie.startConversion(ticks)}: a zombie villager starts to turn back; 1.11 gave it a class of its own. */
    public static void startConversion(Object zombie, int ticks) {
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager villager) villager.mcc$startConverting(null, ticks);
    }

    /** {@code container.putStacksInSlots(stacks)}; an empty slot is null in the mod's array. */
    public static void putStacksInSlots(Object container, legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] stacks) {
        List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list = new ArrayList<>(stacks.length);
        for (legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack : stacks) list.add(stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack);
        ((legacyconnector.v1_12_2.net.minecraft.inventory.Container) container).setAll(list);
    }

    /** {@code super.putStacksInSlots(stacks)} of an override: the game's own method, not {@code setAll}, which would ask the override again. */
    public static void superPutStacksInSlots(Object container, legacyconnector.v1_12_2.net.minecraft.item.ItemStack[] stacks) {
        var c = (legacyconnector.v1_12_2.net.minecraft.inventory.Container) container;
        for (int i = 0; i < stacks.length; i++) c.getSlot(i).putStack(stacks[i] == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stacks[i]);
    }

    /** A 1.12 list of stacks as the array 1.9/1.10 took, null for an empty slot. */
    public static Object listToStacks(Object list) {
        var stacks = (List<?>) list;
        var out = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack[stacks.size()];
        for (int i = 0; i < out.length; i++) {
            var stack = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) stacks.get(i);
            out[i] = stack == null || stack.isEmpty() ? null : stack;
        }
        return out;
    }

    /** {@code PotionType.getID(type)}. */
    public static int potionTypeId(legacyconnector.v1_12_2.net.minecraft.potion.PotionType type) {
        return legacyconnector.v1_12_2.net.minecraft.potion.PotionType.REGISTRY.getIDForObject(type);
    }

    /** {@code EnumHelper.addEnchantmentType(name)}: a type no vanilla rule gives an item (the mod's enchantments answer for themselves). */
    public static legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType addEnchantmentType(String name) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnchantmentType(name, item -> false);
    }

    // ------------------------------------------------------------------ tile entities: the string-named registry

    /**
     * The names the game gave its own tile entity classes up to 1.10.2 (1.10.2 {@code TileEntity}'s static block; {@code Airportal} is the end portal).
     * A class of its own: loaded when the map is asked.
     */
    private static final class VanillaTiles {
        static final Map<Class<?>, String> NAMES = new java.util.LinkedHashMap<>();

        static {
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace.class, "Furnace");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest.class, "Chest");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnderChest.class, "EnderChest");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox.class, "RecordPlayer");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser.class, "Trap");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDropper.class, "Dropper");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign.class, "Sign");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner.class, "MobSpawner");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.class, "Music");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston.class, "Piston");
            // the brewing stand's ("Cauldron") is a generated class without a type here: see get
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable.class, "EnchantTable");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndPortal.class, "Airportal");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon.class, "Beacon");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull.class, "Skull");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDaylightDetector.class, "DLDetector");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper.class, "Hopper");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityComparator.class, "Comparator");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot.class, "FlowerPot");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner.class, "Banner");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure.class, "Structure");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway.class, "EndGateway");
            NAMES.put(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock.class, "Control");
        }
    }

    /**
     * {@code TileEntity.classToNameMap}: a live view of the registered tile entities, class to name. The game's own classes have their old names, the mods'
     * the name they were registered with. A put registers the class.
     */
    public static final Map<Class<?>, String> TILE_CLASS_TO_NAME = new AbstractMap<>() {
        @Override
        public String get(Object key) {
            if (!(key instanceof Class<?> c)) return null;
            if (c.getName().endsWith("net.minecraft.tileentity.TileEntityBrewingStand")) return "Cauldron";
            String vanilla = VanillaTiles.NAMES.get(c);
            return vanilla != null ? vanilla : org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.nameOf(c);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public String put(Class<?> key, String value) {
            String old = get(key);
            addMapping(key.asSubclass(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class), value);
            return old;
        }

        @Override
        public Set<Entry<Class<?>, String>> entrySet() {
            Map<Class<?>, String> all = org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.names();
            all.putAll(VanillaTiles.NAMES);
            return java.util.Collections.unmodifiableMap(all).entrySet();
        }
    };

    // ------------------------------------------------------------------ potions: until 1.10.2 a bottle without a tag was a water bottle, since 1.11 it is the empty potion

    /** {@code PotionUtils.getPotionFromItem(stack)}. */
    public static legacyconnector.v1_12_2.net.minecraft.potion.PotionType potionOf(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return potionOf(stack.getTagCompound());
    }

    /** {@code PotionUtils.getPotionTypeFromNBT(tag)}. */
    public static legacyconnector.v1_12_2.net.minecraft.potion.PotionType potionOf(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        return tag == null ? legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.WATER : legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionTypeFromNBT(tag);
    }

    /** {@code BrewingRecipeRegistry.getOutput(input, ingredient)}. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack brewed(legacyconnector.v1_12_2.net.minecraft.item.ItemStack input,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack ingredient) {
        if (input.getCount() == 1 && untaggedBottle(input)) {   // the game's own mixes were the registry's first recipe
            var mixed = new legacyconnector.v1_12_2.net.minecraftforge.common.brewing.VanillaBrewingRecipe().getOutput(water(input), ingredient);
            if (!mixed.isEmpty()) return mixed;
        }
        return legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipeRegistry.getOutput(input, ingredient);
    }

    /** {@code BrewingRecipeRegistry.hasOutput(input, ingredient)}. */
    public static boolean brews(legacyconnector.v1_12_2.net.minecraft.item.ItemStack input, legacyconnector.v1_12_2.net.minecraft.item.ItemStack ingredient) {
        return !brewed(input, ingredient).isEmpty();
    }

    /** {@code PotionHelper.doReaction(reagent, potionIn)}: {@code potionIn} itself when nothing brews. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack reaction(legacyconnector.v1_12_2.net.minecraft.item.ItemStack reagent,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack potionIn) {
        if (!untaggedBottle(potionIn)) return legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper.doReaction(reagent, potionIn);
        var water = water(potionIn);
        var out = legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper.doReaction(reagent, water);
        return out == water ? potionIn : out;
    }

    /** {@code PotionHelper.hasConversions(input, reagent)}. */
    public static boolean reacts(legacyconnector.v1_12_2.net.minecraft.item.ItemStack input, legacyconnector.v1_12_2.net.minecraft.item.ItemStack reagent) {
        return legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper.hasConversions(untaggedBottle(input) ? water(input) : input, reagent);
    }

    /** One of the brewing stand's bottles without a tag. 1.8.9 wrote the potion into the damage value: such a bottle is no water. */
    private static boolean untaggedBottle(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return !stack.isEmpty() && stack.getTagCompound() == null && stack.getItemDamage() == 0
                && legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper.IS_POTION_ITEM.apply(stack);
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack water(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.addPotionToItemStack(stack.copy(), legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.WATER);
    }
}
