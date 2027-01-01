package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.EventHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** SlotCrafting and SlotFurnaceOutput gave their events the very stack the player takes: what a mod writes on it is on the item. */
class MadeItems1122Test {
    public static final class Writes {
        ItemStack last;

        @SubscribeEvent
        public void crafted(PlayerEvent.ItemCraftedEvent event) {
            write(event.crafting, "crafted");
        }

        @SubscribeEvent
        public void smelted(PlayerEvent.ItemSmeltedEvent event) {
            write(event.smelting, "smelted");
        }

        private void write(ItemStack stack, String word) {
            last = stack;
            var tag = new NBTTagCompound();
            tag.setString("word", word);
            stack.setTagCompound(tag);
            stack.setCount(stack.getCount() + 1);
        }
    }

    private final Writes mod = new Writes();
    private GameEvents events;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void listen() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.register(mod);
        events = new GameEvents().through(EventBridge1122::registerMade, net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent.class,
                net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.class);
    }

    @AfterEach
    void done() throws ReflectiveOperationException {
        events.close();
        MinecraftForge.EVENT_BUS.unregister(mod);
    }

    private static String word(net.minecraft.world.item.ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("word");
    }

    @Test
    void inTheGamesOwnWindows() throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 2);
        EventHooks.firePlayerCraftingEvent(player, sword, new net.minecraft.world.SimpleContainer(9));
        assertEquals("crafted", word(sword));
        assertEquals(3, sword.getCount());
        var ingot = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 5);
        EventHooks.firePlayerSmeltedEvent(player, ingot);
        assertEquals("smelted", word(ingot));
        assertEquals(6, ingot.getCount());
    }

    /** The result slot of a mod's own container hands over an old stack: the old listener gets it, and a listener of this game writes on it as well. */
    @Test
    void inAModsOwnWindow() throws ReflectiveOperationException {
        var player = (EntityPlayer) EntityBridge1122.wrap(AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData()));
        var stack = new ItemStack(Items.IRON_INGOT, 2);
        EventHooks.firePlayerSmeltedEvent(player.mcc$player(), Stacks1122.shared(stack));
        assertSame(stack, mod.last);
        assertEquals("smelted", stack.getTagCompound().getString("word"));
        assertEquals(3, stack.getCount());
        var modern = Stacks1122.shared(stack);
        assertSame(modern, Stacks1122.shared(stack));
        modern.set(DataComponents.CUSTOM_DATA, CustomData.of(new net.minecraft.nbt.CompoundTag() {{ putString("word", "modern"); }}));
        assertEquals("modern", stack.getTagCompound().getString("word"));
        assertSame(net.minecraft.world.item.ItemStack.EMPTY, Stacks1122.shared(ItemStack.EMPTY));
    }
}
