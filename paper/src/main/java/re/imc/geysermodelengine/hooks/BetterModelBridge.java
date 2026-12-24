package re.imc.geysermodelengine.hooks;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.BukkitModelEventBus;
import kr.toxicity.model.api.event.ModelEvent;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * The parts of BetterModel's API that only some of its versions have. They are looked up once, when the plugin starts;
 * without them the plugin works as with a BetterModel that never had them.
 */
public final class BetterModelBridge {

    private static final String MIRRORED_VIEWERS = "kr.toxicity.model.api.player.MirroredViewers";
    private static final String DAMAGE_TINT_EVENT = "kr.toxicity.model.api.event.DamageTintEvent";

    /** {@code MirroredViewers.set(Predicate)}; null without it. */
    private final @Nullable MethodHandle setMirrored;

    private final @Nullable Class<? extends ModelEvent> tintEvent;
    private final @Nullable MethodHandle tintTracker;
    private final @Nullable MethodHandle tintActive;

    public BetterModelBridge() {
        this(BetterModel.class.getClassLoader(), MIRRORED_VIEWERS, DAMAGE_TINT_EVENT);
    }

    BetterModelBridge(ClassLoader loader, String mirroredViewers, String damageTintEvent) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();

        MethodHandle set = null;
        try {
            Class<?> type = Class.forName(mirroredViewers, false, loader);
            set = lookup.findStatic(type, "set", MethodType.methodType(void.class, Predicate.class));
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        setMirrored = set;

        Class<? extends ModelEvent> event = null;
        MethodHandle tracker = null;
        MethodHandle active = null;
        try {
            event = Class.forName(damageTintEvent, false, loader).asSubclass(ModelEvent.class);
            tracker = lookup.findVirtual(event, "tracker", MethodType.methodType(EntityTracker.class))
                    .asType(MethodType.methodType(EntityTracker.class, ModelEvent.class));
            active = lookup.findVirtual(event, "active", MethodType.methodType(boolean.class))
                    .asType(MethodType.methodType(boolean.class, ModelEvent.class));
        } catch (ReflectiveOperationException | LinkageError | ClassCastException ignored) {
            event = null;
        }
        tintEvent = event;
        tintTracker = tracker;
        tintActive = active;
    }

    /**
     * Tells BetterModel whose models somebody else draws, so that it does not send those players its own displays, which
     * a Bedrock client cannot show.
     *
     * @param viewers who that is, null for nobody
     * @return whether this BetterModel can be told
     */
    public boolean setMirroredViewers(@Nullable Predicate<UUID> viewers) {
        if (setMirrored == null) return false;
        try {
            setMirrored.invokeExact(viewers);
            return true;
        } catch (Throwable err) {
            throw new IllegalStateException("BetterModel did not take the players whose models this plugin draws", err);
        }
    }

    /** Whether BetterModel says when it tints a model, and when the tint ends. */
    public boolean hasDamageTint() {
        return tintEvent != null;
    }

    /** Listens to BetterModel's damage tint: which model, and whether it is tinted now. Only with {@link #hasDamageTint()}. */
    public void onDamageTint(BukkitModelEventBus eventBus, Plugin plugin, BiConsumer<EntityTracker, Boolean> listener) {
        eventBus.subscribe(plugin, tintEvent, event -> {
            EntityTracker tracker;
            boolean active;
            try {
                tracker = (EntityTracker) tintTracker.invokeExact((ModelEvent) event);
                active = (boolean) tintActive.invokeExact((ModelEvent) event);
            } catch (Throwable err) {
                throw new IllegalStateException("Could not read BetterModel's damage tint", err);
            }
            listener.accept(tracker, active);
        });
    }
}
