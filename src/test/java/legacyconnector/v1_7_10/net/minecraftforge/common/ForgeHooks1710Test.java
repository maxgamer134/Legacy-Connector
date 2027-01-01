package legacyconnector.v1_7_10.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_7_10.net.minecraftforge.event.ServerChatEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.brewing.PotionBrewEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingDeathEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingDropsEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingHealEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingPackSizeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.ZombieEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** What Forge's hooks post and answer, and its container's values, as the universal jar of 1.7.10 had them. */
class ForgeHooks1710Test {
    public static final class Listener {
        Consumer<Event> act = e -> {};
        int brewed;

        @SubscribeEvent public void death(LivingDeathEvent e) {
            act.accept(e);
        }

        @SubscribeEvent public void drops(LivingDropsEvent e) {
            act.accept(e);
        }

        @SubscribeEvent public void chat(ServerChatEvent e) {
            act.accept(e);
        }

        @SubscribeEvent public void pack(LivingPackSizeEvent e) {
            act.accept(e);
        }

        @SubscribeEvent public void aid(ZombieEvent.SummonAidEvent e) {
            act.accept(e);
        }

        @SubscribeEvent public void brew(PotionBrewEvent.Pre e) {
            act.accept(e);
        }

        @SubscribeEvent public void done(PotionBrewEvent.Post e) {
            brewed++;
        }
    }

    private final Listener listener = new Listener();

    @BeforeAll static void boot() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    @BeforeEach void listen() {
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach void leave() {
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of()).withWorldData().withServer();
    }

    @Test void aCancelledDeathOrDropIsReported() {
        var drops = new ArrayList<EntityItem>();
        assertFalse(ForgeHooks.onLivingDeath(null, DamageSource.generic));
        assertFalse(ForgeHooks.onLivingDrops(null, DamageSource.generic, drops, 0, false, 0));
        var seen = new ArrayList<Object>();
        listener.act = e -> {
            if (e instanceof LivingDropsEvent d) seen.add(d.drops);
            e.setCanceled(true);
        };
        assertTrue(ForgeHooks.onLivingDeath(null, DamageSource.generic));
        assertTrue(ForgeHooks.onLivingDrops(null, DamageSource.generic, drops, 0, false, 0));
        assertSame(drops, seen.get(0));
    }

    @Test void aChatLineCanBeStopped() throws Exception {
        var net = Allocated.of(NetHandlerPlayServer.class);
        var line = new ChatComponentTranslation("chat.type.text", "Tester", "hello");
        assertSame(line, ForgeHooks.onServerChatEvent(net, "hello", line));
        listener.act = e -> e.setCanceled(true);
        assertNull(ForgeHooks.onServerChatEvent(net, "hello", line));
    }

    /** A creative player picking a mob gets its item into the hotbar and holds it. */
    @Test void pickingAMobGivesItsItemInCreativeOnly() throws Exception {
        var level = level();
        var target = new EntityPig(new Pig(net.minecraft.world.entity.EntityType.PIG, level)) {
            @Override public ItemStack getPickedResult(MovingObjectPosition hit) {
                return new ItemStack(Items.apple);
            }
        };
        var survivor = new EntityPlayerMP(AServerPlayer.of(level, GameType.SURVIVAL));
        assertFalse(ForgeHooks.onPickBlock(new MovingObjectPosition(target), survivor, null));
        var modern = AServerPlayer.of(level, GameType.CREATIVE);
        modern.getAbilities().instabuild = true;
        var creative = new EntityPlayerMP(modern);
        assertTrue(ForgeHooks.onPickBlock(new MovingObjectPosition(target), creative, null));
        assertSame(Items.apple, creative.inventory.getStackInSlot(0).getItem());
        creative.inventory.setInventorySlotContents(4, creative.inventory.getStackInSlot(0));
        creative.inventory.setInventorySlotContents(0, null);
        assertTrue(ForgeHooks.onPickBlock(new MovingObjectPosition(target), creative, null));
        assertEquals(4, InventoryPlayer.mcc$get$currentItem(creative.inventory));
    }

    @Test void theContainersOwnValues() {
        assertEquals(64, ForgeModContainer.clumpingThreshold);
        assertEquals(0.1D, ForgeModContainer.zombieSummonBaseChance);
        assertNotNull(ForgeModContainer.getConfig());
        assertSame(ForgeModContainer.getConfig(), ForgeModContainer.getConfig());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test void aCategoryRemembersItsEntryClass() {
        var config = new Configuration();
        assertSame(config, config.setCategoryConfigEntryClass("Stuff", (Class) String.class));
        assertSame((Object) String.class, (Object) config.getCategory("stuff").getConfigEntryClass());
    }

    @Test void theZombiesCallForHelpCarriesItsPlaceAndChance() {
        var posted = ForgeEventFactory.fireZombieSummonAid(null, null, 1, 2, 3, null, 0.25D);
        assertEquals(1, posted.x);
        assertEquals(2, posted.y);
        assertEquals(3, posted.z);
        assertEquals(0.25D, posted.summonChance);
        listener.act = e -> e.setResult(Event.Result.DENY);
        assertEquals(Event.Result.DENY, ForgeEventFactory.fireZombieSummonAid(null, null, 1, 2, 3, null, 0.25D).getResult());
    }

    @Test void aPackIsAsLargeAsTheMobSaysUnlessAHandlerAllowsAnother() throws Exception {
        var mob = new EntityPig(new Pig(net.minecraft.world.entity.EntityType.PIG, level())) {
            @Override public int getMaxSpawnedInChunk() {
                return 6;
            }
        };
        listener.act = e -> ((LivingPackSizeEvent) e).maxPackSize = 9;
        assertEquals(6, ForgeEventFactory.getMaxSpawnPackSize(mob));
        listener.act = e -> {
            ((LivingPackSizeEvent) e).maxPackSize = 9;
            e.setResult(Event.Result.ALLOW);
        };
        assertEquals(9, ForgeEventFactory.getMaxSpawnPackSize(mob));
    }

    private static ItemStack[] stacks(Item... items) {
        var out = new ItemStack[4];
        for (int i = 0; i < items.length; i++) out[i] = new ItemStack(items[i]);
        return out;
    }

    /** Handlers saw copies: only a cancelled event's stacks reached the stand. */
    @Test void aBrewThatGoesOnKeepsTheStandsStacks() {
        var stacks = stacks(Items.apple);
        listener.act = e -> ((PotionBrewEvent) e).setItem(0, new ItemStack(Items.stick));
        assertFalse(ForgeEventFactory.onPotionAttemptBreaw(stacks));
        assertSame(Items.apple, stacks[0].getItem());
        assertEquals(0, listener.brewed);
    }

    /** A cancelled brew took the event's stacks, and counted as done when some place held what it had held. */
    @Test void aCancelledBrewTakesTheHandlersStacks() {
        var stacks = stacks(Items.apple);
        listener.act = e -> {
            ((PotionBrewEvent) e).setItem(0, new ItemStack(Items.stick));
            e.setCanceled(true);
        };
        assertTrue(ForgeEventFactory.onPotionAttemptBreaw(stacks));
        assertSame(Items.stick, stacks[0].getItem());
        assertEquals(1, listener.brewed, "the empty places are unchanged");
    }

    @Test void aCancelledBrewThatChangedEveryPlaceIsNotReportedDone() {
        var stacks = stacks(Items.apple, Items.apple, Items.apple, Items.apple);
        listener.act = e -> {
            for (int i = 0; i < 4; i++) ((PotionBrewEvent) e).setItem(i, new ItemStack(Items.stick));
            e.setCanceled(true);
        };
        assertTrue(ForgeEventFactory.onPotionAttemptBreaw(stacks));
        assertSame(Items.stick, stacks[3].getItem());
        assertEquals(0, listener.brewed);
    }

    @Test void aFinishedBrewIsAnnounced() {
        ForgeEventFactory.onPotionBrewed(stacks(Items.apple));
        assertEquals(1, listener.brewed);
    }

    @Test void healingAndLandingEventsCarryTheirNumbers() {
        assertEquals(2.5F, new LivingHealEvent(null, 2.5F).amount);
        assertEquals(7.5F, new PlayerFlyableFallEvent(null, 7.5F).distance);
    }
}
