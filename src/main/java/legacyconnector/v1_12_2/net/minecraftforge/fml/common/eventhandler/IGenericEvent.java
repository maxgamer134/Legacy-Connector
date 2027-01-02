package legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler;

/** An event with a type argument that handlers are filtered by. */
public interface IGenericEvent<T> {
    java.lang.reflect.Type getGenericType();
}
