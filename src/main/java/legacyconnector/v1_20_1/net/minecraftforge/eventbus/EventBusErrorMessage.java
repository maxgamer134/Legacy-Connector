package legacyconnector.v1_20_1.net.minecraftforge.eventbus;

import java.io.PrintWriter;
import java.io.StringWriter;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.IEventListener;
import net.neoforged.bus.api.Event;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.util.StringBuilderFormattable;

/** Forge's log message of a listener that threw: the error, the listener's place, all listeners of the event and the stack. */
public class EventBusErrorMessage implements Message, StringBuilderFormattable {
    private final int index;
    private final IEventListener[] listeners;
    private final Throwable throwable;

    public EventBusErrorMessage(Event event, int index, IEventListener[] listeners, Throwable throwable) {
        this.index = index;
        this.listeners = listeners;
        this.throwable = throwable;
    }

    @Override
    public String getFormattedMessage() {
        return "";
    }

    @Override
    public String getFormat() {
        return "";
    }

    @Override
    public Object[] getParameters() {
        return new Object[0];
    }

    @Override
    public Throwable getThrowable() {
        return null;
    }

    @Override
    public void formatTo(StringBuilder buffer) {
        buffer.append("Exception caught during firing event: ").append(throwable.getMessage()).append('\n')
                .append("\tIndex: ").append(index).append('\n').append("\tListeners:\n");
        for (int i = 0; i < listeners.length; i++) buffer.append("\t\t").append(i).append(": ").append(listeners[i]).append('\n');
        StringWriter stack = new StringWriter();
        throwable.printStackTrace(new PrintWriter(stack));
        buffer.append(stack.getBuffer());
    }
}
