package legacyconnector.v1_12_2.net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.ChatType;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.MapWorld1122;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ClientChatReceivedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge's event factory: what it posts and what it answers from the event. */
public class ForgeEventFactoryAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    public static final class Boxes {
        AxisAlignedBB add;

        @SubscribeEvent
        public void on(GetCollisionBoxesEvent event) {
            event.getCollisionBoxesList().add(add);
        }
    }

    public static final class Chat {
        ITextComponent replacement;
        boolean cancel;
        ChatType type;

        @SubscribeEvent
        public void on(ClientChatReceivedEvent event) {
            type = event.getType();
            if (replacement != null) event.setMessage(replacement);
            if (cancel) event.setCanceled(true);
        }
    }

    public static final class Drops {
        boolean cancel;
        PlayerDropsEvent seen;

        @SubscribeEvent
        public void on(PlayerDropsEvent event) {
            seen = event;
            if (cancel) event.setCanceled(true);
        }
    }

    public static final class Portals {
        boolean cancel;
        BlockEvent.PortalSpawnEvent seen;

        @SubscribeEvent
        public void on(BlockEvent.PortalSpawnEvent event) {
            seen = event;
            if (cancel) event.setCanceled(true);
        }
    }

    private static final class Dying extends EntityPlayer {
        List<EntityItem> thrown;

        Dying() {
            super(null, null);
        }

        @Override public ItemStack dropItemAndGetStack(EntityItem item) {
            thrown.add(item);
            return ItemStack.EMPTY;
        }
    }

    /** True when no box is left once the handlers are done. */
    @Test
    void collisionBoxesAreTheHandlersToChange() {
        var box = new AxisAlignedBB(0, 0, 0, 1, 1, 1);
        var list = new ArrayList<AxisAlignedBB>();
        assertTrue(ForgeEventFactory.gatherCollisionBoxes(null, null, box, list));
        var boxes = new Boxes();
        boxes.add = box;
        MinecraftForge.EVENT_BUS.register(boxes);
        try {
            assertFalse(ForgeEventFactory.gatherCollisionBoxes(null, null, box, list));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(boxes);
        }
        assertEquals(List.of(box), list);
    }

    @Test
    void anIncomingChatLineIsWhatTheHandlersLeave() {
        var original = new TextComponentString("hello");
        var chat = new Chat();
        MinecraftForge.EVENT_BUS.register(chat);
        try {
            assertSame(original, ForgeEventFactory.onClientChat(ChatType.SYSTEM, original));
            assertEquals(ChatType.SYSTEM, chat.type);
            chat.replacement = new TextComponentString("changed");
            assertSame(chat.replacement, ForgeEventFactory.onClientChat(ChatType.CHAT, original));
            chat.cancel = true;
            assertNull(ForgeEventFactory.onClientChat(ChatType.CHAT, original));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(chat);
        }
    }

    /** Each captured drop is thrown into the world unless the event is cancelled. */
    @Test
    void thePlayersDropsAreThrownUnlessCancelled() throws Exception {
        var player = new Dying();
        player.thrown = new ArrayList<>();
        var first = Allocated.of(EntityItem.class);
        var second = Allocated.of(EntityItem.class);
        List<EntityItem> captured = List.of(first, second);
        var drops = new Drops();
        MinecraftForge.EVENT_BUS.register(drops);
        try {
            ForgeEventFactory.onPlayerDrops(player, DamageSource.GENERIC, captured, true);
            assertSame(player, drops.seen.getEntityPlayer());
            assertTrue(drops.seen.isRecentlyHit());
            assertEquals(2, player.thrown.size());
            assertSame(first, player.thrown.get(0));
            assertSame(second, player.thrown.get(1));
            drops.cancel = true;
            ForgeEventFactory.onPlayerDrops(player, DamageSource.GENERIC, captured, true);
            assertEquals(2, player.thrown.size());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(drops);
        }
    }

    /** True means a handler cancelled the portal. */
    @Test
    void aPortalIsRefusedWhenAHandlerCancels() throws Exception {
        var world = MapWorld1122.empty();
        var portals = new Portals();
        MinecraftForge.EVENT_BUS.register(portals);
        try {
            assertFalse(ForgeEventFactory.onTrySpawnPortal(world, BlockPos.ORIGIN, null));
            assertSame(world.getBlockState(BlockPos.ORIGIN), portals.seen.getState());
            portals.cancel = true;
            assertTrue(ForgeEventFactory.onTrySpawnPortal(world, BlockPos.ORIGIN, null));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(portals);
        }
    }
}
