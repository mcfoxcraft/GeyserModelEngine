package re.imc.geysermodelengine.managers.model.taskshandler;

import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.RunningAnimation;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * The animations of one copy as Bedrock plays them: a switch per animation, which the client plays for as long as it
 * is on. The switches are packed into whole numbers, {@link #PER_NUMBER} each, in the order of the animations' names;
 * the resource pack reads them the same way.
 *
 * <p>An animation that starts again while it runs would leave its switch on, and the client would play it only once.
 * Its switch goes off for {@link #GAP_NANOS} then. BetterModel gives a bone a new {@link RunningAnimation} each time an
 * animation is started, which is how a new start is told from an animation that goes on.
 *
 * <p>Not thread-safe, except {@link #packed()}: one task updates it.
 */
public final class AnimationSwitches {

    static final int PER_NUMBER = 24;

    /** How long a switch stays on after the last bone let go of its animation. */
    static final long HOLD_NANOS = TimeUnit.MILLISECONDS.toNanos(30);
    /** How long a switch stays off at least: two client ticks, so that the client notices. */
    static final long GAP_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

    private static final class Switch {
        private boolean on;
        private long changed;
        private boolean everOn;
        private long lastRunning;
    }

    private final String[] names;
    private final Switch[] switches;
    private final Map<String, Integer> indexes = new HashMap<>();

    /** The latest animation each bone ran that is not a loop. */
    private RunningAnimation[] lastPlayed = new RunningAnimation[0];

    private volatile int[] packed;

    public AnimationSwitches(Collection<String> animations) {
        names = animations.stream().sorted().toArray(String[]::new);
        switches = new Switch[names.length];
        for (int i = 0; i < names.length; i++) {
            switches[i] = new Switch();
            indexes.put(names[i], i);
        }
    }

    /**
     * @param running what each bone runs now, null for a bone at rest; always the same bones in the same order
     * @param now {@link System#nanoTime()}
     * @return whether a switch changed since the last call; always true on the first one
     */
    public boolean update(RunningAnimation[] running, long now) {
        if (lastPlayed.length != running.length) lastPlayed = Arrays.copyOf(lastPlayed, running.length);

        boolean[] runs = new boolean[names.length];
        boolean[] restarts = new boolean[names.length];
        for (int bone = 0; bone < running.length; bone++) {
            RunningAnimation animation = running[bone];
            if (animation == null) continue;
            Integer index = indexes.get(animation.name());
            if (index == null) continue;

            runs[index] = true;
            // A loop that is started again looks the same as one that goes on: a gap would only make it twitch.
            if (animation.type() == AnimationIterator.Type.LOOP) continue;
            RunningAnimation before = lastPlayed[bone];
            if (before != null && before != animation && before.name().equals(animation.name())) restarts[index] = true;
            lastPlayed[bone] = animation;
        }

        for (int i = 0; i < names.length; i++) {
            Switch s = switches[i];
            if (runs[i]) s.lastRunning = now;

            if (s.on) {
                if (restarts[i]) {
                    change(s, false, now);
                } else if (!runs[i] && now - s.lastRunning >= HOLD_NANOS) {
                    change(s, false, now);
                    forget(names[i]);
                }
            } else if (runs[i] && (!s.everOn || now - s.changed >= GAP_NANOS)) {
                change(s, true, now);
            }
        }

        int[] result = pack();
        if (Arrays.equals(result, packed)) return false;
        packed = result;
        return true;
    }

    /** The animation is over: whatever a bone runs of it next is one new start, whichever bone shows it first. */
    private void forget(String name) {
        for (int bone = 0; bone < lastPlayed.length; bone++) {
            if (lastPlayed[bone] != null && lastPlayed[bone].name().equals(name)) lastPlayed[bone] = null;
        }
    }

    private static void change(Switch s, boolean on, long now) {
        s.on = on;
        s.changed = now;
        if (on) s.everOn = true;
    }

    private int[] pack() {
        int[] result = new int[(names.length + PER_NUMBER - 1) / PER_NUMBER];
        for (int i = 0; i < names.length; i++) {
            if (switches[i].on) result[i / PER_NUMBER] |= 1 << (i % PER_NUMBER);
        }
        return result;
    }

    /** The switches as last updated, null before the first time. */
    public int[] packed() {
        return packed;
    }

    /** The names of the animations that are on, for the log. */
    @Override
    public String toString() {
        String[] on = new String[names.length];
        for (int i = 0; i < names.length; i++) {
            if (switches[i].on) on[i] = names[i];
        }
        return Arrays.stream(on).filter(Objects::nonNull).toList().toString();
    }
}
