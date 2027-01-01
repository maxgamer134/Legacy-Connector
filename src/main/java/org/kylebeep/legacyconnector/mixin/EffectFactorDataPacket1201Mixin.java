package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffectInstance;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FactorData1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFactorData;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's packet of an effect ended with its fade data ({@link FactorData1201}). It is written behind 1.21.1's packet, marked by a bit of the flags the game
 * leaves alone, only with mods of those versions in the game (a client needs the same ones) and only to a client with NeoForge.
 */
@Mixin(ClientboundUpdateMobEffectPacket.class)
public abstract class EffectFactorDataPacket1201Mixin implements FactorData1201.Packet {
    @Shadow @Final private byte flags;

    @Unique private Optional<LegacyFactorData> legacyconnector$data;

    @Inject(method = "<init>(ILnet/minecraft/world/effect/MobEffectInstance;Z)V", at = @At("RETURN"))
    private void legacyconnector$take(int entity, MobEffectInstance effect, boolean blend, CallbackInfo ci) {
        if (Forge1201Runtime.active()) legacyconnector$data = FactorData1201.snapshot(effect);
    }

    @Inject(method = "<init>(Lnet/minecraft/network/RegistryFriendlyByteBuf;)V", at = @At("RETURN"))
    private void legacyconnector$receive(RegistryFriendlyByteBuf buf, CallbackInfo ci) {
        if ((flags & FactorData1201.TOLD) != 0) legacyconnector$data = FactorData1201.receive(buf);
    }

    @ModifyExpressionValue(method = "write", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/network/protocol/game/ClientboundUpdateMobEffectPacket;flags:B"))
    private byte legacyconnector$mark(byte flags, @Local(argsOnly = true) RegistryFriendlyByteBuf buf) {
        return (byte) (legacyconnector$tells(buf) ? flags | FactorData1201.TOLD : flags & ~FactorData1201.TOLD);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void legacyconnector$send(RegistryFriendlyByteBuf buf, CallbackInfo ci) {
        if (legacyconnector$tells(buf)) FactorData1201.send(buf, legacyconnector$data);
    }

    @Unique
    private boolean legacyconnector$tells(RegistryFriendlyByteBuf buf) {
        return legacyconnector$data != null && buf.getConnectionType().isNeoForge();
    }

    @Override
    public Optional<LegacyFactorData> legacyconnector$sentFactorData() {
        return legacyconnector$data;
    }
}
