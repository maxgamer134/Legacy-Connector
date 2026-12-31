package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.mixin.EntityRendererShadowAccess;

/** Values that 1.20.1 hooks read and answer in another form than 1.21.1's code holds them ({@code W} rows of {@code mixin-targets.tsv}). */
public final class HookValues1201 {
    private HookValues1201() {}

    /** {@code AdvancementRewards.loot}: the names of the loot tables. */
    public static ResourceLocation[] rewardIds(List<ResourceKey<LootTable>> loot) {
        return loot.stream().map(ResourceKey::location).toArray(ResourceLocation[]::new);
    }

    /** The loot tables a hook left; the game's own list when it left all of them. */
    public static List<ResourceKey<LootTable>> rewardKeys(ResourceLocation[] ids, List<ResourceKey<LootTable>> loot) {
        List<ResourceKey<LootTable>> keys = new ArrayList<>(ids.length);
        for (ResourceLocation id : ids) keys.add(ResourceKey.create(Registries.LOOT_TABLE, id));
        return keys.equals(loot) ? loot : keys;
    }

    /** {@code EntityRenderer.shadowRadius} as {@code EntityRenderDispatcher.render} read it. */
    public static float shadow(float answer, EntityRenderer<?> renderer, Entity entity) {
        EntityRendererShadowAccess access = (EntityRendererShadowAccess) renderer;
        return shadow(answer, access.legacyconnector$shadowField(), () -> access.legacyconnector$shadowOf(entity));
    }

    /** A hook that answers the renderer's own radius changed nothing: the entity's scaled one stays. */
    static float shadow(float answer, float own, Supplier<Float> scaled) {
        return answer == own ? scaled.get() : answer;
    }
}
