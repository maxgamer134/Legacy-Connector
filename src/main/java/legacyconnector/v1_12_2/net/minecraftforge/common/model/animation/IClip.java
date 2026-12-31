package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;

/** Forge 1.12.2 animation clip: how each joint of a model moves over time, and the events it fires. */
public interface IClip {
    IJointClip apply(IJoint joint);

    /** The events fired after {@code lastPollTime} up to {@code time}, the latest first. */
    Iterable<Event> pastEvents(float lastPollTime, float time);
}
