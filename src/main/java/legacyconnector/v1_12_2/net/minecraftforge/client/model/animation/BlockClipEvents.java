package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.UnmodifiableIterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;

/** The events of a clip of an armature file, by the time (0..1) they fire at; an event's offset is how long before the asked time that was. */
final class BlockClipEvents {
    private final boolean loop;
    private final TreeMap<Float, Event> events = new TreeMap<>();

    BlockClipEvents(boolean loop, ImmutableMap<String, String> raw) {
        this.loop = loop;
        if (raw.isEmpty()) return;
        TreeMap<Float, String> times = new TreeMap<>();
        for (String time : raw.keySet()) times.put(Float.parseFloat(time), time);
        float lastTime = loop ? times.firstKey() : Float.POSITIVE_INFINITY; // never moved on, as in Forge
        for (Map.Entry<Float, String> e : times.descendingMap().entrySet()) {
            float offset = lastTime - e.getKey();
            if (loop) offset = 1.0F - (1.0F - offset) % 1.0F;
            events.put(e.getKey(), new Event(raw.get(e.getValue()), offset));
        }
    }

    Iterable<Event> past(float lastPollTime, float time) {
        return () -> new Past(lastPollTime, time);
    }

    private final class Past extends UnmodifiableIterator<Event> {
        private Float key;
        private Event first;
        private float stopTime, now;

        Past(float lastPollTime, float time) {
            if (lastPollTime >= time) return;
            now = time - (float) Math.floor(time);
            float last = lastPollTime - (float) Math.floor(lastPollTime);
            if (last > now) {
                float t = now;
                now = last;
                last = t;
            }
            if (now - last > 0.5F) {
                float t = now;
                now = last;
                last = t;
            }
            stopTime = last;
            key = events.floorKey(now);
            if (key == null && loop && !events.isEmpty()) key = events.lastKey();
            if (key == null) return;
            float at = key, stop = stopTime;
            if (at >= now) at--;
            if (stop >= now) stop--;
            float offset = now - at;
            Event event = events.get(key);
            if (at < stop) key = null;
            else if (offset != event.offset()) first = new Event(event.event(), offset);
        }

        @Override
        public boolean hasNext() {
            return key != null;
        }

        @Override
        public Event next() {
            if (key == null) throw new NoSuchElementException();
            Event event = first != null ? first : loop ? events.get(key) : new Event(events.get(key).event(), now - key);
            first = null;
            key = events.lowerKey(key);
            if (key == null && loop) key = events.lastKey();
            if (key != null) {
                float stop = stopTime;
                if (!loop) { // the offsets are endless there, and Forge never came out of the loops below
                    if (key <= stop) key = null;
                    return event;
                }
                while (key + events.get(key).offset() < stop) stop--;
                while (key + events.get(key).offset() >= stop + 1.0F) stop++;
                if (key <= stop) key = null;
            }
            return event;
        }
    }
}
