package legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemPropertyFunction;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Picks another model for an item by its properties (a drawn bow, a clock's hand), as in Minecraft 1.21.1 and older. */
public class ItemOverrides {
    public static final ItemOverrides EMPTY = new ItemOverrides();
    public static final float NO_OVERRIDE = Float.NEGATIVE_INFINITY;

    private final BakedOverride[] overrides;
    private final Identifier[] properties;

    protected ItemOverrides() {
        overrides = new BakedOverride[0];
        properties = new Identifier[0];
    }

    public ItemOverrides(ModelBaker baker, UnbakedModel owner, List<ItemOverride> entries) {
        this(baker, owner, entries, baker.getModelTextureGetter());
    }

    public ItemOverrides(ModelBaker baker, UnbakedModel owner, List<ItemOverride> entries, Function<SpriteId, TextureAtlasSprite> sprites) {
        properties = entries.stream().flatMap(ItemOverride::getPredicates).map(ItemOverride.Predicate::getProperty).distinct()
                .toArray(Identifier[]::new);
        List<Identifier> order = List.of(properties);
        List<BakedOverride> baked = new ArrayList<>(entries.size());
        // the last entry of the file is asked first
        for (int i = entries.size() - 1; i >= 0; i--) {
            ItemOverride entry = entries.get(i);
            int[] index = entry.getPredicates().mapToInt(p -> order.indexOf(p.getProperty())).toArray();
            List<ItemOverride.Predicate> wanted = entry.getPredicates().toList();
            float[] value = new float[index.length];
            for (int k = 0; k < value.length; k++) value[k] = wanted.get(k).getValue();
            // an override that names its own model means "the model itself", kept as null
            BakedModel model = Objects.equals(baker.getModel(entry.getModel()), owner) ? null
                    : baker.bake(entry.getModel(), BlockModelRotation.IDENTITY, sprites);
            baked.add(new BakedOverride(index, value, model));
        }
        overrides = baked.toArray(BakedOverride[]::new);
    }

    @Nullable
    public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
        if (overrides.length == 0) return model;
        float[] now = new float[properties.length];
        for (int i = 0; i < now.length; i++) {
            ItemPropertyFunction property = ItemProperties.getProperty(stack, properties[i]);
            now[i] = property == null ? NO_OVERRIDE : property.call(stack, level, entity, seed);
        }
        for (BakedOverride override : overrides) {
            if (override.test(now)) return override.model == null ? model : override.model;
        }
        return model;
    }

    public ImmutableList<BakedOverride> getOverrides() {
        return ImmutableList.copyOf(overrides);
    }

    public static class BakedOverride {
        private final int[] index;
        private final float[] value;
        @Nullable
        final BakedModel model;

        BakedOverride(int[] index, float[] value, @Nullable BakedModel model) {
            this.index = index;
            this.value = value;
            this.model = model;
        }

        boolean test(float[] now) {
            for (int i = 0; i < index.length; i++) {
                if (now[index[i]] < value[i]) return false;
            }
            return true;
        }
    }
}
