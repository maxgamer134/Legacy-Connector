package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/** A 1.17.1 (or older) mod's own {@code Merchant}: it answered its level, 1.18 asks whether it is on the client ({@code forward/1.17.1/mc-defaults.tsv}). */
public final class Merchants1171 {
    private Merchants1171() {}

    public static boolean isClientSide(Object self) {
        if (self instanceof Entity entity) return entity.level().isClientSide();
        OwnMethods1201.Own own = OwnMethods1201.nearest(self.getClass(), OwnMethods1201::belowTheGame, "getLevel", Level.class);
        if (own != null && OwnMethods1201.invoke(own.handle(), self) instanceof Level level) return level.isClientSide();
        Player trading = ((Merchant) self).getTradingPlayer();
        return trading != null && trading.level().isClientSide();
    }
}
