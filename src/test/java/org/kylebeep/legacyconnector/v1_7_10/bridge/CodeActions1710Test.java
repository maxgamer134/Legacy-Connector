package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemTossEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerPickupXpEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.BlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mod does with a player in its code posts Forge 1.7.10's events as the player's own action does: each once, and a canceled one is undone. */
class CodeActions1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    /** Sets {@code blocks} blocks above each other, wears by one, writes its tag and uses one item up. */
    public static class Placer extends Item {
        int blocks = 1;
        boolean answer = true;

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
            for (int i = 0; i < blocks; i++) world.setBlock(x, y + 1 + i, z, Blocks.stone, 0, 2 | 16);
            if (stack.getTagCompound() != null) stack.getTagCompound().setInteger("used", 1);
            ItemStack.mcc$set$stackSize(stack, ItemStack.mcc$get$stackSize(stack) - 1);
            return answer;
        }
    }

    public static class Listener {
        final List<Object> seen = new ArrayList<>();
        final List<Integer> sizes = new ArrayList<>();
        ItemStack used;
        boolean cancel;

        private void saw(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event e) {
            seen.add(e);
            if (used != null) sizes.add(ItemStack.mcc$get$stackSize(used));
            if (cancel) e.setCanceled(true);
        }

        @SubscribeEvent public void place(BlockEvent.PlaceEvent e) { saw(e); }
        @SubscribeEvent public void toss(ItemTossEvent e) { saw(e); }
        @SubscribeEvent public void pickup(EntityItemPickupEvent e) { saw(e); }
        @SubscribeEvent public void orb(PlayerPickupXpEvent e) { saw(e); }
    }

    private final Listener listener = new Listener();
    private GameEvents events;
    private BlocksLevel level;
    private World world;
    private Player modern;
    private EntityPlayer player;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void listen() throws Exception {
        level = BlocksLevel.of(Map.of(AT, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState())).withServer().withWorldData().writable();
        world = World.mcc$wrap(level);
        modern = AServerPlayer.source(level);
        player = (EntityPlayer) EntityBridge.wrap(modern);
        events = new GameEvents().through(bus -> {
            EventBridge1710.register(bus);
            ForgeEvents1710.register(bus);
        }, net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent.class, net.neoforged.neoforge.event.entity.item.ItemTossEvent.class,
                ItemEntityPickupEvent.Pre.class, ItemEntityPickupEvent.Post.class, PlayerXpEvent.PickupXp.class);
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach
    void stop() throws Exception {
        MinecraftForge.EVENT_BUS.unregister(listener);
        events.close();
    }

    private boolean stoneAt(int above) {
        return level.getBlockState(AT.above(above)).is(net.minecraft.world.level.block.Blocks.STONE);
    }

    private ItemStack stick(int count) {
        var stack = new ItemStack(Items.stick, count);
        var tag = new NBTTagCompound();
        tag.setInteger("used", 0);
        stack.setTagCompound(tag);
        listener.used = stack;
        return stack;
    }

    private boolean place(Placer item, ItemStack stack) {
        return ItemUse1710.onBlock(stack, item, player, world, AT.getX(), AT.getY(), AT.getZ(), 1, 0.5F, 1.0F, 0.5F);
    }

    // ------------------------------------------------------------------ placing

    /** The way mods come: the stack's own method. The game's stone, whose shell is a legacy ItemBlock. */
    @Test
    void theStacksOwnUsePostsOnePlaceEvent() {
        var stack = new ItemStack(Blocks.stone, 3);
        assertTrue(stack.tryPlaceItemIntoWorld(player, world, AT.getX(), AT.getY(), AT.getZ(), 1, 0.5F, 1.0F, 0.5F));
        assertEquals(1, listener.seen.size());
        assertTrue(stoneAt(1));
        assertEquals(2, ItemStack.mcc$get$stackSize(stack));
        assertFalse(level.captureBlockSnapshots);
        assertTrue(level.capturedBlockSnapshots.isEmpty());
        assertTrue(ForgeHooks.onPlaceItemIntoWorld(stack, player, world, AT.getX(), AT.getY() + 1, AT.getZ(), 1, 0.5F, 1.0F, 0.5F));
        assertEquals(2, listener.seen.size(), "Forge's hook is the same");
        listener.cancel = true;
        assertFalse(stack.tryPlaceItemIntoWorld(player, world, AT.getX(), AT.getY() + 2, AT.getZ(), 1, 0.5F, 1.0F, 0.5F));
        assertFalse(stoneAt(3));
        assertEquals(1, ItemStack.mcc$get$stackSize(stack), "nothing is used up");
    }

    @Test
    void theEventSeesTheStackAsItWas() {
        var stack = stick(1);
        assertTrue(place(new Placer(), stack));
        assertEquals(List.of(1), listener.sizes);
        assertEquals(0, ItemStack.mcc$get$stackSize(stack));
        var e = (BlockEvent.PlaceEvent) listener.seen.get(0);
        assertEquals(AT.getY() + 1, e.y);
        assertSame(Blocks.stone, e.block);
        assertSame(Blocks.dirt, e.placedAgainst);
        assertSame(player, e.player);
    }

    @Test
    void aCanceledPlacementIsUndone() {
        listener.cancel = true;
        var item = new Placer();
        item.blocks = 2;
        var stack = stick(4);
        assertFalse(place(item, stack));
        assertEquals(1, listener.seen.size(), "one event for both blocks");
        assertTrue(listener.seen.get(0) instanceof BlockEvent.MultiPlaceEvent);
        assertFalse(stoneAt(1));
        assertFalse(stoneAt(2));
        assertEquals(4, ItemStack.mcc$get$stackSize(stack));
        assertEquals(0, stack.getTagCompound().getInteger("used"));
        assertFalse(level.restoringBlockSnapshots);
        listener.cancel = false;
        assertTrue(place(item, stack), "and the next one works");
        assertEquals(3, ItemStack.mcc$get$stackSize(stack));
        assertEquals(1, stack.getTagCompound().getInteger("used"));
    }

    @Test
    void aUseThatPlacedNothingPostsNothing() {
        var item = new Placer();
        item.blocks = 0;
        assertTrue(place(item, stick(2)));
        item.blocks = 1;
        item.answer = false;
        assertFalse(place(item, stick(2)));
        assertEquals(0, listener.seen.size());
        assertTrue(level.capturedBlockSnapshots.isEmpty());
    }

    // ------------------------------------------------------------------ throwing

    private long lying() {
        return level.entities.stream().filter(ItemEntity.class::isInstance).count();
    }

    @Test
    void aThrownStackPostsOneTossEvent() {
        assertNotNull(player.dropPlayerItemWithRandomChoice(new ItemStack(Items.bone, 3), false));
        assertEquals(1, listener.seen.size());
        assertEquals(1, lying());
        assertNotNull(ForgeHooks.onPlayerTossEvent(player, new ItemStack(Items.bone, 3), true));
        assertEquals(2, listener.seen.size());
        assertEquals(2, lying());
        listener.cancel = true;
        assertNull(player.dropPlayerItemWithRandomChoice(new ItemStack(Items.bone, 3), false));
        assertEquals(3, listener.seen.size());
        assertEquals(2, lying());
        assertNull(player.dropPlayerItemWithRandomChoice(null, false));
        assertEquals(3, listener.seen.size());
    }

    /** {@code func_146097_a} is what Forge's hook itself calls: it has no event. */
    @Test
    void theInnerDropHasNoEvent() {
        player.func_146097_a(new ItemStack(Items.bone, 1), false, false);
        assertEquals(0, listener.seen.size());
    }

    /** 1.7.10 and older added one to "items dropped" in the bare drop itself, so a cancelled toss counted as well. */
    @Test
    void everyDropCountsOnce() {
        var drops = net.minecraft.stats.Stats.DROP;
        player.func_146097_a(new ItemStack(Items.bone, 3), true, false);
        assertEquals(1, AServerPlayer.counted(modern, drops));
        player.dropPlayerItemWithRandomChoice(new ItemStack(Items.bone, 3), false);
        assertEquals(2, AServerPlayer.counted(modern, drops));
        listener.cancel = true;
        player.dropPlayerItemWithRandomChoice(new ItemStack(Items.bone, 3), false);
        assertEquals(3, AServerPlayer.counted(modern, drops));
        player.func_146097_a(null, false, false);
        player.dropPlayerItemWithRandomChoice(null, false);
        assertEquals(3, AServerPlayer.counted(modern, drops), "nothing was dropped");
    }

    /** 1.2.5 and older had no toss event: a listener of a newer mod cannot take what such a mod drops. */
    @Test
    void theDropsOfVersionsBeforeTheEventHaveNone() {
        listener.cancel = true;
        player.mcc125$dropItem(new ItemStack(Items.bone, 1));
        player.mcc125$dropItem(new ItemStack(Items.bone, 1), true);
        assertNull(player.mcc125$dropHeld(), "an empty hand");
        modern.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 5));
        assertNotNull(player.mcc125$dropHeld());
        assertEquals(4, modern.getInventory().getItem(0).getCount());
        assertEquals(0, listener.seen.size());
        assertNull(player.mcc125$dropItem(), "1.3.2 has the event");
        assertEquals(1, listener.seen.size());
    }

    @Test
    void theHeldStackIsThrown() {
        assertNull(player.dropOneItem(false), "an empty hand");
        modern.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 5));
        assertNotNull(player.dropOneItem(false));
        assertEquals(1, listener.seen.size());
        assertEquals(4, modern.getInventory().getItem(0).getCount());
        listener.cancel = true;
        assertNull(player.dropOneItem(true));
        assertEquals(2, listener.seen.size());
        assertTrue(modern.getInventory().getItem(0).isEmpty(), "1.7.10: gone, unless the listener kept it");
    }

    /** An item may refuse to be thrown; it is asked before it leaves the hand. */
    @Test
    void anItemThatRefusesStays() throws Exception {
        // the game's items cannot be made any more: one with all a bone has
        var kept = Allocated.of(Kept.class);
        for (var f : net.minecraft.world.item.Item.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) Allocated.copy(net.minecraft.world.item.Items.BONE, kept, f);
        }
        modern.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(kept, 2));
        assertNull(player.dropOneItem(true));
        assertEquals(1, kept.asked);
        assertEquals(2, modern.getInventory().getItem(0).getCount());
        assertEquals(0, listener.seen.size());
    }

    private static final class Kept extends net.minecraft.world.item.Item {
        int asked;

        private Kept() {
            super(new Properties());
        }

        @Override
        public boolean onDroppedByPlayer(net.minecraft.world.item.ItemStack stack, Player by) {
            asked++;
            return false;
        }
    }

    // ------------------------------------------------------------------ picking up

    @Test
    void aMagnetPicksAnItemUp() {
        var item = new ItemEntity(level, 0, 70, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE, 3));
        var view = (EntityItem) EntityBridge.wrap(item);
        item.setPickUpDelay(10);
        view.onCollideWithPlayer(player);
        assertEquals(0, modern.getInventory().countItem(net.minecraft.world.item.Items.BONE), "not while it waits");
        item.setNoPickUpDelay();
        listener.seen.clear();
        listener.cancel = true;
        view.onCollideWithPlayer(player);
        assertEquals(1, listener.seen.size());
        assertFalse(item.isRemoved());
        listener.cancel = false;
        view.onCollideWithPlayer(player);
        assertEquals(2, listener.seen.size());
        assertEquals(3, modern.getInventory().countItem(net.minecraft.world.item.Items.BONE));
        assertTrue(item.isRemoved());
        view.onCollideWithPlayer(player);
        assertEquals(2, listener.seen.size(), "it is gone");
        assertEquals(3, modern.getInventory().countItem(net.minecraft.world.item.Items.BONE));
    }

    @Test
    void aMagnetPicksAnOrbUp() throws Exception {
        listener.cancel = true; // what follows the event asks the enchantments, which no unit test loads
        var orb = new net.minecraft.world.entity.ExperienceOrb(level, 0, 70, 0, 7);
        var server = AServerPlayer.of(level, net.minecraft.world.level.GameType.SURVIVAL);
        ((EntityXPOrb) EntityBridge.wrap(orb)).onCollideWithPlayer((EntityPlayer) EntityBridge.wrap(server));
        assertEquals(1, listener.seen.size());
    }
}
