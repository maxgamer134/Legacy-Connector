package legacyconnector.v1_7_10.cpw.mods.fml.common.network;

/** FML's error for a packet it cannot make sense of. */
public class FMLNetworkException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public FMLNetworkException(Exception cause) {
        super(cause);
    }

    public FMLNetworkException() {
    }

    public FMLNetworkException(String message) {
        super(message);
    }
}
