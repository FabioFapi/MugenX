package android.os;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Runs posted work on one shared background thread (there is no Android main thread). */
public class Handler {
    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "extension-handler");
        thread.setDaemon(true);
        return thread;
    });

    public Handler() {
    }

    public Handler(Looper looper) {
    }

    public boolean post(Runnable r) {
        EXECUTOR.execute(r);
        return true;
    }

    public boolean postDelayed(Runnable r, long delayMillis) {
        EXECUTOR.schedule(r, delayMillis, TimeUnit.MILLISECONDS);
        return true;
    }
}
