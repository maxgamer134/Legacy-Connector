package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public interface ISynchronizedWorkHandler {
    void execute(Runnable task);

    CompletableFuture<Void> submitAsync(Runnable task);

    <T> CompletableFuture<T> submitAsync(Supplier<T> task);
}
