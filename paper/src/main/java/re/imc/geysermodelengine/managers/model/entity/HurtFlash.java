package re.imc.geysermodelengine.managers.model.entity;

import java.util.concurrent.TimeUnit;

/** Whether a copy is drawn in its damage tint. */
public final class HurtFlash {

    /**
     * How long a hit is shown when BetterModel does not say when its own tint ends: a little less than the half second
     * after which a mob can be hurt again, so that each hit is a flash of its own.
     */
    static final long HIT_NANOS = TimeUnit.MILLISECONDS.toNanos(400);
    /** A tint whose end is never told goes after this. */
    static final long LONGEST_NANOS = TimeUnit.SECONDS.toNanos(3);

    private record Tint(long end) {
    }

    private volatile Tint tint;

    /** A hit without a known end. */
    public void hit(long now) {
        tint = new Tint(now + HIT_NANOS);
    }

    /** BetterModel tinted the model, or took the tint away. */
    public void set(boolean tinted, long now) {
        tint = tinted ? new Tint(now + LONGEST_NANOS) : null;
    }

    public boolean isActive(long now) {
        Tint current = tint;
        return current != null && now - current.end() < 0;
    }
}
