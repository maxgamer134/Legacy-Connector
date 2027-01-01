package dev.kosmx.playerAnim.core.data.gson;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.List;

/** Stand-in for the tests: the members of playerAnimator 2.0.4 for 1.21.1 that the bridge calls, by their real names and signatures. */
public class AnimationSerializing {
    public static List<KeyframeAnimation> deserializeAnimation(Reader reader) {
        return List.of(new KeyframeAnimation(), new KeyframeAnimation());
    }

    public static List<KeyframeAnimation> deserializeAnimation(InputStream stream) throws IOException {
        if (stream.read() < 0) throw new IOException("empty");
        return deserializeAnimation(new InputStreamReader(stream));
    }
}
