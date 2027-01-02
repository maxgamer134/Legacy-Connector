package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.lang.reflect.Constructor;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.DataWatcher;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingHurtEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a Minecraft 1.8.9 mod calls that the 1.12.2 shim does not have, and what the rows of {@code forward/1.8.9/call-redirects.tsv} point at (the
 * loader's {@code ForwardRedirects} rewrites the mod's bytecode; see docs/wiki/Legacy-1.8.9.md). The 1.11.2 helpers (registration, recipes) are reused.
 *
 * <p>1.8.9 registered blocks and items by name in preInit ({@code GameRegistry.registerBlock}), played sounds by their string name and read the held item
 * through {@code getCurrentEquippedItem}. Here the name goes through the typed registry like a registry event handler would, and the sound name becomes a
 * {@link SoundEvent}: a vanilla name through the table below, anything else (a mod's {@code modid:name}) as an event of that location.</p>
 */
public final class Redirects189 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.8.9");

    /**
     * {@code FluidUtil.interactWithTank(stack, player, tank, side)} (1.8.9 only): fills the held container from the tank, else empties it into the tank. The
     * later {@code interactWithFluidHandler} did the same on the side-less handler.
     */
    public static boolean interactWithTank(ItemStack stack, EntityPlayer player, legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidHandler tank,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
        if (stack == null || stack.isEmpty() || tank == null) return false;
        return org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.interactWithFluidHandler(stack,
                org.kylebeep.legacyconnector.v1_12_2.bridge.OldFluidHandlers1122.of(tank, side), player);
    }

    /** {@code GameData.getBlockItemMap()}: a plain map before 1.9, so a block and its double slab may be given one item. */
    public static java.util.Map<Block, Item> getBlockItemMap() {
        return legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.mcc$plainBlockItemMap();
    }

    /** {@code BiomeGenBase.BIOME_ID_MAP}: a live view of the biomes, keyed by display name ("Extreme Hills"); of two with one name the first. */
    public static final java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome> BIOME_ID_MAP = new java.util.AbstractMap<>() {
        private java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome> read() {
            var out = new java.util.LinkedHashMap<String, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome>();
            for (var biome : legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.REGISTRY) {
                if (biome != null && biome.getBiomeName() != null) out.putIfAbsent(biome.getBiomeName(), biome);
            }
            return out;
        }

        @Override
        public java.util.Set<Entry<String, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome>> entrySet() {
            return read().entrySet();
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.biome.Biome get(Object key) {
            return read().get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return read().containsKey(key);
        }
    };

    private Redirects189() {}

    // ------------------------------------------------------------------ results of bridged hooks (called from the loader's bridge methods)

    /** The answer for the off hand, where the 1.8 hook is not run: kind 0 an {@code ActionResult<ItemStack>} that passes, 1 an {@code EnumActionResult.PASS}. */
    public static Object handPass(Object player, Object hand, int kind) {
        if (kind == 1) return EnumActionResult.PASS;
        EntityPlayer p = (EntityPlayer) player;
        return new ActionResult<ItemStack>(EnumActionResult.PASS, p.getHeldItem((EnumHand) hand));
    }

    /** {@code Item.onItemUse}'s boolean: used the item or not. */
    public static Object actionResult(boolean used) {
        return used ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
    }

    /** {@link #actionResult} back: whether the game's own use, called by a mod's override, used the item. */
    public static boolean used(Object result) {
        return result == EnumActionResult.SUCCESS;
    }

    /** The stack of the game's own right click, called by a mod's override. */
    public static Object resultStack(Object result) {
        return result == null ? null : ((ActionResult<?>) result).getResult();
    }

    /** {@code Item.onItemRightClick}'s stack: the new held stack (null meant nothing held). A different stack replaces the held one and counts as used. */
    public static Object rightClickResult(Object result, Object player, Object hand) {
        EntityPlayer p = (EntityPlayer) player;
        EnumHand h = (EnumHand) hand;
        ItemStack held = p.getHeldItem(h);
        ItemStack r = result == null ? ItemStack.EMPTY : (ItemStack) result;
        if (r == held) return new ActionResult<ItemStack>(EnumActionResult.PASS, r);
        p.setHeldItem(h, r);
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, r);
    }

    /** A mob sound hook's name as the event ({@code null} stays {@code null}: no sound). */
    public static Object soundOf(Object name) {
        return name == null ? null : sound((String) name);
    }

    // ------------------------------------------------------------------ fields that became methods or objects

    /** The legacy entity's equals is the identity of the modern one: the server's and the client's entity of one id have a watcher each.
     * The entity itself keeps its watcher; here it is weak, because it refers to the entity and would keep it in memory as a value. */
    private static final java.util.Map<Entity, java.lang.ref.WeakReference<DataWatcher>> WATCHERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code entity.dataWatcher}: one facade per entity over its data manager. */
    public static DataWatcher dataWatcher(Entity entity) {
        if (entity == null) return null;
        if (entity.mcc$dataWatcher != null) return entity.mcc$dataWatcher;
        synchronized (WATCHERS) {
            // another legacy object of the same entity may have one already
            var known = WATCHERS.get(entity);
            DataWatcher watcher = known == null ? null : known.get();
            if (watcher == null) {
                watcher = new DataWatcher(entity);
                WATCHERS.put(entity, new java.lang.ref.WeakReference<>(watcher));
            }
            return entity.mcc$dataWatcher = watcher;
        }
    }

    /** {@code entity.dataWatcher = watcher}: the entity shows another one's values from then on, both share the watcher as in 1.8. */
    public static void setDataWatcher(Entity entity, DataWatcher watcher) {
        if (entity == null) return;
        entity.mcc$dataWatcher = watcher;
        if (watcher != null) WATCHERS.put(entity, new java.lang.ref.WeakReference<>(watcher));
    }

    /** {@code PlayerInteractEvent.action}, computed from the 1.12 subclass. */
    public static PlayerInteractEvent.Action interactAction(PlayerInteractEvent event) {
        if (event.mcc$action() != null) return event.mcc$action();
        if (event instanceof PlayerInteractEvent.RightClickBlock) return PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK;
        if (event instanceof PlayerInteractEvent.LeftClickBlock) return PlayerInteractEvent.Action.LEFT_CLICK_BLOCK;
        if (event instanceof PlayerInteractEvent.LeftClickEmpty) return PlayerInteractEvent.Action.OTHER;
        if (event instanceof PlayerInteractEvent.RightClickEmpty && event.getHand() != legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND) {
            return PlayerInteractEvent.Action.OTHER;
        }
        return PlayerInteractEvent.Action.RIGHT_CLICK_AIR;
    }

    /** {@code LivingHurtEvent.ammount = x} (1.8 had a public field). */
    public static void setAmmount(LivingHurtEvent event, float amount) {
        event.setAmount(amount);
    }

    // ------------------------------------------------------------------ sounds

    /** The event of a 1.8 sound name ("random.click", "modid:name"). */
    public static SoundEvent sound(String name) {
        if (name == null) return null;
        ResourceLocation id = new ResourceLocation(SoundNames189.modern(name));
        SoundEvent known = SoundEvent.REGISTRY.getObject(id);
        return known != null ? known : new SoundEvent(id);
    }

    /**
     * The category (the volume slider) of a 1.8 sound: its event's in sounds.json, whoever plays it and how; {@code SoundEventAccessorComposite.getSoundCategory}.
     * Since 1.9 whoever plays a sound says it. {@code other} where the event names none or is the game's own.
     */
    public static SoundCategory soundCategory(String name, SoundCategory other) {
        var source = org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge.legacySource(name, null);
        return source == null ? other : SoundCategory.valueOf(source.name());
    }

    public static SoundCategory soundCategory(ResourceLocation sound, SoundCategory other) {
        return sound == null ? other : soundCategory(sound.toString(), other);
    }

    /** {@code World.playSoundAtEntity(entity, name, volume, pitch)}. */
    public static void playSoundAtEntity(Object receiver, Entity entity, String name, float volume, float pitch) {
        World world = (World) receiver;
        SoundEvent event = sound(name);
        if (event == null || entity == null) return;
        world.mcc$playSound(entity, null, entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), event, soundCategory(name, SoundCategory.NEUTRAL), volume, pitch);
    }

    /** {@code World.playSoundEffect(x, y, z, name, volume, pitch)}. */
    public static void playSoundEffect(Object receiver, double x, double y, double z, String name, float volume, float pitch) {
        SoundEvent event = sound(name);
        if (event == null) return;
        World world = (World) receiver;
        world.mcc$playSound(null, null, x, y, z, event, soundCategory(name, SoundCategory.BLOCKS), volume, pitch); // on a client too, unlike 1.12.2's
    }

    /** {@code ItemRecord.recordName} (a field in 1.8): {@code "records." + recordName} is the disc's sound. */
    public static String recordName(legacyconnector.v1_12_2.net.minecraft.item.ItemRecord disc) {
        return disc.mcc$recordName();
    }

    /** The 1.9 to 1.12 level event of a 1.8 one: 1.9 renumbered the sounds (1005 played a record and became the iron door, 1010 the record). */
    static int levelEvent(int type) {
        return switch (type) {
            case 1003 -> 1006; // door
            case 1004 -> 1009; // fizz
            case 1005 -> 1010; // record
            case 1006 -> 1012; // door close
            case 1007 -> 1015; // ghast charge
            case 1008 -> 1016; // ghast fireball
            case 1009 -> 1018; // blaze fireball
            case 1010 -> 1019; // zombie at a wooden door
            case 1011 -> 1020; // zombie at an iron door
            case 1012 -> 1021; // door broken
            case 1013 -> 1023; // wither spawn (broadcast)
            case 1014 -> 1024; // wither shoot
            case 1015 -> 1025; // bat
            case 1016 -> 1026; // zombie infects
            case 1017 -> 1027; // zombie villager cured
            case 1018 -> 1028; // dragon death (broadcast)
            case 1020 -> 1029; // anvil break
            case 1021 -> 1030; // anvil use
            case 1022 -> 1031; // anvil land
            default -> type;
        };
    }

    /** {@code World.playAuxSFX(type, pos, data)}. */
    public static void playAuxSFX(Object world, int type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int data) {
        ((World) world).playEvent(levelEvent(type), pos, data);
    }

    /** {@code playAuxSFXAtEntity(player, type, pos, data)} of the world, or of a world listener (the renderer), which has the same method. */
    public static void playAuxSFXAtEntity(Object world, EntityPlayer player, int type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int data) {
        if (world instanceof legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener listener) listener.playEvent(player, levelEvent(type), pos, data);
        else ((World) world).playEvent(player, levelEvent(type), pos, data);
    }

    /** {@code World.playBroadcastSound(type, pos, data)}. */
    public static void playBroadcastSound(Object world, int type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int data) {
        ((World) world).playBroadcastSound(levelEvent(type), pos, data);
    }

    /** {@code Entity.playSound(name, volume, pitch)} (1.8 took a string). */
    public static void playSound(Object receiver, String name, float volume, float pitch) {
        Entity entity = (Entity) receiver;
        if (entity == null || entity.mcc$world() == null) return;
        boolean own = entity.mcc$modern() instanceof net.minecraft.world.entity.player.Player player && player.isLocalPlayer();
        playSound(entity.mcc$world(), entity, own, name, volume, pitch);
    }

    /**
     * An entity's sound was for everybody near, unless it was silent; a player's for everybody near but the player, whose own client ({@code own}) played it
     * itself: a mod that calls it on the client alone is heard there.
     */
    static void playSound(World world, Entity entity, boolean own, String name, float volume, float pitch) {
        if (own) {
            SoundEvent event = sound(name);
            if (event != null) world.playSound(entity.mcc$x(), entity.mcc$y(), entity.mcc$z(), event, soundCategory(name, entity.getSoundCategory()), volume, pitch, false);
        } else if (entity instanceof EntityPlayer player) {
            world.playSoundToNearExcept(player, name, volume, pitch);
        } else if (!entity.isSilent()) {
            playSoundAtEntity(world, entity, name, volume, pitch);
        }
    }

    // ------------------------------------------------------------------ hands and equipment

    /** {@code item.getSubItems(item, tab, list)} of 1.8 to 1.10 (a plain list): what 1.11 and later put into a {@code NonNullList}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void getSubItems(Object receiver, Item item, legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> out = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        ((Item) receiver).mcc$subItemsAnyTab(tab, out);
        list.addAll(out);
    }

    /** {@code block.getSubBlocks(item, tab, list)} of 1.8 to 1.10, see {@link #getSubItems}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void getSubBlocks(Object receiver, Item item, legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> out = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        ((Block) receiver).getSubBlocks(tab, out);
        list.addAll(out);
    }

    /** 1.8's armor type (0 helmet to 3 boots) as the equipment slot. */
    public static EntityEquipmentSlot armorSlot(int armorType) {
        return switch (armorType) {
            case 0 -> EntityEquipmentSlot.HEAD;
            case 1 -> EntityEquipmentSlot.CHEST;
            case 2 -> EntityEquipmentSlot.LEGS;
            default -> EntityEquipmentSlot.FEET;
        };
    }

    /** {@code BiomeGenBase.getBiomeGenArray()}: the biomes by numeric id (null where none). */
    public static legacyconnector.v1_12_2.net.minecraft.world.biome.Biome[] getBiomeGenArray() {
        return legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$biomeArray();
    }

    /** {@code biome.biomeID = id}: claims the numeric id (see Biome.mcc$claimId). */
    public static void setBiomeId(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome, int id) {
        legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.mcc$claimId(biome, id);
    }

    /** {@code block.getRegistryName()} / {@code item.getRegistryName()} of 1.8 answered a String ("modid:name"). */
    public static String registryName(Object entry) {
        legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<?> e = (legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry<?>) entry;
        ResourceLocation name = e.getRegistryName();
        return name == null ? null : name.toString();
    }

    public static Block setRegistryName(Block block, String name) {
        block.setRegistryName(name);
        return block;
    }

    public static Block setRegistryName(Block block, String modId, String name) {
        block.setRegistryName(modId, name);
        return block;
    }

    public static Block setRegistryName(Block block, ResourceLocation name) {
        block.setRegistryName(name);
        return block;
    }

    public static Item setRegistryName(Item item, String name) {
        item.setRegistryName(name);
        return item;
    }

    public static Item setRegistryName(Item item, String modId, String name) {
        item.setRegistryName(modId, name);
        return item;
    }

    public static Item setRegistryName(Item item, ResourceLocation name) {
        item.setRegistryName(name);
        return item;
    }

    /** {@code enchantment.effectId}. */
    public static int enchantmentId(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment) {
        return legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentID(enchantment);
    }

    /** {@code potion.id}. */
    public static int potionId(legacyconnector.v1_12_2.net.minecraft.potion.Potion potion) {
        return legacyconnector.v1_12_2.net.minecraft.potion.Potion.getIdFromPotion(potion);
    }

    /** {@code new PotionEffect(id, ...)}: the potion of a numeric id. */
    public static legacyconnector.v1_12_2.net.minecraft.potion.Potion potionById(int id) {
        return legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionById(id);
    }

    /**
     * 1.8 potion metadata, by the low four bits: the effect id, a hundredth part of the duration it has (0: instant), and whether it has a tier II
     * ({@code PotionHelper.potionAmplifiers}).
     */
    private static final int[][] POTION_DATA18 = {null, {10, 25, 1}, {1, 100, 1}, {12, 100, 0}, {19, 25, 1}, {6, 0, 1}, {16, 100, 0}, null, {18, 50, 0}, {5, 100, 1},
            {2, 50, 0}, {8, 100, 1}, {7, 0, 1}, {13, 100, 0}, {14, 100, 0}, null};

    /**
     * {@code PotionHelper.getPotionEffects(int meta, boolean)}: the effects of a 1.8 potion's damage value (bits 0-3 the effect, bit 5 tier II,
     * bit 6 extended, both at once possible; bit 14 a splash potion, whose effects are a quarter shorter). Null for water and the bottles that carry no effect, as in 1.8.
     */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect> potionEffects(int meta, boolean ignored) {
        int[] d = POTION_DATA18[meta & 15];
        if (d == null) return null;
        var potion = legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionById(d[0]);
        if (potion == null) return null;
        int amp = (meta & 32) != 0 ? d[2] : 0;
        int duration = 1;
        if (d[1] != 0) {
            duration = (int) Math.round((((meta & 64) != 0 ? 9600 : 3600) >> amp) * (d[1] / 100D));
            if ((meta & 16384) != 0) duration = (int) Math.round(duration * 0.75D + 0.5D);
        }
        java.util.List<legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect> out = new java.util.ArrayList<>();
        out.add(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(potion, duration, amp));
        return out;
    }

    /**
     * {@code stack.getMetadata()} / {@code getItemDamage()} of 1.8: a vanilla potion carried its kind in the damage value (8193 regeneration,
     * 8225 its tier II, 8257 its extended form; 16385 to throw, without bit 13, which gunpowder takes away); the modern potion keeps it in its contents, so the value is rebuilt from them.
     */
    public static int itemMeta(Object receiver) {
        ItemStack stack = (ItemStack) receiver;
        int damage = org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.getItemDamage(stack);
        if (damage != 0 || stack.isEmpty() || stack.getItem() == null) return damage;
        if (stack.getItem().mcc$vanillaModern == net.minecraft.world.item.Items.SPLASH_POTION) return drinkableMeta(stack) & ~8192 | 16384;
        return stack.getItem().mcc$vanillaModern == net.minecraft.world.item.Items.POTION ? drinkableMeta(stack) : damage;
    }

    private static int drinkableMeta(ItemStack stack) {
        try {
            var contents = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class.isInstance(stack)
                    ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).get(net.minecraft.core.component.DataComponents.POTION_CONTENTS) : null;
            if (contents == null || contents.potion().isEmpty()) return 0;
            var key = contents.potion().get().unwrapKey();
            if (key.isEmpty()) return 0;
            String name = key.get().location().getPath();
            int flags = 0;
            if (name.startsWith("long_")) { flags = 64; name = name.substring(5); }
            else if (name.startsWith("strong_")) { flags = 32; name = name.substring(7); }
            return switch (name) {
                case "awkward" -> 16;
                case "thick" -> 32;
                case "mundane" -> 8192; // or 64, by redstone: only the first could be made a splash potion
                case "regeneration" -> 8192 | 1 | flags;
                case "swiftness" -> 8192 | 2 | flags;
                case "fire_resistance" -> 8192 | 3 | flags;
                case "poison" -> 8192 | 4 | flags;
                case "healing" -> 8192 | 5 | flags;
                case "night_vision" -> 8192 | 6 | flags;
                case "weakness" -> 8192 | 8 | flags;
                case "strength" -> 8192 | 9 | flags;
                case "slowness" -> 8192 | 10 | flags;
                case "leaping" -> 8192 | 11 | flags;
                case "harming" -> 8192 | 12 | flags;
                case "water_breathing" -> 8192 | 13 | flags;
                case "invisibility" -> 8192 | 14 | flags;
                default -> 0;
            };
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** {@code biome.biomeID} (a static read of the field in 1.8, here by the instance): the registry id. */
    public static int biomeId(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) {
        return legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(biome);
    }

    /** {@code EntityPlayer.swingItem()}. */
    public static void swingItem(Object receiver) {
        ((EntityLivingBase) receiver).swingArm(EnumHand.MAIN_HAND);
    }

    /** {@code EntityPlayer.attackTargetEntityWithCurrentItem(entity)}: 1.8 had no attack cooldown, which never runs down on a fake player. */
    public static void attackTargetEntityWithCurrentItem(Object receiver, Entity target) {
        var player = ((EntityPlayer) receiver).mcc$player();
        if (target == null || target.mcc$entity == null) return;
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) org.kylebeep.legacyconnector.core.FakePlayerAttacks.attack(player, target.mcc$entity);
        else ((EntityPlayer) receiver).attackTargetEntityWithCurrentItem(target);
    }

    /** {@code EntityLivingBase.getEquipmentInSlot(i)}: 0 is the held item, 1 to 4 boots to helmet. */
    public static ItemStack getEquipmentInSlot(Object receiver, int slot) {
        EntityLivingBase entity = (EntityLivingBase) receiver;
        return switch (slot) {
            case 0 -> entity.getHeldItemMainhand();
            case 1 -> entity.getItemStackFromSlot(EntityEquipmentSlot.FEET);
            case 2 -> entity.getItemStackFromSlot(EntityEquipmentSlot.LEGS);
            case 3 -> entity.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
            case 4 -> entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
            default -> ItemStack.EMPTY;
        };
    }

    /** {@code EntityPlayer.getCurrentArmor(i)}: 0 is the boots. */
    public static ItemStack getCurrentArmor(Object entity, int slot) {
        return getEquipmentInSlot(entity, slot + 1);
    }

    /** {@code setCurrentItemOrArmor(i, stack)}: every entity has it, only living ones do something. */
    public static void setCurrentItemOrArmor(Object receiver, int slot, ItemStack stack) {
        if (!(receiver instanceof EntityLivingBase entity)) return;
        switch (slot) {
            case 0 -> entity.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, stack);
            case 1 -> entity.setItemStackToSlot(EntityEquipmentSlot.FEET, stack);
            case 2 -> entity.setItemStackToSlot(EntityEquipmentSlot.LEGS, stack);
            case 3 -> entity.setItemStackToSlot(EntityEquipmentSlot.CHEST, stack);
            case 4 -> entity.setItemStackToSlot(EntityEquipmentSlot.HEAD, stack);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ world and stacks

    /** {@code stack.readFromNBT(nbt)}: an id that is no string is the item's number. */
    public static void readFromNBT(ItemStack stack, NBTTagCompound nbt) {
        if (stack == null || stack == ItemStack.EMPTY) throw new NullPointerException(); // a null stack arrives here as the shared empty one
        if (nbt.hasKey("id", 8)) stack.readFromNBT(nbt);
        else stack.mcc$readFromNBT(nbt, legacyconnector.v1_12_2.net.minecraft.item.Item.getItemById(nbt.getShort("id")));
    }

    /** {@code markBlockForUpdate(pos)} of the world; world listeners (the renderer) and the chunk map have the same method. */
    public static void markBlockForUpdate(Object receiver, BlockPos pos) {
        if (receiver instanceof legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener listener) {
            listener.notifyBlockUpdate(null, pos, null, null, 3);
            return;
        }
        if (receiver instanceof legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap chunks) {
            chunks.markBlockForUpdate(pos);
            return;
        }
        World world = (World) receiver;
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
    }

    /** {@code AxisAlignedBB.fromBounds(...)}: 1.8 made boxes with a static factory. */
    public static AxisAlignedBB fromBounds(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new AxisAlignedBB(x1, y1, z1, x2, y2, z2);
    }

    // ------------------------------------------------------------------ attribute modifiers without a slot

    /** The slot a 1.8 item's modifiers count in: an armor's own slot, else the main hand. */
    public static Object modifierSlot(Object item) {
        return item instanceof ItemArmor armor && armor.armorType != null ? armor.armorType : EntityEquipmentSlot.MAINHAND;
    }

    public static boolean modifiersApply(Object item, Object slot) {
        return slot == modifierSlot(item);
    }

    // ------------------------------------------------------------------ values 1.9 gave a type of their own (BridgeMethods)

    /** 1.8's click mode: the same order as {@code ClickType}. */
    public static Object clickType(int mode) {
        var all = legacyconnector.v1_12_2.net.minecraft.inventory.ClickType.values();
        return mode < 0 || mode >= all.length ? all[0] : all[mode];
    }

    /** 1.8's equipment number: 0 held, 1 feet to 4 head. */
    public static Object slotOfIndex(int index) {
        return switch (index) {
            case 1 -> EntityEquipmentSlot.FEET;
            case 2 -> EntityEquipmentSlot.LEGS;
            case 3 -> EntityEquipmentSlot.CHEST;
            case 4 -> EntityEquipmentSlot.HEAD;
            default -> EntityEquipmentSlot.MAINHAND;
        };
    }

    public static int slotIndexOf(Object slot) {
        return switch ((EntityEquipmentSlot) slot) {
            case FEET -> 1;
            case LEGS -> 2;
            case CHEST -> 3;
            case HEAD -> 4;
            default -> 0;
        };
    }

    /** 1.8's armour type: 0 head to 3 feet. */
    public static Object slotOfArmorType(int armorType) {
        return armorSlot(armorType);
    }

    /** -1 for a hand, which no armour type is. */
    public static int armorTypeOf(Object slot) {
        int index = slot == null ? 0 : slotIndexOf(slot);
        return index == 0 ? -1 : 4 - index;
    }

    /** {@code ItemArmor.armorType}. */
    public static int armorType(ItemArmor item) {
        return armorTypeOf(item.armorType);
    }

    /** 1.8's mobility flag: 0 moves, 1 breaks, 2 stays. */
    public static Object pushReaction(int flag) {
        return flag == 1 ? legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.DESTROY : flag == 2 ? legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.BLOCK : legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.NORMAL;
    }

    public static int mobilityFlag(Object reaction) {
        return reaction == legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.DESTROY ? 1 : reaction == legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.BLOCK ? 2 : 0;
    }

    /** The name a 1.8 mod is given for a sound: 1.12's, which every by-name call here takes too. */
    public static Object soundName(Object sound) {
        return sound == null ? null : ((SoundEvent) sound).getSoundName().toString();
    }

    /** The id of a 1.8 sound event name. */
    public static ResourceLocation soundId(ResourceLocation sound) {
        if (sound == null) return null;
        SoundEvent event = sound("minecraft".equals(sound.getNamespace()) ? sound.getResourcePath() : sound.toString());
        return event.getSoundName();
    }

    /** 1.8 kept an owner as the text of the id, empty for none. */
    public static Object ownerName(Object uuid) {
        return uuid == null ? "" : uuid.toString();
    }

    public static Object ownerUuid(Object name) {
        if (name == null || ((String) name).isEmpty()) return null;
        try {
            return java.util.UUID.fromString((String) name);
        } catch (IllegalArgumentException e) {
            return null; // a player name from an old world
        }
    }

    /** The state at a position a 1.8 block method was called with, when it is that block's; else the block's default state. */
    public static Object stateAt(Object block, Object access, Object pos) {
        Block b = (Block) block;
        if (access != null && pos != null) {
            try {
                IBlockState state = ((legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess) access).getBlockState((BlockPos) pos);
                if (state != null && state.getBlock() == b) return state;
            } catch (RuntimeException e) {
                // an access that cannot answer there
            }
        }
        return b.getDefaultState();
    }

    // ------------------------------------------------------------------ blocks

    /** {@code Block.getRenderColor}: the item colour of vanilla's tinted blocks, white for the others. */
    public static int renderColor(Block block, IBlockState state) {
        var name = block.getRegistryName();
        if (name == null || !"minecraft".equals(name.getNamespace())) return 0xFFFFFF;
        return switch (name.getResourcePath()) {
            case "grass" -> 0x7CBD6B;
            case "tallgrass" -> state != null && block.getMetaFromState(state) == 0 ? 0xFFFFFF : 0x7CBD6B;
            case "leaves" -> switch (state == null ? 0 : block.getMetaFromState(state) & 3) {
                case 1 -> 0x619961;
                case 2 -> 0x80A755;
                default -> 0x48B518;
            };
            case "leaves2", "vine" -> 0x48B518;
            case "waterlily" -> 0x71C35C;
            default -> 0xFFFFFF;
        };
    }

    public static double minX(Block b) {
        return b.mcc$bounds18()[0];
    }

    public static double minY(Block b) {
        return b.mcc$bounds18()[1];
    }

    public static double minZ(Block b) {
        return b.mcc$bounds18()[2];
    }

    public static double maxX(Block b) {
        return b.mcc$bounds18()[3];
    }

    public static double maxY(Block b) {
        return b.mcc$bounds18()[4];
    }

    public static double maxZ(Block b) {
        return b.mcc$bounds18()[5];
    }

    public static void setMinX(Block b, double v) {
        b.mcc$bound18(0, v);
    }

    public static void setMinY(Block b, double v) {
        b.mcc$bound18(1, v);
    }

    public static void setMinZ(Block b, double v) {
        b.mcc$bound18(2, v);
    }

    public static void setMaxX(Block b, double v) {
        b.mcc$bound18(3, v);
    }

    public static void setMaxY(Block b, double v) {
        b.mcc$bound18(4, v);
    }

    public static void setMaxZ(Block b, double v) {
        b.mcc$bound18(5, v);
    }

    // ------------------------------------------------------------------ registration in constructors

    /** The name a self-registering 1.8 potion or enchantment gets: a name without a mod id belongs to the mod being loaded. */
    public static ResourceLocation ownName(ResourceLocation name) {
        if (!"minecraft".equals(name.getNamespace())) return name;
        String mod = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
        return mod == null || mod.equals("minecraft") ? name : new ResourceLocation(mod, name.getResourcePath());
    }

    /** The rarity whose weight (10, 5, 2, 1) is the nearest. */
    public static legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity rarity(int weight) {
        return weight >= 8 ? legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity.COMMON : weight >= 4 ? legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity.UNCOMMON
                : weight >= 2 ? legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity.RARE : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity.VERY_RARE;
    }

    /** 1.8 asked the worn armour for armour enchantments and the held item for the others. */
    public static EntityEquipmentSlot[] enchantmentSlots(legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType type) {
        EntityEquipmentSlot[] armor = {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
        if (type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ARMOR || type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ARMOR_HEAD || type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ARMOR_CHEST
                || type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ARMOR_LEGS || type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ARMOR_FEET) return armor;
        if (type == legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.ALL || type == null) {
            return new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND, armor[0], armor[1], armor[2], armor[3]};
        }
        return new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND};
    }

    /** The extra argument that picks the 1.8 constructor of a thrown entity. */
    public static Void thrown() {
        return null;
    }

    // ------------------------------------------------------------------ entities and events

    /** {@code EntityArrow.canBePickedUp}: 0 no, 1 yes, 2 in creative mode. */
    public static int canBePickedUp(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow arrow) {
        return legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow.mcc$get$pickupStatus(arrow).ordinal();
    }

    public static void setCanBePickedUp(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow arrow, int value) {
        legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow.mcc$set$pickupStatus(arrow,
                legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow.PickupStatus.getByOrdinal(value));
    }

    /** {@code EntityMoveHelper.update}: whether there is somewhere to go. */
    public static boolean moveUpdate(legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper helper) {
        return helper.action == legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.Action.MOVE_TO;
    }

    public static void setMoveUpdate(legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper helper, boolean update) {
        helper.action = update ? legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.Action.MOVE_TO : legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.Action.WAIT;
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result useBlock(PlayerInteractEvent event) {
        return event instanceof PlayerInteractEvent.RightClickBlock r ? r.getUseBlock() : event instanceof PlayerInteractEvent.LeftClickBlock l ? l.getUseBlock()
                : event.mcc$useBlock();
    }

    public static void setUseBlock(PlayerInteractEvent event, legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result result) {
        if (event instanceof PlayerInteractEvent.RightClickBlock r) r.setUseBlock(result);
        else if (event instanceof PlayerInteractEvent.LeftClickBlock l) l.setUseBlock(result);
        else event.mcc$useBlock(result);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result useItem(PlayerInteractEvent event) {
        return event instanceof PlayerInteractEvent.RightClickBlock r ? r.getUseItem() : event instanceof PlayerInteractEvent.LeftClickBlock l ? l.getUseItem()
                : event.mcc$useItem();
    }

    public static void setUseItem(PlayerInteractEvent event, legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result result) {
        if (event instanceof PlayerInteractEvent.RightClickBlock r) r.setUseItem(result);
        else if (event instanceof PlayerInteractEvent.LeftClickBlock l) l.setUseItem(result);
        else event.mcc$useItem(result);
    }

    /** {@code PlaySoundAtEntityEvent.name}. */
    public static String playedSound(legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent event) {
        return (String) soundName(event.getSound());
    }

    public static void setPlayedSound(legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent event, String name) {
        event.setSound(sound(name));
    }

    /** {@code ForgeEventFactory.onBucketUse}: the stack a handler put in place of the bucket, null when none did. */
    public static ItemStack onBucketUse(EntityPlayer player, World world, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target) {
        var result = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onBucketUse(player, world, stack, target);
        return result == null ? null : result.getResult();
    }

    // ------------------------------------------------------------------ potions by damage value

    private static final String[] POTION_NAMES = {null, "regeneration", "swiftness", "fire_resistance", "poison", "healing", "night_vision", null, "weakness", "strength",
            "slowness", "leaping", "harming", "water_breathing", "invisibility", null};
    /** Bit n: potion n has a strong / a long form in 1.12. */
    private static final int STRONG = 1 << 1 | 1 << 2 | 1 << 4 | 1 << 5 | 1 << 9 | 1 << 11 | 1 << 12, LONG = 0x7FFE & ~(1 << 5 | 1 << 7 | 1 << 12);

    /** The 1.12 potion type of a 1.8 potion's damage: the low four bits are the effect, 0x20 the second level, 0x40 the longer time. */
    static String potionName(int damage) {
        int effect = damage & 15;
        if (POTION_NAMES[effect] == null) return "water";
        if ((damage & 0x20) != 0 && (STRONG >> effect & 1) != 0) return "strong_" + POTION_NAMES[effect];
        if ((damage & 0x40) != 0 && (LONG >> effect & 1) != 0) return "long_" + POTION_NAMES[effect];
        return POTION_NAMES[effect];
    }

    /** The splash potion 1.8 meant with a damage value. */
    public static ItemStack splashPotion(int damage) {
        return legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.addPotionToItemStack(new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SPLASH_POTION),
                legacyconnector.v1_12_2.net.minecraft.potion.PotionType.getPotionTypeForName("minecraft:" + potionName(damage)));
    }

    // ------------------------------------------------------------------ members with another return type

    /** {@code Enchantment.getWeight()} (1.12's {@code getRarity} under the same SRG name). */
    public static int enchantmentWeight(Object enchantment) {
        return ((legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment) enchantment).getRarity().getWeight();
    }

    /** {@code StructureStart.getComponents()}: the list the start keeps. */
    public static java.util.LinkedList<?> components(Object start) {
        java.util.List<?> kept = ((legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureStart) start).getComponents();
        return kept instanceof java.util.LinkedList<?> list ? list : new java.util.LinkedList<>(kept);
    }

    // ------------------------------------------------------------------ client

    /** {@code EntityFX.noClip}, 1.12's {@code canCollide} the other way round. */
    public static boolean particleNoClip(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
        return !particle.mcc$canCollide();
    }

    public static void setParticleNoClip(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle, boolean noClip) {
        particle.mcc$canCollide(!noClip);
    }

    /** {@code Block.getMixedBrightnessForBlock}: sky and block light of the place, with the block's own light. */
    public static int mixedBrightness(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return ((Block) block).getPackedLightmapCoords(world.getBlockState(pos), world, pos);
    }

    /** {@code Block.getStateForEntityRender}: the state a block is drawn with outside the world, unless the mod's own block says otherwise. */
    public static IBlockState stateForEntityRender(Object block, IBlockState state) {
        return state;
    }

    /** {@code Potion.getDurationString(effect)}. */
    public static String durationString(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect) {
        return legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionDurationString(effect, 1.0F);
    }

    /** {@code GameRegistry.registerItem(item, name, modId)}: 1.8 used the active mod's id whatever was passed. */
    public static Item registerItem(Item item, String name, String modId) {
        return org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.registerItemReturning(item, name);
    }

    /** {@code Block.colorMultiplier(world, pos)}: the tint of the first render pass. */
    public static int colorMultiplier(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos) {
        return ((Block) block).colorMultiplier(world, pos, 0);
    }

    /** {@code CrashReportCategory.addCrashSectionCallable}: a detail whose value is worked out when the report is written. */
    public static void addCrashSectionCallable(Object category, String name, java.util.concurrent.Callable<?> value) {
        ((legacyconnector.v1_12_2.net.minecraft.crash.CrashReportCategory) category).addDetail(name, () -> String.valueOf(value.call()));
    }

    // ------------------------------------------------------------------ members 1.9 gave a hand, a result or another owner

    /** {@code ItemPotion.getEffects(stack)}: null for a bottle without effects, as in 1.8. */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect> potionEffectsOf(Object potion, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        var effects = legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getEffectsFromStack(stack);
        return effects.isEmpty() ? potionEffects(itemMeta(stack), false) : effects;
    }

    /** {@code ItemPotion.getEffects(damage)}. */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect> potionEffectsOfMeta(Object potion, int meta) {
        return potionEffects(meta, false);
    }

    /** {@code PotionHelper.calcPotionLiquidColor(effects)}: the mixed colour, water's for none. */
    public static int potionColor(java.util.Collection<legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect> effects) {
        return legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionColorFromEffectList(effects == null ? java.util.List.of() : effects);
    }

    /** {@code stack.useItemRightClick(world, player)} answered the stack that replaces the held one. */
    public static ItemStack useItemRightClick(Object stack, World world, EntityPlayer player) {
        ItemStack used = (ItemStack) stack;
        ActionResult<ItemStack> result = org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.usedUp(used) ? used.mcc$item().onItemRightClick(world, player, EnumHand.MAIN_HAND)
                : used.useItemRightClick(world, player, EnumHand.MAIN_HAND);
        return result == null ? (ItemStack) stack : result.getResult();
    }

    /** {@code entity.interactAt(player, point)}: true when the entity used the click. */
    public static boolean interactAt(Object entity, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d point) {
        return ((Entity) entity).applyPlayerInteraction(player, point, EnumHand.MAIN_HAND) == EnumActionResult.SUCCESS;
    }

    /** {@code ForgeHooks.onLivingAttack} of 1.8: true when the attack was cancelled (1.12's form of the same name answers the opposite). */
    public static boolean onLivingAttack(EntityLivingBase entity, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingAttackEvent(entity, source, amount));
    }

    /** {@code toolMaterial.customCraftingMaterial = item}. */
    public static void setCraftingMaterial(Item.ToolMaterial material, Item item) {
        material.setRepairItem(item == null ? ItemStack.EMPTY : new ItemStack(item));
    }

    // ------------------------------------------------------------------ members 1.9 gave another name, owner or shape (list 2a, first half)

    /** {@code CommandBase.getEntity(sender, argument)}: 1.8 looked the server up itself. */
    public static Entity getEntity(legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender, String argument) throws legacyconnector.v1_12_2.net.minecraft.command.CommandException {
        return getEntity(sender, argument, Entity.class);
    }

    public static Entity getEntity(legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender, String argument, Class<? extends Entity> type) throws legacyconnector.v1_12_2.net.minecraft.command.CommandException {
        return legacyconnector.v1_12_2.net.minecraft.command.CommandBase.getEntity(org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.minecraftServer(), sender, argument, type);
    }

    /** {@code EnchantmentHelper.buildEnchantmentList(random, stack, level)}: null when nothing fits (1.9: an empty list); 1.8 knew no treasure enchantments. */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData> buildEnchantmentList(java.util.Random random, ItemStack stack, int level) {
        var list = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.buildEnchantmentList(random, stack, level, false);
        return list == null || list.isEmpty() ? null : list;
    }

    /** {@code EnchantmentHelper.getDepthStriderModifier(entity)}: 1.9 asks living entities only; no other has armour. */
    public static int depthStrider(Entity entity) {
        return entity instanceof EntityLivingBase living ? legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getDepthStriderModifier(living) : 0;
    }

    /**
     * {@code Entity.serverPosX}: where the server last said the entity is, in 1/32 block. The game keeps it with the entity as a point ({@code VecDeltaCodec});
     * on a server's own entities that is 0, as 1.8's field was.
     */
    public static int serverPosX(Entity entity) {
        return (int) (Entity.mcc$get$serverPosX(entity) >> 7); // 1/4096 to 1/32
    }

    public static int serverPosY(Entity entity) {
        return (int) (Entity.mcc$get$serverPosY(entity) >> 7); // 1/4096 to 1/32
    }

    public static int serverPosZ(Entity entity) {
        return (int) (Entity.mcc$get$serverPosZ(entity) >> 7); // 1/4096 to 1/32
    }

    public static void setServerPosX(Entity entity, int value) {
        Entity.mcc$set$serverPosX(entity, (long) value << 7);
    }

    public static void setServerPosY(Entity entity, int value) {
        Entity.mcc$set$serverPosY(entity, (long) value << 7);
    }

    public static void setServerPosZ(Entity entity, int value) {
        Entity.mcc$set$serverPosZ(entity, (long) value << 7);
    }

    static int serverPos(double coordinate) {
        return (int) Math.floor(coordinate * 32.0D);
    }

    /** {@code EntityLiving.getArmorItemForSlot(slot, tier)}: the armour (0 leather to 4 diamond) of a slot from 1, the feet, to 4, the head; null for others. */
    public static Item armorItemForSlot(int slot, int tier) {
        return slot < 1 || slot > 4 ? null : legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.getArmorByChance((EntityEquipmentSlot) slotOfIndex(slot), tier);
    }

    /** {@code entity.setEquipmentDropChance(slot, chance)}: slot 0 the held item, 1 to 4 the armour from the feet. */
    public static void setEquipmentDropChance(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, int slot, float chance) {
        if (slot < 0 || slot > 4) throw new ArrayIndexOutOfBoundsException(slot); // 1.8 wrote into an array of five
        entity.setDropChance((EntityEquipmentSlot) slotOfIndex(slot), chance);
    }

    /** {@code EntityEggInfo.spawnedID}: the entity's number (1.9 to 1.12: its name); 0, which 1.8 gave to none, when the egg's entity has no number. */
    public static int spawnedId(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo egg) {
        Class<? extends Entity> type = egg.spawnedID == null ? null : legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getClass(egg.spawnedID);
        return type == null ? 0 : legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getID(type);
    }


    /** {@code BlockLiquid.getLevel(world, pos)}: the level of this liquid there, -1 where another material is. */
    public static int liquidLevel(legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return state.getMaterial() == block.getDefaultState().getMaterial() ? state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid.LEVEL) : -1;
    }

    /** {@code Block.canBeReplacedByLeaves(world, pos)} of Forge for 1.8: everything that is not a full block. A block whose class has its own answer is asked. */
    public static boolean canBeReplacedByLeaves(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos) {
        if (org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.answersLeaves((Block) block)) return ((Block) block).canBeReplacedByLeaves(world.getBlockState(pos), world, pos);
        return superCanBeReplacedByLeaves(block, world, pos);
    }

    /** {@code super.canBeReplacedByLeaves(world, pos)} in a 1.8 block. */
    public static boolean superCanBeReplacedByLeaves(Object block, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos) {
        return !((Block) block).isFullBlock();
    }
}
