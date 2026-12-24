package re.imc.geysermodelengine.managers.model.taskshandler;

import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.RunningAnimation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which animations Bedrock is told to play, from what BetterModel's bones run. */
class AnimationSwitchesTest {

    private static final int ATTACK = 1;
    private static final int IDLE = 1 << 1;
    private static final int WALK = 1 << 2;

    /** The update task's period. */
    private static final long STEP = TimeUnit.MILLISECONDS.toNanos(20);

    private final AnimationSwitches switches = new AnimationSwitches(List.of("walk", "attack", "idle"));
    // System.nanoTime() can be anything, also negative.
    private long now = -5 * STEP;

    @Test
    void anAnimationIsOnWhileABoneRunsIt() {
        assertEquals(IDLE, step(loop("idle"), null));
        assertEquals(IDLE | ATTACK, step(loop("idle"), once("attack")));
        assertEquals(IDLE | ATTACK, step(loop("idle"), null), "held for one moment more");
        step(loop("idle"), null);
        assertEquals(IDLE, step(loop("idle"), null));
    }

    @Test
    void anAttackStartedAgainWhileItRunsGoesOffForTwoClientTicks() {
        assertEquals(ATTACK, step(once("attack")));
        RunningAnimation second = once("attack");

        long off = now + STEP;
        assertEquals(0, step(second));
        while (now + STEP < off + AnimationSwitches.GAP_NANOS) assertEquals(0, step(second));

        assertEquals(ATTACK, step(second));
        for (int i = 0; i < 20; i++) assertEquals(ATTACK, step(second), "once for each start");
    }

    @Test
    void anAttackThatGoesOnIsLeftOn() {
        RunningAnimation attack = once("attack");
        for (int i = 0; i < 50; i++) assertEquals(ATTACK, step(attack, attack));
    }

    @Test
    void bonesThatTurnToTheNewStartOneAfterTheOtherMakeOneGap() {
        // BetterModel changes the bones one by one while this is read.
        RunningAnimation first = once("attack");
        step(first, first);

        assertEquals(0, step(once("attack"), first));
        RunningAnimation second = once("attack");
        for (int i = 0; i < 4; i++) assertEquals(0, step(second, once("attack")));
        assertEquals(ATTACK, step(second, second));
    }

    @Test
    void anAttackStartedAgainRightAfterItEndedIsSeenToo() {
        step(once("attack"));

        assertEquals(0, step(once("attack")), "the switch was still on");
    }

    @Test
    void aLaterAttackThatBonesShowOneAfterTheOtherIsNotCut() {
        RunningAnimation first = once("attack");
        step(first, first);
        RunningAnimation walk = loop("walk");
        for (int i = 0; i < 50; i++) step(walk, walk);

        RunningAnimation second = once("attack");
        assertEquals(WALK | ATTACK, step(second, walk));
        assertEquals(WALK | ATTACK, step(second, second), "the other bone's last attack is long over");
        for (int i = 0; i < 20; i++) assertEquals(ATTACK, step(second, second) & ATTACK);
    }

    @Test
    void aStartDuringTheGapWaitsForItsEnd() {
        step(once("attack"));
        step(once("attack"));
        step(once("attack"));
        for (int i = 0; i < 3; i++) step(once("attack"));

        assertEquals(ATTACK, step(once("attack")));
    }

    @Test
    void aLoopStartedAgainGoesOn() {
        step(loop("walk"));

        assertEquals(WALK, step(loop("walk")));
    }

    @Test
    void aWalkUnderAnAttackKeepsBothOn() {
        // Legs walk while the arms attack; the resource pack layers them.
        assertEquals(WALK | ATTACK, step(loop("walk"), once("attack")));
    }

    @Test
    void aBoneThatEndsNothingKnownChangesNothing() {
        assertEquals(0, step(once("wave")));
    }

    @Test
    void onlyAChangeIsReported() {
        RunningAnimation idle = loop("idle");
        assertTrue(switches.update(new RunningAnimation[]{null}, now), "the first time, also with nothing on");
        assertFalse(switches.update(new RunningAnimation[]{null}, now += STEP));
        assertTrue(switches.update(new RunningAnimation[]{idle}, now += STEP));
        assertFalse(switches.update(new RunningAnimation[]{idle}, now += STEP));
    }

    @Test
    void aWholeNumberHolds24Animations() {
        List<String> names = IntStream.range(0, 30).mapToObj("a%02d"::formatted).toList();
        AnimationSwitches many = new AnimationSwitches(names);

        many.update(new RunningAnimation[]{loop("a23"), loop("a24"), loop("a29")}, 0);

        assertArrayEquals(new int[]{1 << 23, 1 | 1 << 5}, many.packed());
    }

    @Test
    void aModelWithoutAnimationsHasNoNumbers() {
        AnimationSwitches none = new AnimationSwitches(List.of());

        none.update(new RunningAnimation[]{null}, 0);

        assertArrayEquals(new int[0], none.packed());
    }

    private int step(RunningAnimation... bones) {
        switches.update(bones, now += STEP);
        return switches.packed()[0];
    }

    private static RunningAnimation once(String name) {
        return new RunningAnimation(name, AnimationIterator.Type.PLAY_ONCE);
    }

    private static RunningAnimation loop(String name) {
        return new RunningAnimation(name, AnimationIterator.Type.LOOP);
    }
}
