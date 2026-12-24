package re.imc.geysermodelengine.runnables;

import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.util.FailureLog;

import java.util.Map;
import java.util.function.LongSupplier;

/** Sends the animations of the ModelEngine copies; the BetterModel ones have {@link BetterModelUpdateRunnable}. */
public class UpdateTaskRunnable implements Runnable {

    private final GeyserModelEngine plugin;
    private final FailureLog failures;

    public UpdateTaskRunnable(GeyserModelEngine plugin) {
        this(plugin, System::nanoTime);
    }

    UpdateTaskRunnable(GeyserModelEngine plugin, LongSupplier clock) {
        this.plugin = plugin;
        this.failures = new FailureLog(plugin, "Could not update the animations of a model for Bedrock players", clock);
    }

    /** Nothing leaves this method, see {@link FailureLog}. A copy that fails does not hold up the others. */
    @Override
    public void run() {
        try {
            for (Map<Model, EntityData> models : plugin.getModelManager().getEntitiesCache().values()) {
                for (EntityData entityData : models.values()) {
                    try {
                        if (entityData.getViewers().isEmpty()) continue;
                        plugin.getEntityTaskManager().getPropertyHandler().updateEntityProperties(entityData, entityData.getViewers(), false);
                    } catch (Throwable err) {
                        failures.report(err);
                    }
                }
            }
        } catch (Throwable err) {
            failures.report(err);
        }
    }
}
