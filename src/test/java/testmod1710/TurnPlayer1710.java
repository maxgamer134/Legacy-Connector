package testmod1710;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The server player of a 1.7.10 coremod that overrides {@code onUpdate}. Made without its constructor. */
public final class TurnPlayer1710 extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP {
    public static List<String> log;

    private TurnPlayer1710() {
        super((ServerPlayer) null);
    }

    @Override
    public void onUpdate() {
        log.add("mod onUpdate");
        super.onUpdate();
    }
}
