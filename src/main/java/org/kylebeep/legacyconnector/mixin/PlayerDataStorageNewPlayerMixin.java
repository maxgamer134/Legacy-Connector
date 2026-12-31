package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.PlayerFileEvents1201;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge posts LoadFromFile only for a player who has a file; the old Forges posted it for a new one too. Their mods alone are told of him here. */
@Mixin(PlayerDataStorage.class)
public abstract class PlayerDataStorageNewPlayerMixin {
    @ModifyReturnValue(method = "load(Lnet/minecraft/world/entity/player/Player;)Ljava/util/Optional;", at = @At("RETURN"), require = 0)
    private Optional<CompoundTag> legacyconnector$newPlayer(Optional<CompoundTag> data, Player player) {
        if (data.isPresent()) return data;
        var directory = ((PlayerDataStorage) (Object) this).getPlayerDir();
        if (Forge1201Runtime.active()) PlayerFileEvents1201.loadFromFile(player, directory, player.getStringUUID());
        if (LegacyMods.hasFamily("1.12.2")) ForgeEvents1122.loadFromFile(player, directory, player.getStringUUID());
        if (LegacyMods.hasFamily("1.7.10")) EventBridge1710.loadFromFile(player, directory, player.getStringUUID());
        return data;
    }
}
