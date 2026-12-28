package org.kylebeep.legacyconnector.core;

/**
 * The client's block prediction sequence, for digging packets legacy code sends (no legacy version had sequences). The server sets its
 * acknowledgement to the sequence of each digging packet it handles, not to the highest one: a legacy packet sent with 0 right after a
 * predicted break reset it, the client never saw that break acknowledged and went on ignoring the server's later changes at those blocks
 * (a block put back stayed invisible). Every prediction the client started has sent its own packet before a legacy one, so a legacy
 * packet carries the latest sequence (#311).
 */
public final class ClientPrediction {
    private ClientPrediction() {}

    /** The sequence of the client's latest block prediction; 0 before any, or off the client. */
    public static int sequence() {
        return net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() ? Client.sequence() : 0;
    }

    /**
     * The click that runs now sends no packet, so the server never acknowledges it: what it changed is no prediction. The blocks stay as the mod's client
     * code left them and the server's word on them counts at once, as in 1.7.10, which had no predictions.
     */
    public static void forgetLatest() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) Client.forgetLatest();
    }

    static void forget(net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler predictions, int sequence) {
        predictions.serverVerifiedStates.values().removeIf(state -> state.sequence == sequence);
    }

    private static final class Client {
        static void forgetLatest() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            var predictions = level.getBlockStatePredictionHandler();
            forget(predictions, predictions.currentSequence());
        }

        static int sequence() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? 0 : level.getBlockStatePredictionHandler().currentSequence();
        }
    }
}
