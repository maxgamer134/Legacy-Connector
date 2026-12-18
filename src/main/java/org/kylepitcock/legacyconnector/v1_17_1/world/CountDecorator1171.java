package org.kylepitcock.legacyconnector.v1_17_1.world;

/**
 * 1.16/1.17's {@code CountDecorator} ({@code CountPlacement}) made by a mod with its own codec and registered under its own name (1.16 mods did this
 * to get a count without the vanilla limit): it places as the vanilla count ({@link FeatureDecorator1171#COUNT}).
 */
public class CountDecorator1171 extends FeatureDecorator1171<DecoratorConfiguration1171> {
    @SuppressWarnings({"unchecked", "rawtypes"})
    public CountDecorator1171(com.mojang.serialization.Codec codec) {
        super("count", codec);
    }
}
