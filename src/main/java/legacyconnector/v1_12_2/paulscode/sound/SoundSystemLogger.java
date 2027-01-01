package legacyconnector.v1_12_2.paulscode.sound;

/** paulscode's message sink for 1.12.2 mods (the 1.7.10 shim's, which writes to the log). */
public class SoundSystemLogger extends legacyconnector.v1_7_10.paulscode.sound.SoundSystemLogger {
    @Override
    public void message(String message, int indent) {
        super.message(message, indent);
    }

    @Override
    public void importantMessage(String message, int indent) {
        super.importantMessage(message, indent);
    }

    @Override
    public boolean errorCheck(boolean error, String classname, String message, int indent) {
        return super.errorCheck(error, classname, message, indent);
    }

    @Override
    public void errorMessage(String classname, String message, int indent) {
        super.errorMessage(classname, message, indent);
    }

    @Override
    public void printStackTrace(Exception e, int indent) {
        super.printStackTrace(e, indent);
    }

    @Override
    public void printExceptionMessage(Exception e, int indent) {
        super.printExceptionMessage(e, indent);
    }

    @Override
    protected void print(String line) {
        super.print(line);
    }

    @Override
    protected void importantPrint(String line) {
        super.importantPrint(line);
    }

    @Override
    protected void errorPrint(String line) {
        super.errorPrint(line);
    }
}
