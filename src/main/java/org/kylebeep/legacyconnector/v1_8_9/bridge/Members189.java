package org.kylebeep.legacyconnector.v1_8_9.bridge;

import com.google.common.collect.ImmutableList;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketPlayer;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketPlayerTryUseItemOnBlock;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChat;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMapEntry;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.LongHashMap;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.event.ServerChatEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.FMLControlledNamespacedRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate;

/**
 * Members of 1.8.9 that 1.12.2 has under another name, shape or owner (targets of rows in {@code forward/1.8.9/member-manual.tsv}; no client class here,
 * those are in {@link ClientMembers189}). Stacks come from the mod as 1.8 had them: null for none.
 */
public final class Members189 {
    private Members189() {}

    /** {@code OreDictionary.EMPTY_LIST}: an ImmutableList in 1.8, a NonNullList since 1.11. */
    public static final ImmutableList<ItemStack> EMPTY_ORES = ImmutableList.of();

    // ------------------------------------------------------------------ entities

    private static ItemStack out(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack;
    }

    private static ItemStack in(ItemStack stack) {
        return stack == null ? ItemStack.EMPTY : stack;
    }

    /** {@code player.itemInUse}: null while nothing is used. */
    public static ItemStack itemInUse(EntityPlayer player) {
        return out(player.getActiveItemStack());
    }

    /** {@code player.itemInUseCount}: the ticks left. */
    public static int itemInUseCount(EntityPlayer player) {
        return player.getItemInUseCount();
    }

    // ------------------------------------------------------------------ items

    public static EnumHand mainHand() {
        return EnumHand.MAIN_HAND;
    }

    /**
     * Runs a hook of 1.12, which reads the stack from the hand, for a stack a 1.8 caller passed itself: it lies in the main hand meanwhile. What is left
     * of it goes back to the caller's stack and the player gets the held one again. A stack of another item the hook put into the hand stays there: 1.8's
     * hooks wrote the slot themselves.
     */
    private static <T> T holding(EntityPlayer player, ItemStack stack, Supplier<T> hook) {
        ItemStack used = in(stack);
        if (player == null) return hook.get();
        ItemStack held = player.getHeldItem(EnumHand.MAIN_HAND);
        if (used == held || used.isEmpty() && held.isEmpty()) return hook.get();
        Item item = used.getItem();
        player.setHeldItem(EnumHand.MAIN_HAND, used);
        try {
            return hook.get();
        } finally {
            ItemStack after = player.getHeldItem(EnumHand.MAIN_HAND);
            if (after.isEmpty() || same(after, used) || after.getItem() == item) {
                takeBack(used, after);
                player.setHeldItem(EnumHand.MAIN_HAND, held);
            }
        }
    }

    /** The slot may hand out another object for the stack that was put there (after the game's own code ran): the caller's stack gets what is left. */
    private static void takeBack(ItemStack used, ItemStack left) {
        if (used == ItemStack.EMPTY || same(left, used)) return;
        if (!left.isEmpty()) {
            used.setCount(left.getCount()); // first: a used-up stack does not ask its item where the damage goes
            used.setItemDamage(left.getItemDamage());
            used.setTagCompound(left.getTagCompound());
        } else used.setCount(0);
    }

    /** {@code item.itemInteractionForEntity(stack, player, target)}. */
    public static boolean itemInteraction(Item item, ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        return holding(player, stack, () -> item.itemInteractionForEntity(in(stack), player, target, EnumHand.MAIN_HAND));
    }

    /** {@code item.onItemUseFirst(stack, player, world, pos, side, hitX, hitY, hitZ)}: true ended the click, which is SUCCESS now (the default was false, now PASS). */
    public static boolean itemUseFirst(Item item, ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ) {
        return holding(player, stack, () -> item.onItemUseFirst(player, world, pos, side, hitX, hitY, hitZ, EnumHand.MAIN_HAND)) == EnumActionResult.SUCCESS;
    }

    /** {@code item.onItemUse(stack, player, world, pos, side, hitX, hitY, hitZ)} on another item (bone meal, a block to place). */
    public static boolean itemUse(Item item, ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ) {
        return holding(player, stack, () -> item.onItemUse(player, world, pos, EnumHand.MAIN_HAND, side, hitX, hitY, hitZ)) == EnumActionResult.SUCCESS;
    }

    /** {@code item.onItemRightClick(stack, world, player)}: the caller gets the stack that takes the passed one's place, the hand keeps its own. */
    public static ItemStack itemRightClick(Item item, ItemStack stack, World world, EntityPlayer player) {
        if (player == null || stack == null) return stack;
        ItemStack held = player.getHeldItem(EnumHand.MAIN_HAND);
        if (held != stack) player.setHeldItem(EnumHand.MAIN_HAND, stack);
        try {
            ActionResult<ItemStack> answer = item.onItemRightClick(world, player, EnumHand.MAIN_HAND);
            ItemStack result = answer == null ? stack : in(answer.getResult());
            if (!result.isEmpty() && result.getItem() != stack.getItem()) return result;
            // the hand may have handed out another view of the stack
            takeBack(stack, result);
            return stack;
        } finally {
            if (!same(player.getHeldItem(EnumHand.MAIN_HAND), held)) player.setHeldItem(EnumHand.MAIN_HAND, held);
        }
    }

    /** {@code ForgeHooks.onPlaceItemIntoWorld} answered what the item's use did. */
    public static boolean placeItemIntoWorld(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ) {
        return holding(player, stack, () -> {
            ItemStack used = in(stack);
            // the hook clicks with the modern stack behind this one: it has to be the one in the hand, or an item that shrinks the hand's stack and
            // an item that shrinks the clicking one disagree on what is left
            var p = player == null ? null : player.mcc$player();
            if (p != null && !used.isEmpty() && used.mcc$backing() == null && player.getHeldItem(EnumHand.MAIN_HAND) == used && !p.getMainHandItem().isEmpty()) {
                used.mcc$bind(p.getMainHandItem());
            }
            return ForgeHooks.onPlaceItemIntoWorld(used, player, world, pos, side, hitX, hitY, hitZ, EnumHand.MAIN_HAND) == EnumActionResult.SUCCESS;
        });
    }

    /** {@code ForgeEventFactory.onPlayerDestroyItem(player, stack)}: 1.8 had one hand. */
    public static void onPlayerDestroyItem(EntityPlayer player, ItemStack stack) {
        ForgeEventFactory.onPlayerDestroyItem(player, in(stack), EnumHand.MAIN_HAND);
    }

    /** {@code stack.canHarvestBlock(block)}. */
    public static boolean canHarvestBlock(ItemStack stack, Block block) {
        return stack.canHarvestBlock(stateOf(block));
    }

    /** The state that stands for a block where 1.9 passes one. */
    public static IBlockState stateOf(Block block) {
        return (block == null ? Blocks.AIR : block).getDefaultState();
    }

    /** {@code material.getDamageReductionAmount(armorType)}: 0 head to 3 feet. */
    public static int armorReduction(ItemArmor.ArmorMaterial material, int armorType) {
        return material.getDamageReductionAmount(Redirects189.armorSlot(armorType));
    }

    /**
     * {@code container.enchantmentIds}: the id and the level (above bit 8) of the enchantment each button hints at, -1 for none; 1.9 split it in two arrays.
     * A copy: the only writers were the container itself and its window properties. An id that does not fit the eight bits is no hint, it would name another
     * enchantment.
     */
    public static int[] enchantmentIds(ContainerEnchantment container) {
        int[] ids = new int[container.enchantClue.length];
        for (int i = 0; i < ids.length; i++) {
            int id = container.enchantClue[i], level = container.worldClue[i];
            ids[i] = id < 0 || id > 255 ? -1 : id | Math.max(level, 0) << 8;
        }
        return ids;
    }

    // ------------------------------------------------------------------ the server's player classes

    /** {@code playerManager.getPlayerInstance(chunkX, chunkZ, create)}. */
    public static PlayerChunkMapEntry playerInstance(PlayerChunkMap map, int chunkX, int chunkZ, boolean create) {
        PlayerChunkMapEntry entry = map.getEntry(chunkX, chunkZ);
        return entry == null && create ? map.getOrCreateEntry(chunkX, chunkZ) : entry;
    }

    /**
     * {@code theItemInWorldManager.tryUseItem(player, world, stack)}: the right click of a stack, whose result goes to the current slot, whichever slot the
     * stack came from. No interact event is posted here: 1.8 posted it before, in the packet handler.
     */
    public static boolean tryUseItem(PlayerInteractionManager manager, EntityPlayer player, World world, ItemStack stack) {
        if (manager.getGameType() == GameType.SPECTATOR) return false;
        int size = stack.getCount(), meta = stack.mcc$rawDamage();
        ItemStack held = player.getHeldItem(EnumHand.MAIN_HAND);
        if (held != stack) player.setHeldItem(EnumHand.MAIN_HAND, stack);   // 1.12's items read the stack from the hand
        var p = player.mcc$player();
        var inHand = p == null ? null : p.getMainHandItem();
        ItemStack result = null;
        try {
            ActionResult<ItemStack> answer = stack.useItemRightClick(world, player, EnumHand.MAIN_HAND);
            result = answer == null ? stack : in(answer.getResult());
        } finally {
            if (result == null && held != stack) player.setHeldItem(EnumHand.MAIN_HAND, held);
        }
        if (result != stack && inHand != null && result.mcc$backing() == inHand) {
            // the game's items and an item without a right click of its own answer another view of the stack in the hand
            ItemStack now = player.getHeldItem(EnumHand.MAIN_HAND);
            if (now.isEmpty() || now.getItem() == stack.getItem()) takeBack(stack, now);
            result = stack;
        }
        if (same(result, stack) && result.getCount() == size && result.getMaxItemUseDuration() <= 0 && result.mcc$rawDamage() == meta) {
            // nothing happened to the stack: 1.8 left the slot alone, so what the item itself put there stays
            if (held != stack && same(player.getHeldItem(EnumHand.MAIN_HAND), stack)) player.setHeldItem(EnumHand.MAIN_HAND, held);
            return false;
        }
        if (manager.isCreative() && result != ItemStack.EMPTY) {   // before the slot is set: it does not keep a stack of none
            result.setCount(size);
            if (result.isItemStackDamageable()) result.setItemDamage(meta);
        }
        player.setHeldItem(EnumHand.MAIN_HAND, result.isEmpty() ? ItemStack.EMPTY : result);
        if (result.isEmpty()) ForgeEventFactory.onPlayerDestroyItem(player, result, EnumHand.MAIN_HAND);
        if (!player.isHandActive()) ((EntityPlayerMP) player).sendContainerToPlayer(EntityPlayer.mcc$get$inventoryContainer(player));
        return true;
    }

    /** The same stack: the object, or two legacy views of one modern stack. */
    private static boolean same(ItemStack a, ItemStack b) {
        return a == b || a.mcc$backing() != null && a.mcc$backing() == b.mcc$backing();
    }

    // ------------------------------------------------------------------ packets

    /** {@code packet.getType()}: 0 chat, 1 system, 2 above the hotbar. */
    public static byte chatType(SPacketChat packet) {
        return packet.getType() == null ? 0 : packet.getType().getId();
    }

    /** 1.8 answered the packet's field, 0 for a packet that does not move or turn. */
    public static double packetX(CPacketPlayer packet) {
        return packet.getX(0.0D);
    }

    public static double packetY(CPacketPlayer packet) {
        return packet.getY(0.0D);
    }

    public static double packetZ(CPacketPlayer packet) {
        return packet.getZ(0.0D);
    }

    public static float packetYaw(CPacketPlayer packet) {
        return packet.getYaw(0.0F);
    }

    public static float packetPitch(CPacketPlayer packet) {
        return packet.getPitch(0.0F);
    }

    /** {@code packet.getPlacedBlockDirection()}: 255 was the click into the air, a packet of its own since 1.9. */
    public static int placedDirection(CPacketPlayerTryUseItemOnBlock packet) {
        return packet.getDirection() == null ? 255 : packet.getDirection().getIndex();
    }

    public static BlockPos noPos() {
        return null;
    }

    public static boolean no() {
        return false;
    }

    /** The equipment packet's slot: 0 held, 1 feet to 4 head. */
    public static EntityEquipmentSlot equipmentSlot(int slot) {
        return (EntityEquipmentSlot) Redirects189.slotOfIndex(slot);
    }

    /** A step of a relative move packet: 1/32 of a block to 1/4096. */
    public static long relative(byte step) {
        return step * 128L;
    }

    // ------------------------------------------------------------------ maps, chests, chunks

    /** 1.8 stored the icon's number; the types keep it as theirs. A number no type has shows the type it wraps around to. */
    public static MapDecoration.Type mapIcon(byte icon) {
        return MapDecoration.Type.byIcon(icon);
    }

    public static MapDecoration.Type iconOf(MapDecoration icon) {
        return icon.getType();
    }

    public static byte iconX(MapDecoration icon) {
        return icon.getX();
    }

    public static byte iconY(MapDecoration icon) {
        return icon.getY();
    }

    public static byte iconRotation(MapDecoration icon) {
        return icon.getRotation();
    }

    /** 1.8's chests were 0, trapped ones 1. Any other number was a mod's own way to keep its chest apart; the enum has no third type. */
    public static BlockChest.Type chestType(int type) {
        return type == 1 ? BlockChest.Type.TRAP : BlockChest.Type.BASIC;
    }

    public static int chestTypeNumber(TileEntityChest chest) {
        return chest.getChestType() == BlockChest.Type.TRAP ? 1 : 0;
    }

    /** {@code chunk.getBlock(pos)}. */
    public static Block blockAt(Chunk chunk, BlockPos pos) {
        return chunk.getBlockState(pos).getBlock();
    }

    /** {@code provider.id2ChunkMap}: the loaded chunks by {@code ChunkCoordIntPair.chunkXZ2Int}, a live view; adding and removing is the game's. */
    public static LongHashMap loadedChunkMap(ChunkProviderServer provider) {
        return new LongHashMap() {
            @Override
            public int getNumHashElements() {
                return provider.getLoadedChunkCount();
            }

            @Override
            public Object getValueByKey(long key) {
                return provider.getLoadedChunk((int) key, (int) (key >>> 32));
            }

            @Override
            public boolean containsItem(long key) {
                return getValueByKey(key) != null;
            }

            @Override
            public void add(long key, Object value) {
            }

            @Override
            public Object remove(long key) {
                return getValueByKey(key);
            }
        };
    }

    // ------------------------------------------------------------------ registries and events

    /** {@code Potion.getPotionLocations()}. */
    public static Set<ResourceLocation> potionLocations() {
        return Potion.REGISTRY.getKeys();
    }

    /** {@code delegate.name()} answered a String. */
    public static String delegateName(IRegistryDelegate<?> delegate) {
        ResourceLocation name = delegate.name();
        return name == null ? null : name.toString();
    }

    /** {@code GameRegistry.generateWorld} with 1.8's generator type. Without a world it failed (a mod counts on it to have the generators sorted first). */
    public static void generateWorld(int chunkX, int chunkZ, World world, IChunkProvider generator, IChunkProvider provider) {
        if (world == null) throw new NullPointerException("world");
        GameRegistry.generateWorld(chunkX, chunkZ, world, Worldgen189.generator(generator), provider);
    }

    /** {@code registry.getObject(name)} of 1.8's registry, whose objects could be of any class. */
    public static Object registryObject(FMLControlledNamespacedRegistry<?> registry, ResourceLocation name) {
        return registry.getObject((Object) name);
    }

    /** {@code event.block} of PlayerEvent.HarvestCheck. */
    public static Block harvestedBlock(PlayerEvent.HarvestCheck event) {
        return event.getTargetBlock() == null ? null : event.getTargetBlock().getBlock();
    }

    /** {@code event.component}: always a translation in 1.8; another component a handler set since is shown through one. */
    public static TextComponentTranslation chatComponent(ServerChatEvent event) {
        var component = event.getComponent();
        return component == null || component instanceof TextComponentTranslation ? (TextComponentTranslation) component : new TextComponentTranslation("%s", component);
    }

    public static void setChatComponent(ServerChatEvent event, TextComponentTranslation component) {
        event.setComponent(component);
    }

    // ---- item transforms (1.8's vectors are javax.vecmath; 1.9 made them LWJGL's)

    public static javax.vecmath.Vector3f rotation189(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f transform) {
        var v = transform.rotation;
        return new javax.vecmath.Vector3f(v.x, v.y, v.z);
    }

    public static javax.vecmath.Vector3f translation189(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f transform) {
        var v = transform.translation;
        return new javax.vecmath.Vector3f(v.x, v.y, v.z);
    }

    public static javax.vecmath.Vector3f scale189(legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f transform) {
        var v = transform.scale;
        return new javax.vecmath.Vector3f(v.x, v.y, v.z);
    }
}
