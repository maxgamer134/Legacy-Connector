package lccheck;

import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.service.IGlobalPropertyService;
import org.spongepowered.asm.service.IMixinServiceBootstrap;
import org.spongepowered.asm.service.IPropertyKey;

/** What Mixin asks for before it takes {@link MixinStandIn}: a bootstrap and a property store. */
public final class Bootstrap {
    public static final class Service implements IMixinServiceBootstrap {
        @Override
        public String getName() {
            return "lccheck";
        }

        @Override
        public String getServiceClassName() {
            return "lccheck.MixinStandIn";
        }

        @Override
        public void bootstrap() {}
    }

    public static final class Properties implements IGlobalPropertyService {
        private record Key(String name) implements IPropertyKey {}

        private final Map<IPropertyKey, Object> values = new HashMap<>();

        @Override
        public IPropertyKey resolveKey(String name) {
            return new Key(name);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getProperty(IPropertyKey key) {
            return (T) values.get(key);
        }

        @Override
        public void setProperty(IPropertyKey key, Object value) {
            values.put(key, value);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getProperty(IPropertyKey key, T def) {
            return (T) values.getOrDefault(key, def);
        }

        @Override
        public String getPropertyString(IPropertyKey key, String def) {
            Object o = values.get(key);
            return o == null ? def : o.toString();
        }
    }
}
