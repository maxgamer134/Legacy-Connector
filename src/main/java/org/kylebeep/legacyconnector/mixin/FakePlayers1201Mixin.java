package org.kylebeep.legacyconnector.mixin;

import com.mojang.authlib.GameProfile;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FakePlayers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An old mod's fake player sits down and opens menus as a player does ({@link FakePlayers1201}); NeoForge's own refusals stay for all others. */
@Mixin(FakePlayer.class)
public abstract class FakePlayers1201Mixin extends ServerPlayer implements FakePlayers1201.Seated {
    @Unique
    private boolean legacyconnector$ofOldMod;
    @Unique
    private boolean legacyconnector$opensMenus;

    private FakePlayers1201Mixin(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation information) {
        super(server, level, profile, information);
    }

    @Override
    public void legacyconnector$ofOldMod(boolean menus) {
        this.legacyconnector$ofOldMod = true;
        if (menus) this.legacyconnector$opensMenus = true;
    }

    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$sit(Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (this.legacyconnector$ofOldMod || FakePlayers1201.oldClass(this.getClass())) cir.setReturnValue(super.startRiding(vehicle, force));
    }

    @Inject(method = "openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$open(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> data, CallbackInfoReturnable<OptionalInt> cir) {
        if (!this.legacyconnector$opensMenus && !FakePlayers1201.oldClass(this.getClass())) return;
        cir.setReturnValue(super.openMenu(provider, data));
        FakePlayers1201.closeAfterTick(this);
    }

    @Inject(method = "openHorseInventory(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;Lnet/minecraft/world/Container;)V", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$openHorse(AbstractHorse horse, Container container, CallbackInfo ci) {
        if (!this.legacyconnector$opensMenus && !FakePlayers1201.oldClass(this.getClass())) return;
        ci.cancel();
        super.openHorseInventory(horse, container);
        FakePlayers1201.closeAfterTick(this);
    }
}
