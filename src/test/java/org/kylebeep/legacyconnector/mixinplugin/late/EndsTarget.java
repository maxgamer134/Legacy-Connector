package org.kylebeep.legacyconnector.mixinplugin.late;

/** Stands for a class of the shim whose methods a coremod put code into ({@code CoremodMethodEndsTest}). */
public class EndsTarget {
    public boolean flag() {
        EndsHooks.LOG.add("body");
        return false;
    }

    public int pick(int a, long b) {
        if (a > 3) return (int) b;
        return a;
    }

    public static String name(String text) {
        return text + "!";
    }

    public void run(int n) {
        if (n == 0) return;
        EndsHooks.LOG.add("ran " + n);
    }

    public double measure(double d) {
        return d;
    }

    public int broken() {
        return 6;
    }

    public int closed() {
        return 6;
    }
}
