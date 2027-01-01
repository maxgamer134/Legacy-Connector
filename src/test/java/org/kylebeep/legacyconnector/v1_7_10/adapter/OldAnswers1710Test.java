package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTNT;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.OldMods;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import testmod1710.OldAnswers1710;
import testmod1710.Tools1710;

/** When a block of 1.7.10 or older hears of an explosion, a step and a player who breaks it, and what a tool's own answers count for. */
class OldAnswers1710Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockState state(Block legacy) {
        return LegacyBlockAdapter.create(legacy).block().defaultBlockState();
    }

    @Test
    void anExplosionTellsABlockThatOnlyListensForTheDestroying() throws Exception {
        var block = new OldAnswers1710.Listener();
        var state = state(block);
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().writable().withServer();
        var explosion = Allocated.of(Explosion.class);
        Allocated.set(explosion, Explosion.class, "toBlow", new it.unimi.dsi.fastutil.objects.ObjectArrayList<BlockPos>());
        state.getBlock().onBlockExploded(state, level, AT, explosion);
        assertEquals(List.of("destroyed"), block.told);
        assertTrue(level.getBlockState(AT).isAir(), "the block is gone");
    }

    private static boolean hears(Block block) throws Exception {
        var m = LegacyBlockCore.class.getDeclaredMethod("hearsExplosion", Block.class);
        m.setAccessible(true);
        return (boolean) m.invoke(null, block);
    }

    @Test
    void aModsTntLightsInAnExplosionAndAPlainBlockAsksNothing() throws Exception {
        assertTrue(hears(new OldAnswers1710.Bomb()));
        assertTrue(hears(new OldAnswers1710.Listener()));
        assertFalse(hears(new OldAnswers1710.Plain()));
    }

    @Test
    void upTo147EveryExplosionLeftThreeInTen() throws Exception {
        var now = new OldAnswers1710.Plain();
        assertEquals(1.0F, LegacyBlockCore.explosionChance(now, null));
        assertEquals(1.0F, LegacyBlockCore.explosionChance(now, 0.5F));
        assertEquals(0.125F, LegacyBlockCore.explosionChance(now, 8.0F));
        var of152 = (Block) OldMods.make("1.5.2", OldAnswers1710.Plain.class);
        assertEquals(0.125F, LegacyBlockCore.explosionChance(of152, 8.0F));
        var of147 = (Block) OldMods.make("1.4.7", OldAnswers1710.Plain.class);
        assertEquals(1.0F, LegacyBlockCore.explosionChance(of147, null), "not blown up");
        assertEquals(0.3F, LegacyBlockCore.explosionChance(of147, 0.5F));
        assertEquals(0.3F, LegacyBlockCore.explosionChance(of147, 8.0F));
    }

    @Test
    void theBlockIsToldOfAStepOnceItIsMade() throws Exception {
        var block = new OldAnswers1710.Listener();
        var state = state(block);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.moveDist = 0.4F; // it landed here
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of(), block.told, "landing is no step");
        player.moveDist = 1.1F;
        state.getBlock().stepOn(level, AT, state, player);
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of("walked"), block.told, "one step, however often the entity moves in it");
        player.getAbilities().flying = true;
        player.moveDist = 2.1F;
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of("walked"), block.told, "canTriggerWalking() was no");
        player.getAbilities().flying = false;
        state.getBlock().stepOn(level, AT, state, player);
        assertEquals(List.of("walked", "walked"), block.told);
    }

    @Test
    void theBlockIsToldOfItsHarvestRightBeforeItIsRemoved() throws Exception {
        var block = new OldAnswers1710.Listener();
        var state = state(block);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        state.getBlock().playerWillDestroy(level, AT, state, player);
        assertEquals(List.of(), block.told, "the tool comes first (Item.onBlockDestroyed)");
        state.getBlock().onDestroyedByPlayer(state, level, AT, player, true, Fluids.EMPTY.defaultFluidState());
        assertEquals(List.of("harvested", "removed"), block.told);
    }

    @Test
    void aToolsOwnAnswerComesBeforeItsMaterial() {
        var rock = new OldAnswers1710.PickRock();
        var cloth = new Tools1710.Lump(Material.cloth);
        var own = new OldAnswers1710.ClothPick();
        assertFalse(own.canHarvestBlock(rock, null));
        assertTrue(own.canHarvestBlock(cloth, null));
        var other = new Tools1710.Pickaxe(Item.ToolMaterial.EMERALD);
        assertTrue(other.canHarvestBlock(rock, null), "a tool that says nothing itself goes by its material");
    }

    @Test
    void aLiquidBlockOfForgeUpTo152IsALiquid() {
        var pool = new OldAnswers1710.Pool(Material.water, false);
        assertTrue(LegacyBlockCore.ownLiquid(pool));
        assertFalse(LegacyBlockCore.ownLiquid(new Tools1710.Lump(Material.water)));
    }

    /** Silverfish, squid, bats and what else the game says no for walk on no block, whether or not the mod's class says so again. */
    @Test
    void whatTheGameSaysNoForWalksOnNoBlock() throws Exception {
        assertFalse(org.kylebeep.legacyconnector.core.entity.Footsteps.walks(host(OldAnswers1710.Pest.class)));
        assertTrue(org.kylebeep.legacyconnector.core.entity.Footsteps.walks(host(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class)));
    }

    private static net.minecraft.world.entity.Entity host(Class<?> legacy) throws Exception {
        var host = Allocated.of(org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost.class);
        Allocated.set(host, org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost.class, "legacy", Allocated.of(legacy));
        return host;
    }

    /** The stack of an item registered as the layer does it. */
    private static ItemStack registered(Item item) throws Exception {
        var m = ItemBridge.class.getDeclaredMethod("properties", Item.class);
        m.setAccessible(true);
        var registry = OpenItemRegistry.open();
        try {
            return new ItemStack(net.minecraft.core.Holder.direct(new LegacyItemAdapter(item, 0, (net.minecraft.world.item.Item.Properties) m.invoke(null, item))));
        } finally {
            registry.restore();
        }
    }

    private static double damage(ItemStack stack) {
        for (var e : stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers()) {
            if (e.modifier().is(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID)) return e.modifier().amount();
        }
        return 0;
    }

    @Test
    void upTo152AWeaponsNumberWasTheWholeDamage() throws Exception {
        // an iron pickaxe: 2 and the material's 2; an iron sword: 4 and 2. The player's own 1 comes on top of the modifier
        assertEquals(4.0, damage(registered(new OldAnswers1710.Pick())));
        var pick = registered((Item) OldMods.make("1.5.2", OldAnswers1710.Pick.class));
        var sword = registered((Item) OldMods.make("1.4.7", OldAnswers1710.Sword.class));
        assertEquals(3.0, damage(pick));
        assertEquals(5.0, damage(sword));
        // a mob added the whole number to its own
        assertEquals(1.0F, ItemBridge.heldByMobBonus(pick));
        assertEquals(1.0F, ItemBridge.heldByMobBonus(sword));
        assertEquals(0.0F, ItemBridge.heldByMobBonus(registered(new OldAnswers1710.Pick())));
        assertEquals(0.0F, ItemBridge.heldByMobBonus(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD)));
    }

    @Test
    void anItemsAnswerForATargetWasTheWholeDamageToo() throws Exception {
        assertEquals(8.0F, ItemCallbacks.attackDamageBonus((Item) OldMods.make("1.4.7", OldAnswers1710.Bane.class), null, null));
        assertEquals(9.0F, ItemCallbacks.attackDamageBonus(new OldAnswers1710.Bane(), null, null));
    }

    /** A mob that holds one gets the point back that the cooldown costs a player. */
    @Test
    void aSwordOf16AndNewerIsLoweredForThePlayer() throws Exception {
        assertTrue(ItemBridge.loweredSword(registered(new OldAnswers1710.Sword())));
        assertFalse(ItemBridge.loweredSword(registered((Item) OldMods.make("1.4.7", OldAnswers1710.Sword.class))), "that one counts at the hit");
        assertFalse(ItemBridge.loweredSword(registered(new OldAnswers1710.Pick())));
        assertFalse(ItemBridge.loweredSword(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD)));
        assertFalse(ItemBridge.loweredSword(ItemStack.EMPTY));
    }

    public static final class Destroyed {
        final List<Integer> damages = new java.util.ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void on(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent e) {
            damages.add(e.original.getItemDamage());
        }
    }

    /** SlotCrafting.onPickupFromSlot: an ingredient past its maximum is gone, and the mods are told with the worn one. */
    @Test
    void anIngredientThatWearsOutWhileCraftingIsTold() throws Exception {
        var file = new Tools1710.File();
        var fresh = registered(file);
        var worn = fresh.copy();
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(worn).setItemDamage(3);
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()).withServer(), GameType.SURVIVAL);
        var heard = new Destroyed();
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(heard);
        try {
            assertTrue(ItemCallbacks.remainder(file, worn).isEmpty());
            assertEquals(List.of(), heard.damages, "nobody crafts");
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(player);
            assertEquals(1, ItemCallbacks.remainder(file, fresh).getCount());
            assertEquals(List.of(), heard.damages, "it is worn by one");
            assertTrue(ItemCallbacks.remainder(file, worn).isEmpty());
            assertEquals(List.of(4), heard.damages);
        } finally {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(heard);
        }
    }

    /** A bow's last shot: destroyCurrentEquippedItem told of it, and the modern game tells once more when the use ends. */
    @Test
    void aStackUsedUpInUseIsToldOnce() throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.BOW));
        player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        assertTrue(player.isUsingItem());
        var old = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
        assertFalse(old.mcc$toldOfUsedUp());
        old.destroyCurrentEquippedItem();
        assertTrue(player.getMainHandItem().isEmpty());
        assertTrue(old.mcc$toldOfUsedUp());
        assertFalse(old.mcc$toldOfUsedUp(), "the next one is another");
    }
}
