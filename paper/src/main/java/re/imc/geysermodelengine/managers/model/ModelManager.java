package re.imc.geysermodelengine.managers.model;

import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.bone.type.Mount;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.modelhandler.BetterModelHandler;
import re.imc.geysermodelengine.managers.model.modelhandler.ModelEngineHandler;
import re.imc.geysermodelengine.managers.model.modelhandler.ModelHandler;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ModelManager {

    private final GeyserModelEngine plugin;

    private ModelHandler modelHandler;

    // Concurrent: the model tasks read it on the scheduler pool while players join and quit.
    private final Set<UUID> playerJoinedCache = ConcurrentHashMap.newKeySet();

    private final ConcurrentHashMap<Integer, Model> modelEntitiesCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Map<Model, EntityData>> entitiesCache = new ConcurrentHashMap<>();

    // BetterModel only: the copies that BetterModel has the model of spawned for a Bedrock player
    private final Set<BetterModelEntityData> watchedCopies = ConcurrentHashMap.newKeySet();

    // MEG ONLY
    private final ConcurrentHashMap<UUID, Pair<ActiveModel, Mount>> driversCache = new ConcurrentHashMap<>();

    public ModelManager(GeyserModelEngine plugin) {
        this.plugin = plugin;

        if (Bukkit.getPluginManager().getPlugin("ModelEngine") != null) {
            this.modelHandler = new ModelEngineHandler(plugin);
            plugin.getLogger().info("Using ModelEngine handler!");
        } else if (Bukkit.getPluginManager().getPlugin("BetterModel") != null) {
            this.modelHandler = new BetterModelHandler(plugin);
            plugin.getLogger().info("Using BetterModel handler!");
        } else {
            plugin.getLogger().severe("No supported model engine found!");
            plugin.getServer().getPluginManager().disablePlugin(plugin);
            return;
        }

        modelHandler.loadListeners();
    }

    public void removeEntities() {
        for (Map<Model, EntityData> entities : entitiesCache.values()) {
            entities.forEach((model, modelEntity) -> modelEntity.getEntity().remove());
        }
    }

    public ModelHandler getModelHandler() {
        return modelHandler;
    }

    public boolean isUsingModelEngine() {
        return modelHandler instanceof ModelEngineHandler;
    }

    /** Has the copy updated many times a second, until nobody on Bedrock has the model any more. */
    public void watch(BetterModelEntityData copy) {
        watchedCopies.add(copy);
    }

    public Set<BetterModelEntityData> getWatchedCopies() {
        return watchedCopies;
    }

    /** Lets go of the copies nobody on Bedrock has any more. */
    public void releaseUnwatchedCopies() {
        for (BetterModelEntityData copy : watchedCopies) {
            if (isWatched(copy)) continue;
            watchedCopies.remove(copy);
            // A spawn that came between the two is not lost: whoever adds one watches the copy after it.
            if (isWatched(copy)) watchedCopies.add(copy);
        }
    }

    private static boolean isWatched(BetterModelEntityData copy) {
        return !copy.getEntity().isDead() && !(copy.getSpawns().isEmpty() && copy.getViewers().isEmpty());
    }

    /**
     * Takes one copy out of the caches, and only that one: a mob can carry other models, and a tracker that replaces
     * this one has an entry of its own.
     */
    public void removeCopy(BetterModelEntityData copy) {
        int id = copy.getEntitySource().id();
        entitiesCache.computeIfPresent(id, (key, models) -> {
            models.values().remove(copy);
            return models.isEmpty() ? null : models;
        });
        modelEntitiesCache.computeIfPresent(id, (key, model) -> model.getEntityData() == copy ? null : model);
        watchedCopies.remove(copy);
    }

    public Set<UUID> getPlayerJoinedCache() {
        return playerJoinedCache;
    }

    public ConcurrentHashMap<Integer, Map<Model, EntityData>> getEntitiesCache() {
        return entitiesCache;
    }

    public ConcurrentHashMap<Integer, Model> getModelEntitiesCache() {
        return modelEntitiesCache;
    }

    public ConcurrentHashMap<UUID, Pair<ActiveModel, Mount>> getDriversCache() {
        return driversCache;
    }
}
