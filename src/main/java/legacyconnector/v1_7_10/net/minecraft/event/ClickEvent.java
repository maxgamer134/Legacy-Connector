package legacyconnector.v1_7_10.net.minecraft.event;

/** What clicking a chat component does. */
public class ClickEvent {
    public enum Action {
        OPEN_URL("open_url", true),
        OPEN_FILE("open_file", false),
        RUN_COMMAND("run_command", true),
        TWITCH_USER_INFO("twitch_user_info", false),
        SUGGEST_COMMAND("suggest_command", true);

        /** 1.7.10's name -> action table; mods read it by reflection and add the actions they create with EnumHelper (LOTR's chat events). */
        private static final java.util.Map nameMapping = new java.util.HashMap();

        static {
            for (Action a : values()) nameMapping.put(a.name, a);
        }

        private final String name;
        private final boolean allowedInChat;

        Action(String name, boolean allowedInChat) {
            this.name = name;
            this.allowedInChat = allowedInChat;
        }

        public boolean shouldAllowInChat() {
            return allowedInChat;
        }

        public String getCanonicalName() {
            return name;
        }

        public static Action getValueByCanonicalName(String name) {
            return (Action) nameMapping.get(name);
        }
    }

    private final Action action;
    private final String value;

    public ClickEvent(Action action, String value) {
        this.action = action;
        this.value = value;
    }

    public Action getAction() {
        return action;
    }

    public String getValue() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other != null && getClass() == other.getClass() && action == ((ClickEvent) other).action && java.util.Objects.equals(value, ((ClickEvent) other).value);
    }

    @Override
    public String toString() {
        return "ClickEvent{action=" + action + ", value='" + value + "'}";
    }

    @Override
    public int hashCode() {
        return 31 * action.hashCode() + (value == null ? 0 : value.hashCode());
    }

    /** The modern event of the same name; null for one the modern game has not (a Twitch user, one a mod added). */
    public net.minecraft.network.chat.ClickEvent mcc$modern() {
        if (value == null) return null;
        for (var modern : net.minecraft.network.chat.ClickEvent.Action.values()) {
            if (modern.getSerializedName().equals(action.getCanonicalName())) return new net.minecraft.network.chat.ClickEvent(modern,
                    action == Action.RUN_COMMAND ? org.kylebeep.legacyconnector.core.commands.OldCommandLine.clicked(value, org.kylebeep.legacyconnector.v1_7_10.bridge.OldCommands1710::translate) : value);
        }
        return null;
    }
}
