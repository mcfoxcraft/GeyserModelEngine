package re.imc.geysermodelengine.runnables;

import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.ModelManager;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.util.FailureLog;

import java.util.Map;

/**
 * Updates every BetterModel copy, one after the other. The copies with a Bedrock player in range get every run; all of
 * them get one a second, which lets go of a copy whose tracker was closed. So models nobody on Bedrock can see cost next
 * to nothing, however many there are.
 */
public class BetterModelUpdateRunnable implements Runnable {

    /** Several runs per server tick, so that a position does not wait long for the next one. */
    public static final long PERIOD_MILLIS = 20;
    /** Runs between two walks over all copies. */
    static final int SWEEP_EVERY = 50;

    private final GeyserModelEngine plugin;
    private final FailureLog failures;

    private int run = 0;

    public BetterModelUpdateRunnable(GeyserModelEngine plugin) {
        this.plugin = plugin;
        this.failures = new FailureLog(plugin, "Could not update a model for Bedrock players");
    }

    /** Nothing leaves this method, see {@link FailureLog}. A copy that fails does not hold up the others. */
    @Override
    public void run() {
        try {
            ModelManager models = plugin.getModelManager();

            boolean sweep = ++run >= SWEEP_EVERY;
            if (sweep) {
                run = 0;
                for (Map<Model, EntityData> copies : models.getEntitiesCache().values()) {
                    for (EntityData copy : copies.values()) update(copy);
                }
            } else {
                for (BetterModelEntityData copy : models.getWatchedCopies()) update(copy);
            }

            models.releaseUnwatchedCopies();
        } catch (Throwable err) {
            failures.report(err);
        }
    }

    private void update(EntityData copy) {
        try {
            copy.getEntityTask().runAsync();
        } catch (Throwable err) {
            failures.report(err);
        }
    }
}
