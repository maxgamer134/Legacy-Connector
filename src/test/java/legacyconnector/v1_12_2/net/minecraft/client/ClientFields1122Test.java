package legacyconnector.v1_12_2.net.minecraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager;
import legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** Fields and getters of 1.12.2's Minecraft that need no window. */
class ClientFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    /** 1.12: fills the map only while it is empty, then hands out that same map. */
    @Test
    void aFilledProfilePropertyMapIsHandedOutAsItIs() throws Exception {
        Minecraft mc = Allocated.of(Minecraft.class);
        PropertyMap map = new PropertyMap();
        map.put("textures", new Property("textures", "skin"));
        Allocated.set(mc, Minecraft.class, "profileProperties", map);
        assertSame(map, mc.getProfileProperties());
        assertEquals(1, mc.getProfileProperties().size());
    }

    /** 1.12: fillProfileProperties(session's profile, false), then putAll into the field, which is what is handed out. */
    @Test
    void anEmptyProfilePropertyMapIsFilledFromTheSessionService() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var asked = new java.util.ArrayList<Object>();
            var id = java.util.UUID.fromString("00000000-0000-0000-0000-000000000022");
            Object service = java.lang.reflect.Proxy.newProxyInstance(com.mojang.authlib.minecraft.MinecraftSessionService.class.getClassLoader(),
                    new Class<?>[] {com.mojang.authlib.minecraft.MinecraftSessionService.class}, (proxy, method, args) -> {
                        if (!method.getName().equals("fetchProfile")) return null;
                        asked.add(args[0]);
                        asked.add(args[1]);
                        var profile = new com.mojang.authlib.GameProfile(id, "tester");
                        profile.getProperties().put("textures", new Property("textures", "fetched"));
                        return new com.mojang.authlib.yggdrasil.ProfileResult(profile);
                    });
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "minecraftSessionService", service);
            Minecraft mc = Allocated.of(Minecraft.class);
            PropertyMap map = new PropertyMap();
            Allocated.set(mc, Minecraft.class, "profileProperties", map);
            Allocated.set(mc, Minecraft.class, "session",
                    new legacyconnector.v1_12_2.net.minecraft.util.Session("tester", id.toString(), "", "legacy"));

            assertSame(map, mc.getProfileProperties());
            assertEquals("fetched", map.get("textures").iterator().next().value());
            assertEquals(java.util.List.of(id, false), asked);
        }
    }

    /** 1.12: a plain read of the manager made at startup. */
    @Test
    void theSearchTreeManagerIsOneObject() throws Exception {
        Minecraft mc = Allocated.of(Minecraft.class);
        SearchTreeManager trees = new SearchTreeManager();
        Allocated.set(mc, Minecraft.class, "searchTreeManager", trees);
        Allocated.set(mc, Minecraft.class, "mcc$searchTreesFilled", true);
        assertSame(trees, mc.getSearchTreeManager());
    }

    /** 1.12: a plain read of the client's one tutorial. */
    @Test
    void theTutorialIsTheClientsOne() throws Exception {
        var field = Tutorial.class.getDeclaredField("instance");
        field.setAccessible(true);
        Object before = field.get(null);
        Tutorial one = Allocated.of(Tutorial.class);
        field.set(null, one);
        try {
            assertSame(one, Allocated.of(Minecraft.class).getTutorial());
        } finally {
            field.set(null, before);
        }
    }

    /** 1.12: leftClickCounter counts the ticks before the next click is taken. */
    @Test
    void leftClickCounterIsTheGamesMissTime() throws Exception {
        try (RunningGame game = new RunningGame()) {
            var field = net.minecraft.client.Minecraft.class.getDeclaredField("missTime");
            field.setAccessible(true);
            field.setInt(game.minecraft, 7);
            assertEquals(7, Minecraft.mcc$get$leftClickCounter(null));
            Minecraft.mcc$set$leftClickCounter(null, 10000);
            assertEquals(10000, field.getInt(game.minecraft));
        }
    }

    @Test
    void theModelManagerFieldIsTheOneModelManager() {
        assertNotNull(Minecraft.mcc$get$modelManager(null));
        assertSame(ModelManager.mcc$instance(), Minecraft.mcc$get$modelManager(null));
    }

    /** 1.12: renderViewEntity is a plain field; a write changes the camera's entity and nothing else. */
    @Test
    void theRenderViewEntityFieldReadsAndWritesTheCamerasEntity() throws Exception {
        try (RunningGame game = new RunningGame()) {
            EntityItem item = Allocated.of(EntityItem.class);
            net.minecraft.world.entity.Entity modern = Allocated.standingFor(item, BlockPos.ZERO);
            item.mcc$entity = modern;
            Minecraft.mcc$set$renderViewEntity(null, item);
            assertSame(modern, game.minecraft.getCameraEntity());
            assertSame(item, Minecraft.mcc$get$renderViewEntity(Allocated.of(Minecraft.class)));
            Minecraft.mcc$set$renderViewEntity(null, null);
            assertNull(game.minecraft.getCameraEntity());
        }
    }

    /**
     * 1.12: toastGui is a plain field, so what a mod writes there is what it reads, and toasts for the game go to it. Writing null is the
     * layer's own choice, not 1.12's: there the field then read null (and the next frame failed on it, so no mod leaves it so). The game's
     * stack here is the modern toast manager behind {@code mcc$INSTANCE}, so null puts that one back instead.
     */
    @Test
    void aModsToastStackIsReadBack() throws Exception {
        Minecraft mc = Allocated.of(Minecraft.class);
        GuiToast own = new GuiToast(null);
        var toast = (legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast.class},
                (proxy, method, args) -> method.getName().equals("equals") ? proxy == args[0] : null);
        try {
            Minecraft.mcc$set$toastGui(mc, own);
            assertSame(own, Minecraft.mcc$get$toastGui(mc));
            GuiToast.mcc$INSTANCE.add(toast);
            assertSame(toast, own.toastsQueue.peek());
        } finally {
            Minecraft.mcc$set$toastGui(mc, null);
        }
        assertSame(GuiToast.mcc$INSTANCE, Minecraft.mcc$get$toastGui(mc));
    }
}
