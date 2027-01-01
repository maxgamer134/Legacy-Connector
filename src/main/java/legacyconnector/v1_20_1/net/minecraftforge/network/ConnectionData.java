package legacyconnector.v1_20_1.net.minecraftforge.network;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Forge 1.20.1's {@code ConnectionData}: what the other end of a connection announced during the login handshake (its mods with versions and its
 * channels). NeoForge 1.21.1 keeps no such list; the layer's {@link ConnectionExchange} sends it in the configuration phase.
 */
public class ConnectionData {
    private final ImmutableMap<String, Pair<String, String>> modData;
    private final ImmutableMap<ResourceLocation, String> channels;

    public ConnectionData(Map<String, Pair<String, String>> modData, Map<ResourceLocation, String> channels) {
        this.modData = ImmutableMap.copyOf(modData);
        this.channels = ImmutableMap.copyOf(channels);
    }

    public ImmutableList<String> getModList() {
        return modData.keySet().asList();
    }

    /** Mod id to (display name, version). */
    public ImmutableMap<String, Pair<String, String>> getModData() {
        return modData;
    }

    public ImmutableMap<ResourceLocation, String> getChannels() {
        return channels;
    }
}
