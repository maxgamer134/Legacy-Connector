package org.kylebeep.legacyconnector.mixin;

import java.util.UUID;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whose dragon a fight is about ({@code compat/backport/BackportEntities}: a dragon of a saved world joins the fight). */
@Mixin(EnderDragonFight.class)
public interface EndDragonFightAccessor {
    @Accessor("dragonKilled")
    boolean legacyconnector$dragonKilled();

    @Accessor("dragonKilled")
    void legacyconnector$dragonKilled(boolean killed);

    @Accessor("dragonUUID")
    void legacyconnector$dragonUUID(UUID dragon);
}
