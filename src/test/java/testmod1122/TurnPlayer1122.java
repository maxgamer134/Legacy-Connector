package testmod1122;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The server player of a 1.12.2 coremod that overrides {@code onUpdate}. Made without its constructor. */
public final class TurnPlayer1122 extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP {
    public static List<String> log;

    private TurnPlayer1122() {
        super((ServerPlayer) null);
    }

    @Override
    public void onUpdate() {
        log.add("mod onUpdate");
        super.onUpdate();
    }
}
