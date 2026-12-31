package legacyconnector.v1_20_1.net.minecraftforge.eventbus.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Forge's mark of an event class whose listeners give a result ({@code Event.hasResult()}); mods put it on events of their own. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Event$HasResult {
}
