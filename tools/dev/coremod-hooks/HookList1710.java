import java.nio.file.*;
import java.util.*;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyJarInspector;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LibraryBridges;
import org.kylebeep.legacyconnector.loader.transform.CoremodHookDiscovery;
import org.kylebeep.legacyconnector.loader.transform.CoremodHookScan;
import org.kylebeep.legacyconnector.loader.transform.ForgeBinPatches;
import org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers;

/** Offline: the 1.7.10 hook list of mod sets (one set = every jar of a run folder, as the game loads them). args: client.jar work-dir out-file groups-file [forge-universal.jar [binpatches-cache.jar]] */
public final class HookList1710 {
    public static void main(String[] args) throws Exception {
        Path client = Path.of(args[0]);
        Path work = Path.of(args[1]);
        Path outFile = Path.of(args[2]);
        List<String> groups = Files.readAllLines(Path.of(args[3]));
        // Forge's patches of the client classes (args[4]: the Forge universal jar; args[5], optional: an unpacked patch list cached by a game run,
        // .legacyconnector/vanilla/forge-<version>-binpatches.jar). The game scans Forge-patched classes, so a list made without them has other keys.
        ForgeBinPatches forge = args.length > 4 ? ForgeBinPatches.read(Path.of(args[4]), args.length > 5 ? Path.of(args[5]) : null) : null;
        if (forge == null || forge.isEmpty()) System.err.println("WARNING: no Forge patches; the keys are those of the vanilla classes, not the game's");
        Map<String, String> lines = new LinkedHashMap<>();
        StringBuilder log = new StringBuilder();
        int n = 0;
        for (String g : groups) {
            if (g.isBlank()) continue;
            n++;
            String[] parts = g.trim().split("\t");
            String label = parts[0];
            List<LegacyJar> all = new ArrayList<>();
            for (String p : parts[1].split(";")) {
                try {
                    LegacyJar lj = LegacyJarInspector.inspect(Path.of(p));
                    if (lj == null) continue;
                    if (lj.version != LegacyVersion.V1_7_10) continue;
                    if (LibraryBridges.obsoleteReason(lj) != null) { log.append("SKIP engine\t").append(p).append('\n'); continue; }
                    all.add(lj);
                } catch (Throwable e) {
                    log.append("SKIP ").append(e).append('\t').append(p).append('\n');
                }
            }
            try {
                Path w = work.resolve("g" + n);
                Files.createDirectories(w);
                LegacyCoreModTransformers t = LegacyCoreModTransformers.load(all, w, w, "CLIENT", null, LegacyVersion.V1_7_10);
                if (t.isEmpty()) { log.append("NONE\t").append(label).append('\n'); continue; }
                List<CoremodHookScan.Change> changes = forge == null ? CoremodHookScan.changes(t, client, "1.7.10") : CoremodHookScan.changes(t, client, "1.7.10", forge);
                List<CoremodHookDiscovery.Hook> hooks = CoremodHookScan.hooks(changes);
                log.append("OK ").append(hooks.size()).append(" hooks\t").append(label).append(" (").append(all.size()).append(" jars)\n");
                for (CoremodHookDiscovery.Hook h : hooks) {
                    String line = h.site() + "\t" + h.owner() + "\t" + h.name() + "\t" + h.desc() + "\t" + h.combineOp();
                    lines.merge(line, label, (a, b) -> a.contains(b) ? a : a + "," + b);
                }
            } catch (Throwable e) {
                log.append("FAIL ").append(e).append('\t').append(label).append('\n');
                e.printStackTrace();
            }
            System.out.println("[" + n + "/" + groups.size() + "] " + label + " -> " + lines.size());
        }
        StringBuilder text = new StringBuilder();
        StringBuilder src = new StringBuilder();
        for (var e : lines.entrySet()) {
            text.append(e.getKey()).append('\n');
            src.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        Files.writeString(outFile, text);
        Files.writeString(Path.of(outFile + ".src.tsv"), src);
        Files.writeString(Path.of(outFile + ".log"), log);
        System.out.println("done: " + lines.size() + " hooks");
        System.exit(0);
    }
}
