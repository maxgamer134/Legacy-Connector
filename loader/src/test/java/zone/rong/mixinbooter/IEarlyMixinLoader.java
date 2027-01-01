package zone.rong.mixinbooter;

import java.util.List;

/** The shape of the booter's interface, for the test. */
public interface IEarlyMixinLoader {
    List<String> getMixinConfigs();

    default boolean shouldMixinConfigQueue(String mixinConfig) {
        return true;
    }
}
