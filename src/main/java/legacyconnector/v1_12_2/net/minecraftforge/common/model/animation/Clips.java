package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Ordering;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import org.apache.commons.lang3.tuple.Pair;

/** Forge 1.12.2: the clips an animation file puts together from the clips of model files. */
public final class Clips {
    private Clips() {}

    public enum IdentityClip implements IClip {
        INSTANCE;

        @Override
        public IJointClip apply(IJoint joint) {
            return JointClips.IdentityJointClip.INSTANCE;
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float time) {
            return ImmutableSet.of();
        }

        public String getName() {
            return "identity";
        }
    }

    /** A clip found when it is first asked: another of the file, or one of a model whose files may not be readable yet. */
    public static final class ClipReference implements IClip {
        private final String clipName;
        private final Function<String, IClip> clipResolver;
        private IClip clip;

        public ClipReference(String clipName, Function<String, IClip> clipResolver) {
            this.clipName = clipName;
            this.clipResolver = clipResolver;
        }

        private IClip clip() {
            if (clip == null) {
                clip = clipResolver.apply(clipName);
                if (clip == null) throw new IllegalArgumentException("Couldn't resolve clip " + clipName);
            }
            return clip;
        }

        @Override
        public IJointClip apply(IJoint joint) {
            return clip().apply(joint);
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float time) {
            return clip().pastEvents(lastPollTime, time);
        }

        public String getName() {
            return clipName;
        }
    }

    /** A clip asked with another time. */
    public static final class TimeClip implements IClip {
        private final IClip childClip;
        private final ITimeValue time;

        public TimeClip(IClip childClip, ITimeValue time) {
            this.childClip = childClip;
            this.time = time;
        }

        @Override
        public IJointClip apply(IJoint joint) {
            IJointClip child = childClip.apply(joint);
            return t -> child.apply(time.apply(t));
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float now) {
            return childClip.pastEvents(time.apply(lastPollTime), time.apply(now));
        }
    }

    /** From one clip to another by a progress of 0 to 1. */
    public static final class SlerpClip implements IClip {
        private final IClip from, to;
        private final ITimeValue input, progress;

        public SlerpClip(IClip from, IClip to, ITimeValue input, ITimeValue progress) {
            this.from = from;
            this.to = to;
            this.input = input;
            this.progress = progress;
        }

        @Override
        public IJointClip apply(IJoint joint) {
            IJointClip a = from.apply(joint), b = to.apply(joint);
            return t -> {
                float at = input.apply(t);
                return a.apply(at).slerp(b.apply(at), Math.max(0.0F, Math.min(1.0F, progress.apply(t))));
            };
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float now) {
            float last = input.apply(lastPollTime), at = input.apply(now);
            return merged(from.pastEvents(last, at), to.pastEvents(last, at));
        }
    }

    /** A clip that also fires an event when a value stops being negative. */
    public static final class TriggerClip implements IClip {
        private final IClip clip;
        private final ITimeValue parameter;
        private final String event;

        public TriggerClip(IClip clip, ITimeValue parameter, String event) {
            this.clip = clip;
            this.parameter = parameter;
            this.event = event;
        }

        @Override
        public IJointClip apply(IJoint joint) {
            return clip.apply(joint);
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float now) {
            Iterable<Event> own = clip.pastEvents(lastPollTime, now);
            return parameter.apply(lastPollTime) < 0 && parameter.apply(now) >= 0 ? merged(own, ImmutableSet.of(new Event(event, 0))) : own;
        }
    }

    private static Iterable<Event> merged(Iterable<Event> a, Iterable<Event> b) {
        return Iterables.mergeSorted(ImmutableSet.of(a, b), Ordering.<Event>natural());
    }

    /** The clip's state at a time, for the joints of a model, and the events since the last one. */
    public static Pair<IModelState, Iterable<Event>> apply(IClip clip, float lastPollTime, float time) {
        IModelState state = part -> part.isPresent() && part.get() instanceof IJoint joint ? Optional.of(at(clip, joint, time)) : Optional.empty();
        return Pair.of(state, clip.pastEvents(lastPollTime, time));
    }

    private static TRSRTransformation at(IClip clip, IJoint joint, float time) {
        TRSRTransformation at = clip.apply(joint).apply(time).compose(joint.getInvBindPose());
        for (Optional<? extends IJoint> parent = joint.getParent(); parent.isPresent(); parent = parent.get().getParent()) {
            at = clip.apply(parent.get()).apply(time).compose(at);
        }
        return at;
    }

    /** {@code found} is asked once, when the clip is needed; without a clip nothing moves. */
    static IClip mcc$later(String name, Supplier<Optional<? extends IClip>> found) {
        return new ClipReference(name, n -> {
            IClip clip = found.get().orElse(null);
            if (clip != null) return clip;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Animation").error("Unable to find the animation clip {}", n);
            return IdentityClip.INSTANCE;
        });
    }
}
