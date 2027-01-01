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

/** Offline: the 1.12.2 hook list of a set of coremod jars, one jar at a time. args: client.jar work-dir out-file jar-list-file [forge-universal.jar [binpatches-cache.jar]] */
public final class HookList1122 {
    public static void main(String[] args) throws Exception {
        Path client = Path.of(args[0]);
        Path work = Path.of(args[1]);
        Path outFile = Path.of(args[2]);
        List<String> jarPaths = Files.readAllLines(Path.of(args[3]));
        // Forge's patches of the client classes (args[4]: the Forge universal jar; args[5], optional: an unpacked patch list cached by a game run,
        // .legacyconnector/vanilla/forge-<version>-binpatches.jar). The game scans Forge-patched classes, so a list made without them has other keys.
        ForgeBinPatches forge = args.length > 4 ? ForgeBinPatches.read(Path.of(args[4]), args.length > 5 ? Path.of(args[5]) : null) : null;
        if (forge == null || forge.isEmpty()) System.err.println("WARNING: no Forge patches; the keys are those of the vanilla classes, not the game's");
        Map<String, String> lines = new LinkedHashMap<>();
        StringBuilder log = new StringBuilder();
        int n = 0;
        for (String jp : jarPaths) {
            if (jp.isBlank()) continue;
            n++;
            String[] group = jp.trim().split(";");
            Path jar = Path.of(group[group.length - 1]);
            String name = jar.getFileName().toString();
            try {
                List<LegacyJar> all = new ArrayList<>();
                for (String g : group) all.add(LegacyJarInspector.inspect(Path.of(g)));
                LegacyJar lj = all.get(all.size() - 1);
                if (lj == null) { log.append("SKIP not legacy\t").append(name).append('\n'); continue; }
                if (lj.version != LegacyVersion.V1_12_2) { log.append("SKIP version ").append(lj.version).append('\t').append(name).append('\n'); continue; }
                String obsolete = LibraryBridges.obsoleteReason(lj);
                if (obsolete != null) { log.append("SKIP engine (").append(obsolete).append(")\t").append(name).append('\n'); continue; }
                Path w = work.resolve("j" + n);
                Files.createDirectories(w);
                LegacyCoreModTransformers t = LegacyCoreModTransformers.load(all, w, w, "CLIENT", null, LegacyCoreModTransformers.apiFor(lj.version));
                if (t.isEmpty()) { log.append("NONE no transformers\t").append(name).append('\n'); continue; }
                List<CoremodHookScan.Change> changes = forge == null ? CoremodHookScan.changes(t, client, "1.12.2") : CoremodHookScan.changes(t, client, "1.12.2", forge);
                List<CoremodHookDiscovery.Hook> hooks = CoremodHookScan.hooks(changes);
                long classes = changes.stream().map(CoremodHookScan.Change::className).distinct().count();
                log.append("OK ").append(hooks.size()).append(" hooks, ").append(classes).append(" classes changed\t").append(name).append('\n');
                for (CoremodHookDiscovery.Hook h : hooks) {
                    String line = h.site() + "\t" + h.owner() + "\t" + h.name() + "\t" + h.desc() + "\t" + h.combineOp();
                    lines.merge(line, name, (a, b) -> a.contains(b) ? a : a + "," + b);
                }
            } catch (Throwable e) {
                log.append("FAIL ").append(e).append('\t').append(name).append('\n');
            }
            System.out.println("[" + n + "/" + jarPaths.size() + "] " + name);
            StringBuilder text = new StringBuilder();
            StringBuilder src = new StringBuilder();
            for (var e : lines.entrySet()) {
                text.append(e.getKey()).append('\n');
                src.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            }
            Files.writeString(outFile, text);
            Files.writeString(Path.of(outFile + ".src.tsv"), src);
            Files.writeString(Path.of(outFile + ".log"), log);
        }
        System.out.println("done: " + lines.size() + " hooks");
        System.exit(0);
    }
}
