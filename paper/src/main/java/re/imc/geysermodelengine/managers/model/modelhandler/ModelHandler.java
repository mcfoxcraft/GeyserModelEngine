package re.imc.geysermodelengine.managers.model.modelhandler;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.function.Predicate;

public interface ModelHandler {

    /**
     * Creates the model from the required Model Engine
     * @param objects Processes the required objects
     */
    void createModel(Object... objects);

    /**
     * Processes entities into createModel()
     * @param entity Registers bukkit entities
     */
    void processEntities(Entity entity);

    /**
     * Loads the required listeners
     */
    void loadListeners();

    /**
     * Takes on the models that were there before this plugin
     */
    default void adoptModels() {
    }

    /**
     * Tells the model plugin which players get their models from this one
     * @param bedrockPlayers Knows them, also before they have joined
     */
    default void takeOverViewers(Predicate<UUID> bedrockPlayers) {
    }

    /**
     * Undoes what this plugin told the model plugin
     */
    default void unload() {
    }

    default boolean canSee(Player player, Object model) {
        return true;
    }
}
