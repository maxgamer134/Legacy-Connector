import java.io.File;
import java.io.PrintWriter;
import java.lang.instrument.Instrumentation;
import java.util.List;
import java.util.TreeSet;

/** Java agent of an original 1.12.2 server: once the file OUT.go is there, every melting recipe of Tinkers' Construct is written to OUT, one a line. */
public final class MeltDump {
    public static void premain(final String out, final Instrumentation game) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    while (!new File(out + ".go").exists()) Thread.sleep(500);
                    PrintWriter w = new PrintWriter(out + ".part", "UTF-8");
                    try {
                        for (Class<?> c : game.getAllLoadedClasses()) {
                            if (c.getName().equals("slimeknights.tconstruct.library.TinkerRegistry")) dump(c, w);
                        }
                    } catch (Throwable e) {
                        w.println("FAILED " + e);
                    }
                    w.close();
                    new File(out + ".part").renameTo(new File(out));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }, "melt dump");
        t.setDaemon(true);
        t.start();
    }

    private static void dump(Class<?> registry, PrintWriter w) throws Exception {
        for (Object r : (List<?>) registry.getMethod("getAllMeltingRecipies").invoke(null)) {
            Object fluid = r.getClass().getField("output").get(r), input = r.getClass().getField("input").get(r);
            TreeSet<String> items = new TreeSet<>();
            for (Object s : (List<?>) input.getClass().getMethod("getInputs").invoke(input)) {
                Object item = s.getClass().getMethod("func_77973_b").invoke(s), tag = s.getClass().getMethod("func_77978_p").invoke(s);
                String material = tag == null ? "" : (String) tag.getClass().getMethod("func_74779_i", String.class).invoke(tag, "Material");
                items.add(item.getClass().getMethod("getRegistryName").invoke(item) + "@" + s.getClass().getMethod("func_77952_i").invoke(s) + (material.isEmpty() ? "" : "#" + material));
            }
            Object type = fluid.getClass().getMethod("getFluid").invoke(fluid);
            w.println(type.getClass().getMethod("getName").invoke(type) + " " + fluid.getClass().getField("amount").get(fluid) + " <- " + String.join("/", items));
        }
    }
}
