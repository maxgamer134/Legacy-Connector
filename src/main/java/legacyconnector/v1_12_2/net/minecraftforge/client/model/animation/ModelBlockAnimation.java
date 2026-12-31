package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import javax.vecmath.AxisAngle4f;
import javax.vecmath.Matrix4f;
import javax.vecmath.Quat4f;
import javax.vecmath.Vector3f;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BlockPart;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IClip;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJointClip;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.JointClips;

/**
 * Forge's armature of a vanilla json model ({@code armatures/...json}): which model elements each joint moves, with their weights,
 * and the clips that move the joints. A model without an armature file has the empty one. A clip moves nothing by itself: a model is baked with a
 * state, and one that answers for its joints (a mod's, made from the clips) moves the elements.
 */
public class ModelBlockAnimation {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Animation");
    public static final ModelBlockAnimation defaultModelBlockAnimation = new ModelBlockAnimation(ImmutableMap.of(), ImmutableMap.of());

    private final ImmutableMap<String, ImmutableMap<String, float[]>> joints;
    private final ImmutableMap<String, MBClip> clips;
    private volatile ImmutableMultimap<Integer, MBJointWeight> byElement;

    public ModelBlockAnimation(ImmutableMap<String, ImmutableMap<String, float[]>> joints, ImmutableMap<String, MBClip> clips) {
        this.joints = joints;
        this.clips = clips;
    }

    public ImmutableMap<String, ? extends IClip> getClips() {
        return clips;
    }

    /** The joints by name: model element index to weights. */
    public ImmutableMap<String, ImmutableMap<String, float[]>> mcc$joints() {
        return joints;
    }

    /** The joints that move a model element. */
    public ImmutableCollection<MBJointWeight> getJoint(int element) {
        var index = byElement;
        if (index == null) {
            ImmutableMultimap.Builder<Integer, MBJointWeight> builder = ImmutableMultimap.builder();
            for (Map.Entry<String, ImmutableMap<String, float[]>> joint : joints.entrySet()) {
                ImmutableMap.Builder<Integer, float[]> weights = ImmutableMap.builder();
                for (Map.Entry<String, float[]> e : joint.getValue().entrySet()) weights.put(Integer.parseInt(e.getKey()), e.getValue());
                MBJointWeight weight = new MBJointWeight(joint.getKey(), weights.build());
                for (Integer i : weight.getWeights().keySet()) builder.put(i, weight);
            }
            byElement = index = builder.build();
        }
        return index.get(element);
    }

    /** Where the state puts a model element: the mean of its joints by weight, of those the state moves. Null when it moves none. */
    public TRSRTransformation getPartTransform(IModelState state, BlockPart part, int element) {
        Matrix4f sum = new Matrix4f();
        float weight = 0.0F;
        for (MBJointWeight info : getJoint(element)) {
            TRSRTransformation moved = state.apply(Optional.of(new MBJoint(info.getName()))).orElse(null);
            if (moved == null || moved.isIdentity()) continue;
            float w = info.getWeights().get(element)[0];
            Matrix4f m = moved.getMatrix();
            m.mul(w);
            sum.add(m);
            weight += w;
        }
        if (!(weight > 1.0E-5)) return null;
        sum.mul(1.0F / weight);
        return new TRSRTransformation(sum);
    }

    /** Reads the armature file; a missing or broken one gives {@link #defaultModelBlockAnimation}. */
    public static ModelBlockAnimation loadVanillaAnimation(IResourceManager manager, ResourceLocation armatureLocation) {
        if (manager == null || armatureLocation == null) return defaultModelBlockAnimation;
        try {
            IResource resource;
            try {
                resource = manager.getResource(armatureLocation);
            } catch (java.io.FileNotFoundException e) {
                return defaultModelBlockAnimation;
            }
            try (var reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                return mcc$read(reader);
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOGGER.error("Exception loading vanilla model animation {}, skipping", armatureLocation, e);
            return defaultModelBlockAnimation;
        }
    }

    public static ModelBlockAnimation mcc$read(java.io.Reader reader) {
        JsonElement json = JsonParser.parseReader(reader);
        if (!json.isJsonObject()) return defaultModelBlockAnimation;
        JsonObject obj = json.getAsJsonObject();
        ImmutableMap.Builder<String, ImmutableMap<String, float[]>> joints = ImmutableMap.builder();
        for (var joint : entries(obj, "joints")) {
            ImmutableMap.Builder<String, float[]> weights = ImmutableMap.builder();
            for (var e : joint.getValue().getAsJsonObject().entrySet()) weights.put(e.getKey(), floats(e.getValue()));
            joints.put(joint.getKey(), weights.build());
        }
        ImmutableMap.Builder<String, MBClip> clips = ImmutableMap.builder();
        for (var clip : entries(obj, "clips")) {
            try {
                clips.put(clip.getKey(), clip(clip.getValue().getAsJsonObject()));
            } catch (RuntimeException e) { // that clip alone: Forge read the file and failed when it was asked for
                LOGGER.error("Clip {} of a model animation cannot be read, skipping it", clip.getKey(), e);
            }
        }
        return new ModelBlockAnimation(joints.build(), clips.build());
    }

    private static MBClip clip(JsonObject c) {
        ImmutableMap.Builder<String, ImmutableList<MBVariableClip>> moves = ImmutableMap.builder();
        for (var joint : entries(c, "joint_clips")) {
            ImmutableList.Builder<MBVariableClip> variables = ImmutableList.builder();
            for (JsonElement v : joint.getValue().getAsJsonArray()) {
                JsonObject variable = v.getAsJsonObject();
                variables.add(new MBVariableClip(Parameter.Variable.of(variable.get("variable").getAsString()), Parameter.Type.UNIFORM,
                        "nearest".equals(variable.get("interpolation").getAsString()) ? Parameter.Interpolation.NEAREST : Parameter.Interpolation.LINEAR,
                        floats(variable.get("samples"))));
            }
            moves.put(joint.getKey(), variables.build());
        }
        ImmutableMap.Builder<String, String> events = ImmutableMap.builder();
        for (var e : entries(c, "events")) events.put(e.getKey(), e.getValue().getAsString());
        return new MBClip(c.has("loop") && c.get("loop").getAsBoolean(), moves.build(), events.build());
    }

    private static java.util.Set<Map.Entry<String, JsonElement>> entries(JsonObject of, String name) {
        return of.has(name) ? of.getAsJsonObject(name).entrySet() : java.util.Set.of();
    }

    private static float[] floats(JsonElement json) {
        var array = json.getAsJsonArray();
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsFloat();
        return out;
    }

    /** A clip of the file. */
    public static class MBClip implements IClip {
        private final boolean loop;
        private final ImmutableMap<String, ImmutableList<MBVariableClip>> moves;
        private final ImmutableMap<String, String> rawEvents;
        private volatile ImmutableMap<String, MBJointClip> joints;
        private volatile BlockClipEvents events;

        public MBClip(boolean loop, ImmutableMap<String, ImmutableList<MBVariableClip>> clips, ImmutableMap<String, String> events) {
            this.loop = loop;
            this.moves = clips;
            this.rawEvents = events;
        }

        @Override
        public IJointClip apply(IJoint joint) {
            var all = joints;
            if (all == null) {
                ImmutableMap.Builder<String, MBJointClip> builder = ImmutableMap.builder();
                for (var e : moves.entrySet()) builder.put(e.getKey(), new MBJointClip(loop, e.getValue()));
                joints = all = builder.build();
            }
            IJointClip clip = joint instanceof MBJoint named ? all.get(named.getName()) : null;
            return clip != null ? clip : JointClips.IdentityJointClip.INSTANCE;
        }

        @Override
        public Iterable<Event> pastEvents(float lastPollTime, float time) {
            if (events == null) events = new BlockClipEvents(loop, rawEvents);
            return events.past(lastPollTime, time);
        }
    }

    /** How a clip moves one joint: each variable of its place, turn and size by its own samples. */
    public static class MBJointClip implements IJointClip {
        private final boolean loop;
        private final ImmutableList<MBVariableClip> variables;

        public MBJointClip(boolean loop, ImmutableList<MBVariableClip> variables) {
            this.loop = loop;
            this.variables = variables;
            var had = EnumSet.noneOf(Parameter.Variable.class);
            for (MBVariableClip v : variables) if (!had.add(v.variable)) throw new IllegalArgumentException("duplicate variable: " + v.variable);
        }

        @Override
        public TRSRTransformation apply(float time) {
            time = (float) (time - Math.floor(time));
            Vector3f translation = new Vector3f(), scale = new Vector3f(1.0F, 1.0F, 1.0F), origin = new Vector3f();
            AxisAngle4f rotation = new AxisAngle4f(0.0F, 0.0F, 0.0F, 0.0F);
            for (MBVariableClip v : variables) {
                float value = v.at(time, loop);
                switch (v.variable) {
                    case X -> translation.x = value;
                    case Y -> translation.y = value;
                    case Z -> translation.z = value;
                    case XROT -> rotation.x = value;
                    case YROT -> rotation.y = value;
                    case ZROT -> rotation.z = value;
                    case ANGLE -> rotation.angle = (float) Math.toRadians(value);
                    case SCALE -> scale.x = scale.y = scale.z = value;
                    case XS -> scale.x = value;
                    case YS -> scale.y = value;
                    case ZS -> scale.z = value;
                    case XORIGIN -> origin.x = value - 0.5F;
                    case YORIGIN -> origin.y = value - 0.5F;
                    case ZORIGIN -> origin.z = value - 0.5F;
                }
            }
            Quat4f turn = new Quat4f();
            turn.set(rotation);
            Vector3f back = new Vector3f(origin);
            back.negate();
            return TRSRTransformation.blockCenterToCorner(new TRSRTransformation(origin, null, null, null)
                    .compose(new TRSRTransformation(translation, turn, scale, null)).compose(new TRSRTransformation(back, null, null, null)));
        }
    }

    public static class MBJoint implements IJoint {
        private final String name;

        public MBJoint(String name) {
            this.name = name;
        }

        @Override
        public TRSRTransformation getInvBindPose() {
            return TRSRTransformation.identity();
        }

        @Override
        public Optional<? extends IJoint> getParent() {
            return Optional.empty();
        }

        public String getName() {
            return name;
        }
    }

    public static class MBJointWeight {
        private final String name;
        private final ImmutableMap<Integer, float[]> weights;

        public MBJointWeight(String name, ImmutableMap<Integer, float[]> weights) {
            this.name = name;
            this.weights = weights;
        }

        public String getName() {
            return name;
        }

        public ImmutableMap<Integer, float[]> getWeights() {
            return weights;
        }
    }

    public static class MBVariableClip {
        private final Parameter.Variable variable;
        private final Parameter.Interpolation interpolation;
        private final float[] samples;

        public MBVariableClip(Parameter.Variable variable, Parameter.Type type, Parameter.Interpolation interpolation, float[] samples) {
            this.variable = variable;
            this.interpolation = interpolation;
            this.samples = samples;
        }

        private float at(float time, boolean loop) {
            int length = loop ? samples.length : samples.length - 1;
            float scaled = time * length;
            int s1 = (int) Math.round(Math.floor(scaled));
            s1 = s1 < 0 ? 0 : s1 > length - 1 ? length - 1 : s1; // -1 for a single sample that does not loop: the nearest one is then the next, 0
            float progress = scaled - s1;
            int s2 = s1 + 1;
            if (s2 == length && loop) s2 = 0;
            if (interpolation == Parameter.Interpolation.NEAREST) return samples[progress < 0.5F ? s1 : s2];
            if (variable != Parameter.Variable.ANGLE) return samples[s1] * (1.0F - progress) + samples[s2] * progress;
            float diff = ((samples[s2] - samples[s1]) % 360.0F + 540.0F) % 360.0F - 180.0F; // the shorter way round
            return samples[s1] + diff * progress;
        }
    }

    public static class Parameter {
        public enum Interpolation { LINEAR, NEAREST }

        public enum Type { UNIFORM }

        public enum Variable {
            X("offset_x"), Y("offset_y"), Z("offset_z"), XROT("axis_x"), YROT("axis_y"), ZROT("axis_z"), ANGLE("angle"), SCALE("scale"),
            XS("scale_x"), YS("scale_y"), ZS("scale_z"), XORIGIN("origin_x"), YORIGIN("origin_y"), ZORIGIN("origin_z");

            private final String key;

            Variable(String key) {
                this.key = key;
            }

            static Variable of(String key) {
                for (Variable v : values()) if (v.key.equals(key)) return v;
                throw new com.google.gson.JsonParseException("Unknown variable of an animation: " + key);
            }
        }
    }
}
