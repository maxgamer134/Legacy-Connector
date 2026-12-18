package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.nbt.ContextNbtProvider;
import net.minecraft.world.level.storage.loot.providers.nbt.NbtProvider;

/**
 * 1.16's {@code CopyNbtFunction.Source} (Mojang name {@code CopyNbtFunction$DataSource}): where the copied NBT comes from. 1.17 replaced it with NBT
 * providers; each constant answers the provider 1.21.1 uses ({@link LevelChunks1165#copyData}).
 */
public enum CopyNbtSource1165 {
    THIS,
    KILLER,
    KILLER_PLAYER,
    BLOCK_ENTITY;

    public NbtProvider provider() {
        return switch (this) {
            case THIS -> ContextNbtProvider.forContextEntity(LootContext.EntityTarget.THIS);
            case KILLER -> ContextNbtProvider.forContextEntity(LootContext.EntityTarget.ATTACKER);
            case KILLER_PLAYER -> ContextNbtProvider.forContextEntity(LootContext.EntityTarget.ATTACKING_PLAYER);
            case BLOCK_ENTITY -> ContextNbtProvider.BLOCK_ENTITY;
        };
    }
}
