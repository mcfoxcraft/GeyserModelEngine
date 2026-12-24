package re.imc.geysermodelengine.managers.model.modelhandler;

import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import kr.toxicity.model.api.tracker.Tracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.hooks.BetterModelBridge;
import re.imc.geysermodelengine.listener.BetterModelListener;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.entity.ModelSpawn;
import re.imc.geysermodelengine.managers.model.model.BetterModelModel;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.propertyhandler.PropertyHandler;
import re.imc.geysermodelengine.util.BedrockUtils;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public class BetterModelHandler implements ModelHandler {

    private final GeyserModelEngine plugin;
    private final BetterModelBridge bridge;

    public BetterModelHandler(GeyserModelEngine plugin) {
        this.plugin = plugin;
        this.bridge = new BetterModelBridge();
    }

    @Override
    public void createModel(Object... objects) {
        EntityTracker entityTracker = (EntityTracker) objects[0];
        BaseEntity entitySource = entityTracker.sourceEntity();

        if (copyOf(entityTracker) != null) return; // this tracker has its copy already

        // A copy of the same model on this mob does not stop this one: BetterModel keeps one tracker per model on a
        // mob and closes the one a new tracker replaces (right after this event when the model is made again, before
        // it on a reload), and a copy goes once its tracker is closed.
        PropertyHandler propertyHandler = plugin.getEntityTaskManager().getPropertyHandler();
        BetterModelEntityData entityData = new BetterModelEntityData(plugin, entitySource, entityTracker);
        int entityID = entityData.getEntityId();

        Model model = new BetterModelModel(entityTracker, this, entityData, propertyHandler);

        // Concurrent: the update tasks walk these maps while a copy that goes takes itself out of them.
        plugin.getModelManager().getEntitiesCache().compute(entityID, (id, models) -> {
            Map<Model, EntityData> map = models != null ? models : new ConcurrentHashMap<>();
            map.put(model, entityData);
            return map;
        });
        plugin.getModelManager().getModelEntitiesCache().put(entityID, model);

        if (plugin.getConfigManager().getConfig().getBoolean("options.debug.spawn")) plugin.getLogger().info("Creating model for " + model.getName());
    }

    /** The copy of this very tracker, null without one. */
    public BetterModelEntityData copyOf(EntityTracker tracker) {
        Map<Model, EntityData> copies = plugin.getModelManager().getEntitiesCache().get(tracker.sourceEntity().id());
        if (copies == null) return null;
        for (EntityData copy : copies.values()) {
            if (copy.getModelInstance() == tracker) return (BetterModelEntityData) copy;
        }
        return null;
    }

    /**
     * BetterModel spawns a model for a player, or is about to: another plugin can still stop it, so the copy is shown
     * once the update task finds the model spawned. This way a Bedrock player gets a model when and where a Java player
     * does, and only if they may see it.
     */
    public void onModelSpawn(Tracker tracker, Player player) {
        if (!(tracker instanceof EntityTracker entityTracker) || !BedrockUtils.isBedrockPlayer(player)) return;

        BetterModelEntityData copy = copyOf(entityTracker);
        if (copy == null) return;

        copy.getSpawns().put(player.getUniqueId(), new ModelSpawn(player, System.nanoTime()));
        plugin.getModelManager().watch(copy);
    }

    /** The models that were there before this plugin: when it is loaded into a running server. */
    @Override
    public void adoptModels() {
        for (EntityTrackerRegistry registry : EntityTrackerRegistry.registries()) {
            for (EntityTracker tracker : registry.trackers()) {
                createModel(tracker);
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (tracker.isSpawned(player.getUniqueId())) onModelSpawn(tracker, player);
                }
            }
        }
    }

    @Override
    public void processEntities(Entity entity) {
        // Every tracker is told of when it is made, also the one of a mob that comes with its chunk.
    }

    /** Bedrock players get the models from this plugin, so BetterModel need not send them its own displays. */
    @Override
    public void takeOverViewers(Predicate<UUID> bedrockPlayers) {
        if (bridge.setMirroredViewers(bedrockPlayers)) {
            plugin.getLogger().info("BetterModel leaves its models to this plugin for Bedrock players.");
        }
    }

    @Override
    public void unload() {
        bridge.setMirroredViewers(null);
    }

    @Override
    public void loadListeners() {
        Bukkit.getPluginManager().registerEvents(new BetterModelListener(plugin, this, bridge), plugin);
    }

    @Override
    public boolean canSee(Player player, Object model) {
        Tracker tracker = (Tracker) model;
        return tracker.isSpawned(player.getUniqueId()) && !tracker.getPipeline().isHide(BukkitAdapter.adapt(player));
    }
}
