package legacyconnector.v1_12_2.net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityEvents1122;

/** The two factory calls the layer answers through the game's own events: a chat line about to be sent and the start of an item use. */
class ForgeEventFactoryModernAnswers1122Test {
    private static boolean wasShutDown;

    private static java.lang.reflect.Field shutdownField() throws ReflectiveOperationException {
        var field = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        field.setAccessible(true);
        return field;
    }

    /** The game bus starts shut down in a unit test and posts nothing. */
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        GameForTests.living();
        wasShutDown = shutdownField().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
    }

    @AfterAll
    static void restore() throws ReflectiveOperationException {
        if (wasShutDown) shutdownField().setBoolean(NeoForge.EVENT_BUS, true);
    }

    /** The changed line, or an empty one when a handler cancels it. */
    @Test
    void anOutgoingChatLineIsWhatTheHandlersLeave() {
        var cancel = new boolean[1];
        Consumer<ClientChatEvent> handler = event -> {
            if (!event.getOriginalMessage().equals("answers-line")) return;
            event.setMessage("answers-changed");
            if (cancel[0]) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(ClientChatEvent.class, handler);
        try {
            assertEquals("answers-changed", ForgeEventFactory.onClientSendMessage("answers-line"));
            cancel[0] = true;
            assertEquals("", ForgeEventFactory.onClientSendMessage("answers-line"));
        } finally {
            NeoForge.EVENT_BUS.unregister(handler);
        }
    }

    /** The duration the handlers set; -1 when one cancels the use. */
    @Test
    void anItemUseRunsAsLongAsTheHandlersSay() throws ReflectiveOperationException {
        var pig = (EntityLivingBase) EntityBridge1122.wrap(EntityType.PIG.create(BlocksLevel.of(Map.of()).withWorldData()));
        var cancel = new boolean[1];
        Consumer<LivingEntityUseItemEvent.Start> handler = event -> {
            event.setDuration(event.getDuration() + 8);
            if (cancel[0]) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, handler);
        try {
            assertEquals(40, ForgeEventFactory.onItemUseStart(pig, ItemStack.EMPTY, 32));
            cancel[0] = true;
            assertEquals(-1, ForgeEventFactory.onItemUseStart(pig, ItemStack.EMPTY, 32));
        } finally {
            NeoForge.EVENT_BUS.unregister(handler);
        }
    }

    public static final class OldHandlers {
        boolean cancel;

        @SubscribeEvent
        public void chat(legacyconnector.v1_12_2.net.minecraftforge.client.event.ClientChatEvent event) {
            event.setMessage(event.getOriginalMessage() + "-heard");
            if (cancel) event.setCanceled(true);
        }

        @SubscribeEvent
        public void use(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
            event.setDuration(event.getDuration() + 5);
            if (cancel) event.setCanceled(true);
        }
    }

    private static java.lang.reflect.Method hidden(Class<?> owner, String name, Class<?> parameter) throws ReflectiveOperationException {
        var method = owner.getDeclaredMethod(name, parameter);
        method.setAccessible(true);
        return method;
    }

    private static Object call(java.lang.reflect.Method method, Object argument) {
        try {
            return method.invoke(null, argument);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** A 1.12 mod's chat handler on MinecraftForge.EVENT_BUS, reached through the layer's listener for the game's event. */
    @Test
    void anOldChatHandlerIsAskedAboutAnOutgoingLine() throws ReflectiveOperationException {
        var forward = hidden(Class.forName("org.kylebeep.legacyconnector.v1_12_2.client.InputEvents1122"), "onChatSent", ClientChatEvent.class);
        Consumer<ClientChatEvent> layer = event -> call(forward, event);
        var old = new OldHandlers();
        NeoForge.EVENT_BUS.addListener(ClientChatEvent.class, layer);
        MinecraftForge.EVENT_BUS.register(old);
        try (RunningGame game = new RunningGame()) { // the layer's listener also looks for the player, for client commands
            assertEquals("line-heard", ForgeEventFactory.onClientSendMessage("line"));
            old.cancel = true;
            assertEquals("", ForgeEventFactory.onClientSendMessage("line"));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(old);
            NeoForge.EVENT_BUS.unregister(layer);
        }
    }

    /** The same for the start of an item use; the layer's listeners are put on a bus of the test's own, so none stays behind. */
    @Test
    void anOldHandlerIsAskedAboutTheStartOfAnItemUse() throws ReflectiveOperationException {
        var pig = (EntityLivingBase) EntityBridge1122.wrap(EntityType.PIG.create(BlocksLevel.of(Map.of()).withWorldData()));
        var bridge = BusBuilder.builder().build();
        call(hidden(EntityEvents1122.class, "registerUse", IEventBus.class), bridge);
        Consumer<LivingEntityUseItemEvent.Start> layer = bridge::post;
        var old = new OldHandlers();
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, layer);
        MinecraftForge.EVENT_BUS.register(old);
        try {
            assertEquals(37, ForgeEventFactory.onItemUseStart(pig, ItemStack.EMPTY, 32));
            old.cancel = true;
            assertEquals(-1, ForgeEventFactory.onItemUseStart(pig, ItemStack.EMPTY, 32));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(old);
            NeoForge.EVENT_BUS.unregister(layer);
        }
    }
}
