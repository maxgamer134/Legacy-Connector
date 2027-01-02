package legacyconnector.v1_12_2.net.minecraft.util;

/** A screen the server's completions are handed to. */
public interface ITabCompleter {
    void setCompletions(String... newCompletions);
}
