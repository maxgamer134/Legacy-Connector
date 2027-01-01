package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks the mod's own {@code boolean check(Map<String, String> mods, Side side)}, asked about the mods of the other side. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NetworkCheckHandler {}
