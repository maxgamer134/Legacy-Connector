package legacyconnector.v1_20_1.net.minecraftforge.network;

import legacyconnector.v1_20_1.net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Forge 48's (1.20.2) base of its channels, which 1.20.1 did not have. */
public abstract class Channel<MSG> {
    /** Which protocol versions of the other side a channel takes. Not enforced here, as 1.20.1's predicates are not ({@link NetworkRegistry}). */
    @FunctionalInterface
    public interface VersionTest {
        enum Status { VANILLA, MISSING, PRESENT }

        VersionTest ACCEPT_MISSING = (status, version) -> status == Status.MISSING;
        VersionTest ACCEPT_VANILLA = (status, version) -> status == Status.VANILLA;

        boolean accepts(Status status, int version);

        static VersionTest exact(int version) {
            return (status, other) -> status == Status.PRESENT && other == version;
        }

        default VersionTest negate() {
            return (status, version) -> !accepts(status, version);
        }

        default VersionTest and(VersionTest other) {
            return (status, version) -> accepts(status, version) && other.accepts(status, version);
        }

        default VersionTest or(VersionTest other) {
            return (status, version) -> accepts(status, version) || other.accepts(status, version);
        }
    }

    public abstract ResourceLocation getName();

    public abstract int getProtocolVersion();

    public abstract boolean isRemotePresent(Connection connection);

    public abstract FriendlyByteBuf toBuffer(MSG message);

    public abstract void send(MSG message, Connection connection);

    public abstract void send(MSG message, PacketDistributor.PacketTarget target);

    public abstract void reply(MSG message, CustomPayloadEvent.Context context);
}
