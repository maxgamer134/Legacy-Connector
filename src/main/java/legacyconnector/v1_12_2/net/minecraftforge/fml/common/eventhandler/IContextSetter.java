package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

/** An event whose listeners run with their own mod as the active one: the {@link EventBus} sets it and names the mod here before each of them. */
public interface IContextSetter {
    default void setModContainer(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod) {
    }
}
