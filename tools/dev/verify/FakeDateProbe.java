import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;

/** Does Java see the faked calendar, and do its waits last as long as they should? */
public class FakeDateProbe {
    public static void main(String[] a) throws Exception {
        String day = java.time.Instant.now().toString().substring(0, 10);
        System.out.println("now " + java.time.Instant.now() + " | " + new java.util.Date() + " | " + java.util.Calendar.getInstance().getTime());
        boolean ok = day.equals(a[0]);
        Object lock = new Object();
        ScheduledExecutorService pool = Executors.newScheduledThreadPool(1);
        LinkedBlockingQueue<String> empty = new LinkedBlockingQueue<>();
        ok &= took("sleep", () -> Thread.sleep(400));
        ok &= took("wait", () -> { synchronized (lock) { lock.wait(400); } });
        ok &= took("parkNanos", () -> LockSupport.parkNanos(400_000_000L));
        ok &= took("parkUntil", () -> LockSupport.parkUntil(System.currentTimeMillis() + 400));
        ok &= took("poll", () -> empty.poll(400, TimeUnit.MILLISECONDS));
        ok &= took("schedule", () -> pool.schedule(() -> "x", 400, TimeUnit.MILLISECONDS).get());
        pool.shutdownNow();
        System.out.println(ok ? "the faked calendar works" : "the faked calendar does NOT work");
        System.exit(ok ? 0 : 1);
    }

    interface Act { void run() throws Exception; }

    private static boolean took(String what, Act act) throws Exception {
        long t = System.nanoTime();
        act.run();
        long ms = (System.nanoTime() - t) / 1_000_000;
        System.out.println(what + " " + ms + " ms");
        return ms > 300 && ms < 2000;
    }
}
