package re.imc.geysermodelengine.util;

import re.imc.geysermodelengine.GeyserModelEngine;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.logging.Level;

/**
 * Logs the failures of a periodic task. Such a task must not throw, because it is never run again then, and must not log
 * every failure either, because it runs many times a second: a failure is logged with its stack trace at most once a
 * minute, and the ones in between are counted.
 *
 * <p>Not thread-safe: for one task, whose runs never overlap.
 */
public final class FailureLog {

    public static final long REPORT_EVERY_NANOS = TimeUnit.MINUTES.toNanos(1);

    private final GeyserModelEngine plugin;
    private final String message;
    private final LongSupplier clock;

    private boolean reported = false;
    private long lastReport;
    private int unreported = 0;

    public FailureLog(GeyserModelEngine plugin, String message) {
        this(plugin, message, System::nanoTime);
    }

    public FailureLog(GeyserModelEngine plugin, String message, LongSupplier clock) {
        this.plugin = plugin;
        this.message = message;
        this.clock = clock;
    }

    public void report(Throwable err) {
        long now = clock.getAsLong();
        if (reported && now - lastReport < REPORT_EVERY_NANOS) {
            unreported++;
            return;
        }

        String more = unreported > 0 ? " (" + unreported + " more failures since the last one logged)" : "";
        plugin.getLogger().log(Level.WARNING, message + more, err);
        reported = true;
        lastReport = now;
        unreported = 0;
    }
}
