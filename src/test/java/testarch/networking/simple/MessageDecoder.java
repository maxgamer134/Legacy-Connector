package testarch.networking.simple;

import testarch.networking.NetworkManager;

public interface MessageDecoder<T> {
    T decode(Object buffer);

    default NetworkManager.NetworkReceiver<Object> createReceiver() {
        return this::decode;
    }
}
