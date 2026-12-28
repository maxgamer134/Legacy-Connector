package org.kylebeep.legacyconnector.v1_15_2.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoadingStage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Single members of the game and of Forge that later versions dropped. */
public final class SmallMembers1152 {
    private SmallMembers1152() {}

    /** {@code modContainer.getCurrentState()}, told from how far the game is: NeoForge keeps no stage per mod. */
    public static ModLoadingStage currentState(ModContainer mod) {
        if (ServerLifecycleHooks.getCurrentServer() != null) return ModLoadingStage.DONE;
        return BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> items && items.frozen ? ModLoadingStage.COMMON_SETUP : ModLoadingStage.CONSTRUCT;
    }


    /** {@code Component.flattenStyle(text)}: a copy that carries the style itself, without the siblings (the game asked it for each of them). */
    public static Component flattenStyle(Component text) {
        return text.plainCopy().setStyle(text.getStyle());
    }

    /** {@code event.getAttacker()}: the one whose hit the entity is just taking, set before the knock back. */
    public static Entity attacker(LivingKnockBackEvent event) {
        return event.getEntity().getLastHurtByMob();
    }

    /** 1.15's {@code MoveBackToVillage} walked back only after the mob had been idle, today's {@code checkNoActionTime}. */
    public static boolean checkIdle() {
        return true;
    }

    /** {@code SquidEntity.func_223365_b}: squids spawned above y 45 and below the sea level. */
    public static boolean squidSpawns(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return pos.getY() > 45 && pos.getY() < level.getSeaLevel();
    }

    /** The partial tick a 1.15 name plate event did not carry. */
    public static float partialTick() {
        return 1.0F;
    }
}
