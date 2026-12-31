package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;

/**
 * A forward stage's stand-in for a Forge event that the layer posts itself ({@code RenderFogEvent1165}): Forge's {@code Event} declared
 * {@code setResult}, {@code getResult}, {@code hasResult} and {@code getPhase}; NeoForge's has none of them. A mod's call of one on the stand-in
 * links to these, which keep the result where the {@code @event.} call rules of Forge's events keep it ({@link ForgeApi1201#eventSetResult}), so the
 * layer reads one value whichever way the mod set it. Cancellation stays with {@code ICancellableEvent}, as for NeoForge's events.
 */
@legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult
public abstract class LegacyForgeEvent extends Event {
    public void setResult(Event$Result result) {
        ForgeApi1201.eventSetResult(this, result);
    }

    public Event$Result getResult() {
        return ForgeApi1201.eventGetResult(this);
    }

    /** Forge's {@code @HasResult}: true by default, as {@link ForgeApi1201#eventHasResult} answers; an event without one overrides this. */
    public boolean hasResult() {
        return ForgeApi1201.eventHasResult(this);
    }

    public EventPriority getPhase() {
        return ForgeApi1201.eventGetPhase(this);
    }
}
