package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.function.Supplier;

/**
 * On a layer interface that stands for a library's 1.20.1 capability type: who makes its {@link Capability}, bound to the keys the library's 1.21.1
 * build registers. {@link CapabilityManager} asks it when a mod first names the type, whichever way it does ({@code CapabilityToken}, a class literal,
 * {@code @CapabilityInject}).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface BoundCapability {
    /** Has a public constructor without arguments; must not ask {@link CapabilityManager} for a capability itself. */
    Class<? extends Supplier<? extends Capability<?>>> value();
}
