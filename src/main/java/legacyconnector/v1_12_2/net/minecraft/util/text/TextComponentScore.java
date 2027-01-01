package legacyconnector.v1_12_2.net.minecraft.util.text;

/** A scoreboard value shown as text: the score of {@code name} in {@code objective}, or the value set by the resolver. */
public class TextComponentScore extends TextComponentBase {
    private final String name;
    private final String objective;
    private String value = "";

    public TextComponentScore(String name, String objective) {
        this.name = name;
        this.objective = objective;
    }

    public String getName() {
        return name;
    }

    public String getObjective() {
        return objective;
    }

    public void setValue(String value) {
        this.value = value;
    }

    /** Takes the score of that name in the objective, or nothing when it has none. A value set before stays. */
    public void resolve(legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender) {
        var server = sender.getServer();
        if (server == null || !server.isAnvilFileSet() || value != null && !value.isEmpty()) return;
        var scoreboard = server.getWorld(0).getScoreboard();
        var of = scoreboard.getObjective(objective);
        value = scoreboard.entityHasObjective(name, of) ? String.format("%d", scoreboard.getOrCreateScore(name, of).getScorePoints()) : "";
    }

    @Override
    public String getUnformattedComponentText() {
        return value;
    }

    @Override
    public TextComponentScore createCopy() {
        TextComponentScore copy = new TextComponentScore(name, objective);
        copy.setValue(value);
        copy.setStyle(getStyle().createShallowCopy());
        for (ITextComponent s : getSiblings()) copy.appendSibling(s.createCopy());
        return copy;
    }

    /** A resolved score is its number: 1.12.2 sent that value to the client with the text, and the game's own score text is empty there. */
    @Override
    public net.minecraft.network.chat.MutableComponent mcc$modern() {
        boolean resolved = value != null && !value.isEmpty();
        var out = (resolved ? net.minecraft.network.chat.Component.literal(value) : net.minecraft.network.chat.Component.score(name, objective))
                .setStyle(getStyle().mcc$modern());
        for (ITextComponent s : getSiblings()) out.append(s.mcc$modern());
        return out;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof TextComponentScore t && name.equals(t.name) && objective.equals(t.objective) && value.equals(t.value) && super.equals(o);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * super.hashCode() + name.hashCode()) + objective.hashCode();
    }

    @Override
    public String toString() {
        return "ScoreComponent{name='" + name + "'objective='" + objective + "', siblings=" + siblings + ", style=" + getStyle() + "}";
    }
}
