package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderCow;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderEntity;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** A hook at the end of a renderer's getEntityTexture is asked for the entities that renderer drew, players of both skin models among them. */
class AskedRenderers1122Test {
    private static final String RENDERERS = "net/minecraft/client/renderer/entity/", LOCATION = "Lnet/minecraft/util/ResourceLocation;";
    private static final ResourceLocation OWN = ResourceLocation.parse("test:own");
    private static final List<Object> ASKED = new ArrayList<>();

    public static class Hooks {
        public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation skin(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation own,
                RenderPlayer renderer, AbstractClientPlayer player) {
            ASKED.add(renderer);
            return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("test", "cape_" + player.getSkinType());
        }

        public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation cow(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation own,
                RenderCow renderer, EntityCow cow) {
            ASKED.add(renderer);
            return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("test", "red_cow");
        }
    }

    private RenderPlayer normal, slim;
    private RenderCow cows;
    private Render<?> stand;
    private RenderManager manager;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @BeforeEach
    void renderers() throws Exception {
        ASKED.clear();
        normal = Allocated.of(RenderPlayer.class);
        slim = Allocated.of(RenderPlayer.class);
        cows = Allocated.of(RenderCow.class);
        stand = Allocated.of(RenderEntity.class);
        manager = Allocated.of(RenderManager.class);
        var map = Class.forName(RenderManager.class.getName() + "$RenderMap").getDeclaredConstructor(RenderManager.class);
        map.setAccessible(true);
        Allocated.set(manager, RenderManager.class, "entityRenderMap", map.newInstance(manager));
        Allocated.set(manager, RenderManager.class, "mcc$loaded", new HashSet<>());
        Allocated.set(manager, RenderManager.class, "mcc$placeholder", stand);
        Allocated.set(manager, RenderManager.class, "mcc$vanillaRenderers", new HashMap<>(Map.of(EntityCow.class, cows)));
        Allocated.set(manager, RenderManager.class, "skinMap", new HashMap<>(Map.of("default", normal, "slim", slim)));
        Allocated.set(manager, RenderManager.class, "playerRenderer", normal);
    }

    private static <T extends AbstractClientPlayer> T player(Class<T> view, PlayerSkin.Model model) throws Exception {
        var modern = Allocated.of(RemotePlayer.class);
        var info = Allocated.of(PlayerInfo.class);
        Supplier<PlayerSkin> skin = () -> new PlayerSkin(null, null, null, null, model, true);
        Allocated.set(info, PlayerInfo.class, "skinLookup", skin);
        Allocated.set(modern, net.minecraft.client.player.AbstractClientPlayer.class, "playerInfo", info);
        var legacy = Allocated.of(view);
        Allocated.set(legacy, Entity.class, "mcc$entity", modern);
        return legacy;
    }

    /** The view of a mob of the modern game. */
    private static <T extends Entity> T mob(Class<T> view, Class<? extends net.minecraft.world.entity.Entity> of) throws Exception {
        var legacy = Allocated.of(view);
        Allocated.set(legacy, Entity.class, "mcc$entity", Allocated.of(of));
        return legacy;
    }

    private void hooked(Class<? extends Render<?>> renderer, String hook, String desc, java.util.function.Consumer<java.util.function.Function<Class<?>, CoremodAsked1122.Method>> body)
            throws Exception {
        var method = new CoremodAsked1122.Method("texture", Set.of(RENDERERS + renderer.getSimpleName() + ".func_110775_a(Lnet/minecraft/entity/Entity;)" + LOCATION),
                legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class, Object.class, Render.class, Entity.class);
        var changed = CoremodAsked1122.Method.class.getDeclaredField("changed");
        changed.setAccessible(true);
        HookedPlace.with("1.12.2", (CoremodSites.Site) changed.get(method), Hooks.class, hook, desc, "", () -> body.accept(c -> c == renderer ? method : null));
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends Render<?>> type(Class<?> renderer) {
        return (Class<? extends Render<?>>) renderer;
    }

    private static final String SKIN = "(" + LOCATION + "L" + RENDERERS + "RenderPlayer;Lnet/minecraft/client/entity/AbstractClientPlayer;)" + LOCATION;

    @Test
    void aPlayersRendererIsAskedForBothModels() throws Exception {
        var wide = player(EntityOtherPlayerMP.class, PlayerSkin.Model.WIDE);
        var thin = player(EntityOtherPlayerMP.class, PlayerSkin.Model.SLIM);
        var self = player(EntityPlayerSP.class, PlayerSkin.Model.SLIM);
        hooked(type(RenderPlayer.class), "skin", SKIN, hooks -> {
            assertEquals("test:cape_default", CoremodAsked1122.Client.texture(manager, wide, OWN, hooks).toString());
            assertEquals("test:cape_slim", CoremodAsked1122.Client.texture(manager, thin, OWN, hooks).toString());
            assertEquals("test:cape_slim", CoremodAsked1122.Client.texture(manager, self, OWN, hooks).toString());
        });
        assertEquals(3, ASKED.size());
        assertSame(normal, ASKED.get(0));
        assertSame(slim, ASKED.get(1));
        assertSame(slim, ASKED.get(2));
    }

    @Test
    void aMobTheModernGameDrawsIsStillAsked() throws Exception {
        var cow = mob(EntityCow.class, net.minecraft.world.entity.animal.Cow.class);
        String desc = "(" + LOCATION + "L" + RENDERERS + "RenderCow;Lnet/minecraft/entity/passive/EntityCow;)" + LOCATION;
        hooked(type(RenderCow.class), "cow", desc, hooks -> assertEquals("test:red_cow", CoremodAsked1122.Client.texture(manager, cow, OWN, hooks).toString()));
        assertEquals(List.of(cows), ASKED);
    }

    @Test
    void aStandInIsNoRendererOfTheEntity() throws Exception {
        var pig = mob(EntityPig.class, net.minecraft.world.entity.animal.Pig.class);
        Allocated.set(manager, RenderManager.class, "mcc$bipedFallback", stand);
        assertNull(manager.mcc$rendererOf(pig), "no port of its renderer in this manager");
        assertNull(manager.mcc$rendererOf(null));
        assertSame(cows, manager.mcc$rendererOf(mob(EntityCow.class, net.minecraft.world.entity.animal.Cow.class)));
        assertSame(OWN, CoremodAsked1122.Client.texture(manager, pig, OWN, c -> {
            throw new AssertionError("asked for " + c);
        }));
    }
}
