package legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;

/** Facade of the 1.7.10 shim's {@code BonemealEvent} for 1.6.4 mods: the block was an id ({@code event.ID}). See {@code Hierarchy.facadeOf}. Never instantiated. */
public final class BonemealEvent {
    private BonemealEvent() {}

    public static int mcc$get$ID(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent self) {
        return Ids.blockId(self.block);
    }

    /** Forge 4 (Minecraft 1.3): the handler grew the block itself; Forge 6 made that the result {@code ALLOW}. */
    public static void setHandeled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent self) {
        self.setResult(Event.Result.ALLOW);
    }

    public static boolean isHandeled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent self) {
        return self.getResult() == Event.Result.ALLOW;
    }
}
