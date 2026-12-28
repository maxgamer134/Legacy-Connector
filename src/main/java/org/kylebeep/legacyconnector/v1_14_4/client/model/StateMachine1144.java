package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.v1_16_5.client.IAnimationStateMachine1165;
import org.slf4j.LoggerFactory;

/**
 * What {@code ModelLoaderRegistry.loadASM} answers: the states and transitions of the mod's file, without the movement. The model stands still in every
 * state, and no events come.
 */
final class StateMachine1144 implements IAnimationStateMachine1165 {
    private final Identifier file;
    private JsonObject json;
    private String state;

    StateMachine1144(Identifier file) {
        this.file = file;
    }

    /** The file is read when it is first needed: mods ask for the machine before the resources are loaded. */
    private synchronized JsonObject json() {
        if (json != null) return json;
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
            json = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/1.14.4").warn("Animation state machine {} cannot be read: {}", file, e.toString());
            json = new JsonObject();
        }
        return json;
    }

    @Override
    public Pair<?, ?> apply(float time) {
        return Pair.of(TRSRTransformation1144.identity(), List.of());
    }

    @Override
    public synchronized String currentState() {
        if (state == null) state = json().has("start_state") ? json().get("start_state").getAsString() : "missingno";
        return state;
    }

    @Override
    public synchronized void transition(String newState) {
        String from = currentState();
        if (json().get("transitions") instanceof JsonObject transitions && !allowed(transitions.get(from), newState)) {
            throw new IllegalArgumentException("no transition from current state \"" + from + "\" to the new state \"" + newState + "\" found.");
        }
        state = newState;
    }

    /** A transition is written as one state, a list of states, or an object with the states as keys. */
    private static boolean allowed(JsonElement to, String state) {
        if (to == null) return false;
        if (to.isJsonObject()) return to.getAsJsonObject().has(state);
        if (!to.isJsonArray()) return to.getAsString().equals(state);
        for (JsonElement e : to.getAsJsonArray()) if (e.getAsString().equals(state)) return true;
        return false;
    }

    @Override
    public void shouldHandleSpecialEvents(boolean value) {}
}
