package re.imc.geysermodelengine.managers.model.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HurtFlashTest {

    private final HurtFlash flash = new HurtFlash();

    @Test
    void aHitIsShownForAWhile() {
        assertFalse(flash.isActive(0));

        flash.hit(100);

        assertTrue(flash.isActive(100));
        assertTrue(flash.isActive(100 + HurtFlash.HIT_NANOS - 1));
        assertFalse(flash.isActive(100 + HurtFlash.HIT_NANOS));
    }

    @Test
    void aTintIsShownUntilBetterModelTakesItAway() {
        flash.set(true, 0);
        assertTrue(flash.isActive(HurtFlash.HIT_NANOS * 2));

        flash.set(false, HurtFlash.HIT_NANOS * 2);

        assertFalse(flash.isActive(HurtFlash.HIT_NANOS * 2));
    }

    @Test
    void aTintWhoseEndIsNeverToldGoes() {
        flash.set(true, 0);

        assertFalse(flash.isActive(HurtFlash.LONGEST_NANOS));
    }

    @Test
    void theClockMayWrapAround() {
        flash.hit(Long.MAX_VALUE - 5);

        assertTrue(flash.isActive(Long.MIN_VALUE + 5));
    }
}
