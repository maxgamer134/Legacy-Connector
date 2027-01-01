package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.resources.Resource;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyResource1182;

/** A list that closes what it holds, as a 1.16.5 library has one, filled with the game's resource and a mod's own. */
public final class ResourceCloseableRun {
    private ResourceCloseableRun() {}

    private static final class Own extends LegacyResource1182 {
        private int closed;

        @Override
        public void close() {
            closed++;
        }
    }

    private static String close(List<?> held) {
        try {
            for (Object o : held) ((Closeable) o).close();
            return "closed";
        } catch (ClassCastException e) {
            return "not Closeable";
        } catch (IOException e) {
            return e.toString();
        }
    }

    public static void main(String[] args) {
        Resource games = new Resource(null, () -> java.io.InputStream.nullInputStream());
        Own own = new Own();
        List<Object> held = new ArrayList<>(List.of(games));
        System.out.println("CLOSE the game's " + close(held) + " opens after it " + opens(games));
        held.add(own);
        System.out.println("CLOSE both " + close(held) + " own " + own.closed);
        System.out.flush();
        System.exit(0);
    }

    private static boolean opens(Resource resource) {
        try (var in = resource.open()) {
            return in.read() == -1;
        } catch (IOException e) {
            return false;
        }
    }
}
