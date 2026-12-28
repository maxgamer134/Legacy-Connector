package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player renderers a mod gets from {@code getSkinMap()} before the game has built any. Up to 1.16 the renderers lived from the start of the game
 * and mods added their layers in a setup event ({@code getSkinMap().get("default").addLayer(...)}); 1.21.1 builds them in the first resource reload,
 * after mod loading, and again on every reload. Until then each skin model gets a stand-in {@link PlayerRenderer} that only keeps the layers added
 * to it; every {@link EntityRenderersEvent.AddLayers} hands them to the real renderer of that model, and the stand-in answers its layers' model and
 * texture questions with the real renderer's.
 */
public final class PendingSkinRenderersClient {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final Map<PlayerSkin.Model, Pending> PENDING = new LinkedHashMap<>();

    private PendingSkinRenderersClient() {}

    /** A player renderer made without its constructor: it holds the layers mods add and the real renderer of its model once there is one. */
    public static final class Pending extends PlayerRenderer {
        private volatile PlayerRenderer real;

        private Pending() {
            super(null, false);   // never runs: instances are allocated without a constructor
        }

        @Override
        public PlayerModel<AbstractClientPlayer> getModel() {
            PlayerRenderer r = real;
            return r != null ? r.getModel() : null;
        }

        @Override
        public Identifier getTextureLocation(AbstractClientPlayer player) {
            PlayerRenderer r = real;
            return r != null ? r.getTextureLocation(player) : player.getSkin().body().texturePath();
        }

        /**
         * Only records the layer. Mods' mixins into the game's {@code addLayer} read fields they add to the renderer, which the constructor that never ran
         * here would have set; they see the layer when {@link PendingSkinRenderersClient#addLayers} gives it to the real renderer.
         */
        @Override
        public boolean addLayer(RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> layer) {
            return layers.add(layer);
        }

        List<RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>> recorded() {
            return layers;
        }
    }

    /** The stand-ins keyed by "default" and "slim", as {@code getSkinMap()} answers while the game has no player renderers yet. */
    public static synchronized Map<String, EntityRenderer<? extends Player>> skinMap() {
        Map<String, EntityRenderer<? extends Player>> out = new LinkedHashMap<>();
        for (PlayerSkin.Model model : PlayerSkin.Model.values()) {
            Pending p = PENDING.computeIfAbsent(model, m -> make());
            if (p != null) out.put(model == PlayerSkin.Model.SLIM ? "slim" : "default", p);
        }
        return out;
    }

    private static Pending make() {
        try {
            Pending p = legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks.newInstance(Pending.class);
            Field layers = LivingEntityRenderer.class.getDeclaredField("layers");
            legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks.setField(layers, p, new ArrayList<>());
            return p;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not make a stand-in player renderer: {}", e.toString());
            return null;
        }
    }

    /** {@link EntityRenderersEvent.AddLayers}: the layers added to the stand-ins go on the player renderers just built. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void addLayers(EntityRenderersEvent.AddLayers event) {
        for (Map.Entry<PlayerSkin.Model, Pending> e : PENDING.entrySet()) {
            Pending p = e.getValue();
            if (p.recorded().isEmpty()) continue;
            EntityRenderer<? extends Player> skin = event.getSkin(e.getKey());
            if (!(skin instanceof PlayerRenderer real)) continue;
            p.real = real;
            for (RenderLayer layer : p.recorded()) ((LivingEntityRenderer) real).addLayer(layer);
        }
    }
}
