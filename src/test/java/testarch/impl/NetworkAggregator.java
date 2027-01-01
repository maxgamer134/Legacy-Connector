package testarch.impl;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import testarch.networking.NetworkManager;

public class NetworkAggregator {
    public static final Map<ResourceLocation, CustomPacketPayload.Type<?>> C2S_TYPE = new HashMap<>(), S2C_TYPE = new HashMap<>();
    public static final Map<ResourceLocation, NetworkManager.NetworkReceiver<?>> C2S_RECEIVER = new HashMap<>(), S2C_RECEIVER = new HashMap<>();
    public static final Map<ResourceLocation, List<?>> TRANSFORMERS = new HashMap<>();
    public static final Set<ResourceLocation> REGISTERED = new HashSet<>();

    /** A game that has just started. */
    public static void clear() {
        for (var table : List.of(C2S_TYPE, S2C_TYPE, C2S_RECEIVER, S2C_RECEIVER, TRANSFORMERS)) table.clear();
        REGISTERED.clear();
    }
}
