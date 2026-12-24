package re.imc.geysermodelengine.hooks;

import kr.toxicity.model.api.bukkit.BukkitModelEventBus;
import kr.toxicity.model.api.event.ModelEvent;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import re.imc.geysermodelengine.BetterModelStub;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** The parts of BetterModel that only some versions have. The one the tests run with has none of them. */
class BetterModelBridgeTest {

    static {
        BetterModelStub.install();
    }

    /** Stand-ins with the shape of BetterModel's own. */
    public static final class Mirrored {
        static Predicate<UUID> viewers;

        public static void set(Predicate<UUID> predicate) {
            viewers = predicate;
        }
    }

    public record Tint(EntityTracker tracker, boolean active) implements ModelEvent {
    }

    private final BetterModelBridge newer = new BetterModelBridge(getClass().getClassLoader(), Mirrored.class.getName(), Tint.class.getName());

    @AfterEach
    void tearDown() {
        Mirrored.viewers = null;
    }

    @Test
    void aBetterModelWithoutThemIsLeftAlone() {
        BetterModelBridge older = new BetterModelBridge();

        assertFalse(older.setMirroredViewers(uuid -> true));
        assertFalse(older.setMirroredViewers(null));
        assertFalse(older.hasDamageTint());
    }

    @Test
    void theViewersAreSetAndCleared() {
        Predicate<UUID> bedrock = uuid -> true;

        assertTrue(newer.setMirroredViewers(bedrock));
        assertSame(bedrock, Mirrored.viewers);
        assertTrue(newer.setMirroredViewers(null));
        assertNull(Mirrored.viewers);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theTintIsRead() {
        BukkitModelEventBus eventBus = mock(BukkitModelEventBus.class);
        Plugin plugin = mock(Plugin.class);
        EntityTracker tracker = mock(EntityTracker.class);
        List<Object> told = new ArrayList<>();

        assertTrue(newer.hasDamageTint());
        newer.onDamageTint(eventBus, plugin, (model, tinted) -> told.addAll(List.of(model, tinted)));
        ArgumentCaptor<Consumer> listener = ArgumentCaptor.forClass(Consumer.class);
        verify(eventBus).subscribe(eq(plugin), (Class) eq(Tint.class), listener.capture());
        listener.getValue().accept(new Tint(tracker, true));
        listener.getValue().accept(new Tint(tracker, false));

        assertEquals(List.of(tracker, true, tracker, false), told);
    }

    @Test
    void anEventOfAnotherShapeCountsAsNone() {
        assertFalse(new BetterModelBridge(getClass().getClassLoader(), String.class.getName(), String.class.getName()).hasDamageTint());
        assertFalse(new BetterModelBridge(getClass().getClassLoader(), String.class.getName(), String.class.getName()).setMirroredViewers(null));
    }
}
