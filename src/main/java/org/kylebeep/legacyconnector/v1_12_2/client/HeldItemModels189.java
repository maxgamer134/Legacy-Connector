package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/**
 * 1.8's {@code Item.getModel(ItemStack, EntityPlayer, int)}: the renderer asked the item which model to show for the stack in a player's hand (a drawn
 * bow, a blocking sword); 1.9 replaced it by model properties. The item's model is wrapped, and the mod's override chooses when a player is given. The
 * hotbar is drawn with the player too, so the icon there follows as well: in 1.8 it did not.
 */
final class HeldItemModels189 {
    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<>();

    private HeldItemModels189() {}

    static boolean chooses(Class<?> item) {
        return Hosts1122.overrides(item, "getModel", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, EntityPlayer.class, int.class);
    }

    static void wrap(Map<legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models, Map<String, BakedModel> putByName) {
        Map<String, BakedModel> named = new HashMap<>(putByName);
        for (var item : ItemBridge1122.modItems()) {
            if (!chooses(item.getClass())) continue;
            for (var modern : ItemBridge1122.variants(item).values()) {
                if (modern == null) continue;
                var key = legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(modern));
                var base = models.get(key);
                if (base != null && !(base instanceof View)) models.put(key, new View(base, item, named));
            }
        }
    }

    private static final class View extends BakedModelWrapper<BakedModel> {
        private final legacyconnector.v1_12_2.net.minecraft.item.Item item;
        private final Map<String, BakedModel> named;
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                BakedModel chosen = entity instanceof Player ? choose(stack, entity) : null;
                BakedModel shown = chosen != null ? chosen : originalModel;
                return shown.getOverrides().resolve(shown, stack, level, entity, seed);
            }
        };

        View(BakedModel base, legacyconnector.v1_12_2.net.minecraft.item.Item item, Map<String, BakedModel> named) {
            super(base);
            this.item = item;
            this.named = named;
        }

        private BakedModel choose(ItemStack stack, LivingEntity entity) {
            if (ASKING.get() != null) return null; // the chosen model is the item's own again
            ASKING.set(Boolean.TRUE);
            try {
                if (!(EntityBridge1122.wrap(entity) instanceof EntityPlayer player)) return null;
                ModelResourceLocation location = item.getModel(Stacks1122.fromModern(stack), player, entity.getUseItemRemainingTicks());
                if (location == null) return null;
                BakedModel put = named.get(location.toString());
                if (put == null) put = baked(location);
                return put == this || put == originalModel ? null : put;
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("asking an item for its held model", e);
                return null;
            } finally {
                ASKING.remove();
            }
        }

        private static BakedModel baked(ModelResourceLocation location) {
            var manager = Minecraft.getInstance().getModelManager();
            var direct = manager.getModel(new legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation(location.mcc$modern(), location.getVariant()));
            if (direct != null && direct != manager.getMissingModel()) return direct;
            for (var modern : Models1122.modernLocations(location)) {
                var model = manager.getModel(modern);
                if (model != null && model != manager.getMissingModel()) return model;
            }
            return null;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }
}
