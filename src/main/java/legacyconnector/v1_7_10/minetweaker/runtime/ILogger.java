package legacyconnector.v1_7_10.minetweaker.runtime;

/** Where add-ons write what a player running {@code /mt reload} should read. */
public interface ILogger {
    void logCommand(String message);
    void logInfo(String message);
    void logWarning(String message);
    void logError(String message);
    void logError(String message, Throwable error);
}
