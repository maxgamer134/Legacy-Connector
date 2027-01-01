package legacyconnector.v1_12_2.net.minecraftforge.common.model.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonParseException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.vecmath.AxisAngle4f;
import javax.vecmath.Quat4f;
import javax.vecmath.Vector3f;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.TimeValues;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2's animation files. Expected values worked out from the original AnimationStateMachine, Clips and TimeValues. */
class AnimationStateMachine1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final IJoint JOINT = new ModelBlockAnimation.MBJoint("arm");

    /** A model's clip that moves by the time it is asked with. */
    private static final IClip RAMP = new IClip() {
        @Override public IJointClip apply(IJoint joint) { return t -> new TRSRTransformation(new Vector3f(t, 0, 0), null, null, null); }
        @Override public Iterable<Event> pastEvents(float last, float time) { return List.of(new Event("a", 0.1F), new Event("b", 0.3F)); }
    };

    private static IAnimationStateMachine read(String json, ImmutableMap<String, ITimeValue> custom) {
        return AnimationStateMachine.mcc$read(new StringReader(json.replace('\'', '"')), custom, (model, clip) -> clip.equals("ramp") ? Optional.of(RAMP) : Optional.empty());
    }

    private static IAnimationStateMachine playing(String parameters, String clip, ImmutableMap<String, ITimeValue> custom) {
        return read("{'parameters':{" + parameters + "},'clips':{'on':" + clip + "},'states':['on'],'transitions':{},'start_state':'on'}", custom);
    }

    private static float x(IAnimationStateMachine machine, float time) {
        return machine.apply(time).getLeft().apply(Optional.of(JOINT)).orElseThrow().getTranslation().x;
    }

    /** What a time value answers, read from where it puts a part. */
    private static float value(String json, float input) {
        return x(playing("'offset':2,'cycle':4,'at':10,'one':1", "['apply','m:m@ramp'," + json + "]", ImmutableMap.of()), input);
    }

    @Test
    void timeValues() {
        assertEquals(0.75F, value("['f',1]", 2.75F), 1.0E-6F);
        assertEquals(0.75F, value("['f',1]", -0.25F), 1.0E-6F);
        assertEquals(0.25F, value("['F',1]", 2.75F), 1.0E-6F);
        assertEquals(4, value("['r',4]", 7), 1.0E-6F);
        assertEquals(8, value("['R',4]", 7), 1.0E-6F);
        assertEquals(1, value("['m',1]", 3), 1.0E-6F);
        assertEquals(0, value("['M',0]", -2), 1.0E-6F);
        assertEquals(3, value("'#identity'", 3), 1.0E-6F);
        assertEquals(2, value("['-/','#offset','#cycle']", 10), 1.0E-6F);
        assertEquals(0.5F, value("['-/mM','#at','#one',1.0,0.0]", 10.5F), 1.0E-6F);
        assertEquals(11, value("['compose',['+','#one'],'#at']", 77), 1.0E-6F, "the first applied to the second");
    }

    @Test
    void theFilesParameterComesBeforeTheMods() {
        var custom = ImmutableMap.<String, ITimeValue>of("p", new TimeValues.ConstValue(7), "q", new TimeValues.ConstValue(8));
        assertEquals(1, x(playing("'p':1", "['apply','m:m@ramp','#p']", custom), 0), 1.0E-6F);
        assertEquals(8, x(playing("'p':1", "['apply','m:m@ramp','#q']", custom), 0), 1.0E-6F);
        var unknown = playing("", "['apply','m:m@ramp','#r']", custom);
        assertThrows(IllegalArgumentException.class, () -> unknown.apply(0), "asked for when it is needed");
    }

    @Test
    void oneClipTurnsIntoAnother() {
        for (float[] c : new float[][] {{0.25F, 1}, {2, 4}, {-1, 0}}) {
            assertEquals(c[1], x(playing("", "['slerp','#identity','m:m@ramp',4," + c[0] + "]", ImmutableMap.of()), 0), 1.0E-5F);
        }
        IClip turned = new IClip() {
            @Override public IJointClip apply(IJoint joint) {
                Quat4f q = new Quat4f();
                q.set(new AxisAngle4f(0, 1, 0, (float) Math.PI / 2));
                return t -> new TRSRTransformation(null, q, null, null);
            }
            @Override public Iterable<Event> pastEvents(float last, float time) { return List.of(); }
        };
        var half = new Clips.SlerpClip(Clips.IdentityClip.INSTANCE, turned, new TimeValues.ConstValue(0), new TimeValues.ConstValue(0.5F)).apply(JOINT).apply(0).getLeftRot();
        assertEquals(Math.sin(Math.PI / 8), Math.abs(half.y), 1.0E-4);
    }

    private static List<String> events(Iterable<Event> events) {
        List<String> out = new ArrayList<>();
        for (Event e : events) out.add(e.event() + e.offset());
        return out;
    }

    @Test
    void aTriggerFiresWhenItsValueStopsBeingNegative() {
        var clip = new Clips.TriggerClip(RAMP, t -> t - 8, "go");
        assertEquals(List.of("go0.0", "a0.1", "b0.3"), events(clip.pastEvents(7.9F, 8.05F)));
        assertEquals(List.of("a0.1", "b0.3"), events(clip.pastEvents(8, 8.1F)));
        assertEquals(List.of("go0.0", "a0.1", "b0.3"), events(clip.pastEvents(7.9F, 8)));
    }

    /** A machine that starts, moves and stops by its own events, as a projector's file has it. */
    private static final String PROJECTOR = "{'parameters':{'length':4,'round':['compose',['R','#length'],'#change'],'end':['-','#round']},"
            + "'clips':{'default':'#identity','starting':['trigger_positive','#default','#end','!transition:moving'],'moving':['apply','m:m@ramp',['/','#length']]},"
            + "'states':['default','starting','moving'],'transitions':{'default':'starting','starting':['moving'],'moving':'default'},'start_state':'default'}";

    @Test
    void aFileMovesItselfOn() {
        var change = new TimeValues.VariableValue(5.3F);
        var machine = read(PROJECTOR, ImmutableMap.of("change", change));
        assertEquals("default", machine.currentState());
        assertThrows(IllegalArgumentException.class, () -> machine.transition("moving"));
        assertThrows(IllegalStateException.class, () -> machine.transition("gone"));
        machine.shouldHandleSpecialEvents(false); // Forge keeps handling them
        machine.transition("starting");
        assertEquals(0, x(machine, 7.9F));
        assertEquals("starting", machine.currentState());
        var now = machine.apply(8.05F);
        assertEquals("moving", machine.currentState());
        assertEquals(0, now.getLeft().apply(Optional.of(JOINT)).orElseThrow().getTranslation().x, "still the state it was in");
        assertTrue(events(now.getRight()).isEmpty(), "an event of the machine's own");
        assertEquals(2.5F, x(machine, 10), 1.0E-6F);
        assertTrue(now.getLeft().apply(Optional.empty()).isEmpty(), "the whole model does not move");
    }

    @Test
    void theFirstQuestionReportsNothing() {
        var machine = read(PROJECTOR, ImmutableMap.of("change", new TimeValues.ConstValue(5.3F)));
        machine.transition("starting");
        machine.apply(8.05F);
        machine.apply(8.05F);
        assertEquals("starting", machine.currentState());
    }

    @Test
    void aFileThatCannotBeUsed() {
        assertThrows(JsonParseException.class, () -> read("{'parameters':{},'clips':{},'states':[]}", ImmutableMap.of()));
        assertThrows(JsonParseException.class, () -> playing("", "['spin','#identity']", ImmutableMap.of()));
        assertThrows(JsonParseException.class, () -> playing("'p':['s',1]", "'#identity'", ImmutableMap.of()));
        assertThrows(IllegalStateException.class,
                () -> read("{'parameters':{},'clips':{'a':'#identity'},'states':['a'],'transitions':{},'start_state':'b'}", ImmutableMap.of()));
        assertEquals("missingno", AnimationStateMachine.getMissing().currentState());
        assertEquals(0, x(playing("", "'m:m@gone'", ImmutableMap.of()), 1), "a clip the model has not");
    }
}
