package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Iterables;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.TimeValues;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import org.apache.commons.lang3.tuple.Pair;

/** Forge 1.12.2's animation of a block or item, from an {@code asms/*.json} file: named clips, and which may follow which. */
public final class AnimationStateMachine implements IAnimationStateMachine {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Animation");
    private static final AnimationStateMachine MISSING = new AnimationStateMachine(ImmutableMap.of(), ImmutableMap.of("missingno", Clips.IdentityClip.INSTANCE),
            ImmutableList.of("missingno"), ImmutableMultimap.<String, String>of(), "missingno").start();

    private final ImmutableMap<String, ITimeValue> parameters;
    private final ImmutableMap<String, IClip> clips;
    private final ImmutableList<String> states;
    private final ImmutableMultimap<String, String> transitions;
    private final String startState;
    private boolean shouldHandleSpecialEvents = true;
    private String currentStateName;
    private IClip currentState;
    private float lastPollTime = Float.NEGATIVE_INFINITY;

    public AnimationStateMachine(ImmutableMap<String, ITimeValue> parameters, ImmutableMap<String, IClip> clips, ImmutableList<String> states,
            ImmutableMap<String, String> transitions, String startState) {
        this(parameters, clips, states, ImmutableMultimap.copyOf(transitions.entrySet()), startState);
    }

    public AnimationStateMachine(ImmutableMap<String, ITimeValue> parameters, ImmutableMap<String, IClip> clips, ImmutableList<String> states,
            ImmutableMultimap<String, String> transitions, String startState) {
        this.parameters = parameters;
        this.clips = clips;
        this.states = states;
        this.transitions = transitions;
        this.startState = startState;
    }

    private AnimationStateMachine start() {
        IClip state = clips.get(startState);
        if (state == null || !states.contains(startState)) throw new IllegalStateException("unknown state: " + startState);
        currentStateName = startState;
        currentState = state;
        return this;
    }

    @Override
    public Pair<IModelState, Iterable<Event>> apply(float time) {
        if (lastPollTime == Float.NEGATIVE_INFINITY) lastPollTime = time;
        Pair<IModelState, Iterable<Event>> now = Clips.apply(currentState, lastPollTime, time);
        lastPollTime = time;
        boolean special = false;
        if (shouldHandleSpecialEvents) {
            for (Event event : ImmutableList.copyOf(now.getRight()).reverse()) {
                if (!event.event().startsWith("!")) continue;
                special = true;
                if (event.event().startsWith("!transition:")) transition(event.event().substring("!transition:".length()));
                else LOGGER.error("Unknown special event \"{}\", ignoring.", event.event());
            }
        }
        return special ? Pair.of(now.getLeft(), Iterables.filter(now.getRight(), event -> !event.event().startsWith("!"))) : now;
    }

    @Override
    public void transition(String newState) {
        IClip next = clips.get(newState);
        if (next == null || !states.contains(newState)) throw new IllegalStateException("unknown state: " + newState);
        if (!transitions.containsEntry(currentStateName, newState)) {
            throw new IllegalArgumentException("no transition from current clip \"" + currentStateName + "\" to the clip \"" + newState + "\" found.");
        }
        currentStateName = newState;
        currentState = next;
    }

    @Override
    public String currentState() {
        return currentStateName;
    }

    /** Forge's own slip: whatever is asked for, they stay handled. */
    @Override
    public void shouldHandleSpecialEvents(boolean value) {
        shouldHandleSpecialEvents = true;
    }

    public static AnimationStateMachine getMissing() {
        return MISSING;
    }

    /** Forge's own way in; a file that cannot be read is logged and answered by a machine that stands still. */
    public static IAnimationStateMachine load(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager, ResourceLocation location,
            ImmutableMap<String, ITimeValue> customParameters) {
        try (var reader = new java.io.InputStreamReader(manager.getResource(location).getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
            return mcc$read(reader, customParameters,
                    (model, clip) -> legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.getModelOrMissing(model).getClip(clip));
        } catch (java.io.IOException | JsonParseException e) {
            LOGGER.error("Exception loading Animation State Machine {}, skipping", location, e);
            return MISSING;
        }
    }

    /** {@code clip} answers a clip of a model file; the file's own parameters come before the mod's of the same name. */
    public static IAnimationStateMachine mcc$read(java.io.Reader reader, ImmutableMap<String, ITimeValue> custom,
            BiFunction<ResourceLocation, String, Optional<? extends IClip>> clip) {
        AnimationStateMachine machine;
        try {
            machine = parse(JsonParser.parseReader(reader).getAsJsonObject(), custom, clip);
        } catch (JsonParseException e) {
            throw e;
        } catch (RuntimeException e) { // a list where an object belongs, and the like
            throw new JsonParseException(e);
        }
        return machine.start();
    }

    private static AnimationStateMachine parse(JsonObject json, ImmutableMap<String, ITimeValue> custom,
            BiFunction<ResourceLocation, String, Optional<? extends IClip>> clip) {
        for (String key : new String[] {"parameters", "clips", "states", "transitions"}) {
            if (!json.has(key)) throw new JsonParseException("Animation State Machine should contain \"" + key + "\" key.");
        }
        Map<String, ITimeValue> own = new java.util.HashMap<>();
        Map<String, IClip> all = new java.util.HashMap<>();
        Function<String, ITimeValue> parameter = name -> own.containsKey(name) ? own.get(name) : custom.get(name);
        var parameters = ImmutableMap.<String, ITimeValue>builder();
        for (var e : json.getAsJsonObject("parameters").entrySet()) {
            ITimeValue value = value(e.getValue(), parameter);
            own.put(e.getKey(), value);
            parameters.put(e.getKey(), value);
        }
        var clips = ImmutableMap.<String, IClip>builder();
        for (var e : json.getAsJsonObject("clips").entrySet()) {
            IClip value = clip(e.getValue(), all::get, parameter, clip);
            all.put(e.getKey(), value);
            clips.put(e.getKey(), value);
        }
        var states = ImmutableList.<String>builder();
        for (JsonElement e : json.getAsJsonArray("states")) states.add(e.getAsString());
        var transitions = ImmutableMultimap.<String, String>builder();
        for (var e : json.getAsJsonObject("transitions").entrySet()) {
            if (e.getValue().isJsonArray()) for (JsonElement to : e.getValue().getAsJsonArray()) transitions.put(e.getKey(), to.getAsString());
            else transitions.put(e.getKey(), string(e.getValue()));
        }
        return new AnimationStateMachine(parameters.build(), clips.build(), states.build(), transitions.build(), string(json.get("start_state")));
    }

    private static String string(JsonElement json) {
        if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) throw new JsonParseException("Expected a string, got " + json);
        return json.getAsString();
    }

    private static ITimeValue value(JsonElement json, Function<String, ITimeValue> parameter) {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) return new TimeValues.ConstValue(json.getAsFloat());
        if (!json.isJsonArray()) {
            String name = string(json);
            if (!name.startsWith("#")) throw new JsonParseException("Expected TimeValue reference, got " + name);
            return name.equals("#identity") ? TimeValues.IdentityValue.INSTANCE : new TimeValues.ParameterValue(name.substring(1), parameter);
        }
        JsonArray list = json.getAsJsonArray();
        String kind = string(list.get(0));
        var args = ImmutableList.<ITimeValue>builder();
        for (int i = 1; i < list.size(); i++) args.add(value(list.get(i), parameter));
        ImmutableList<ITimeValue> values = args.build();
        if (kind.equals("compose") && values.size() == 2) return new TimeValues.CompositionValue(values.get(0), values.get(1));
        if (kind.matches("[+\\-*/mMrRfF]+") && kind.length() == values.size()) return new TimeValues.SimpleExprValue(kind, values);
        throw new JsonParseException("Unknown TimeValue " + json);
    }

    private static IClip clip(JsonElement json, Function<String, IClip> named, Function<String, ITimeValue> parameter,
            BiFunction<ResourceLocation, String, Optional<? extends IClip>> models) {
        if (json.isJsonArray()) {
            JsonArray list = json.getAsJsonArray();
            String kind = string(list.get(0));
            Function<Integer, IClip> child = i -> clip(list.get(i), named, parameter, models);
            Function<Integer, ITimeValue> time = i -> value(list.get(i), parameter);
            if (kind.equals("apply") && list.size() == 3) return new Clips.TimeClip(child.apply(1), time.apply(2));
            if (kind.equals("slerp") && list.size() == 5) return new Clips.SlerpClip(child.apply(1), child.apply(2), time.apply(3), time.apply(4));
            if (kind.equals("trigger_positive") && list.size() == 4) return new Clips.TriggerClip(child.apply(1), time.apply(2), string(list.get(3)));
            throw new JsonParseException("Unknown Clip " + json);
        }
        String name = string(json);
        if (name.equals("#identity")) return Clips.IdentityClip.INSTANCE;
        if (name.startsWith("#")) return new Clips.ClipReference(name.substring(1), named);
        int at = name.lastIndexOf('@');
        if (at < 0) throw new JsonParseException("Expected a clip of a model, got " + name);
        String model = name.substring(0, at), clip = name.substring(at + 1);
        ResourceLocation location = model.indexOf('#') >= 0 ? new ModelResourceLocation(model) : new ResourceLocation(model);
        return Clips.mcc$later(name, () -> models.apply(location, clip));
    }
}
