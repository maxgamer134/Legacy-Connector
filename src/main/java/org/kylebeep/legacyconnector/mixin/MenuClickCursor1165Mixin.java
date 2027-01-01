package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165;
import org.spongepowered.asm.mixin.Mixin;

/** An old mod's click on a menu that is not the open one works with the player's cursor ({@link Misc1165#clicked}). */
@Mixin(AbstractContainerMenu.class)
public abstract class MenuClickCursor1165Mixin {
    @WrapMethod(method = "clicked")
    private void legacyconnector$cursorOfThePlayer(int slot, int button, ClickType type, Player player, Operation<Void> original) {
        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
        if (player == null || player.containerMenu == self) original.call(slot, button, type, player);
        else Misc1165.clicked(self, player, () -> original.call(slot, button, type, player));
    }
}
