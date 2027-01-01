package legacyconnector.v1_7_10.net.minecraft.server.management;

import com.google.gson.JsonObject;
import java.util.Date;

/** A banned address. */
public class IPBanEntry extends BanEntry<String> {
    public IPBanEntry(String address) {
        this(address, null, null, null, null);
    }

    public IPBanEntry(String address, Date start, String bannedBy, Date end, String reason) {
        super(address, start, bannedBy, end, reason);
    }

    public IPBanEntry(JsonObject json) {
        super(json.has("ip") ? json.get("ip").getAsString() : null, json);
    }

    @Override
    protected void onSerialization(JsonObject json) {
        if (getValue() == null) return;
        json.addProperty("ip", getValue());
        super.onSerialization(json);
    }
}
