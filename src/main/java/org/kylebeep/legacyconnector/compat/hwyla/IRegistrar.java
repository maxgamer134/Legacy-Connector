package org.kylebeep.legacyconnector.compat.hwyla;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Where a Waila plugin registers what it has ({@link HwylaRegistrar}). */
@SuppressWarnings("rawtypes")
public interface IRegistrar {
    void addConfig(Identifier key, boolean defaultValue);

    void addSyncedConfig(Identifier key, boolean defaultValue);

    void registerStackProvider(IComponentProvider provider, Class block);

    void registerComponentProvider(IComponentProvider provider, TooltipPosition position, Class block);

    void registerBlockDataProvider(IServerDataProvider<BlockEntity> provider, Class block);

    void registerOverrideEntityProvider(IEntityComponentProvider provider, Class entity);

    void registerEntityStackProvider(IEntityComponentProvider provider, Class entity);

    void registerComponentProvider(IEntityComponentProvider provider, TooltipPosition position, Class entity);

    void registerEntityDataProvider(IServerDataProvider<Entity> provider, Class entity);

    void registerDecorator(IBlockDecorator decorator, Class block);

    void registerTooltipRenderer(Identifier id, ITooltipRenderer renderer);
}
