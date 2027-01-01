package legacyconnector.v1_20_1.net.minecraftforge.network;

import net.neoforged.fml.LogicalSide;

/** NeoForge 20.2's interface of the directions a packet travels ({@code Context.getDirection()}); {@link NetworkDirection} is all of them here. */
public interface INetworkDirection<D extends INetworkDirection<D>> {
    /** What gives a direction in NeoForge 20.2's return type: the context implements it, so that both return types exist. */
    interface Source {
        INetworkDirection<?> getDirection();
    }

    D reply();

    LogicalSide getOriginationSide();

    LogicalSide getReceptionSide();
}
