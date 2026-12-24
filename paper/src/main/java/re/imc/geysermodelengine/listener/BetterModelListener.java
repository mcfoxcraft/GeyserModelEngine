package re.imc.geysermodelengine.listener;

import kr.toxicity.model.api.bukkit.BetterModelBukkit;
import kr.toxicity.model.api.bukkit.BukkitModelEventBus;
import kr.toxicity.model.api.bukkit.platform.BukkitPlayer;
import kr.toxicity.model.api.event.CreateEntityTrackerEvent;
import kr.toxicity.model.api.event.ModelSpawnAtPlayerEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.hooks.BetterModelBridge;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.modelhandler.BetterModelHandler;

import java.util.Map;

public class BetterModelListener implements Listener {

    private final GeyserModelEngine plugin;
    private final BetterModelHandler handler;
    private final BetterModelBridge bridge;

    public BetterModelListener(GeyserModelEngine plugin, BetterModelHandler handler, BetterModelBridge bridge) {
        this.plugin = plugin;
        this.handler = handler;
        this.bridge = bridge;

        BukkitModelEventBus eventBus = BetterModelBukkit.platform().eventBus();

        eventBus.subscribe(plugin, CreateEntityTrackerEvent.class, event -> handler.createModel(event.tracker()));
        eventBus.subscribe(plugin, ModelSpawnAtPlayerEvent.class, event -> {
            if (event.getPlayer() instanceof BukkitPlayer player) handler.onModelSpawn(event.getTracker(), player.source());
        });
        if (bridge.hasDamageTint()) {
            bridge.onDamageTint(eventBus, plugin, (tracker, tinted) -> {
                BetterModelEntityData copy = handler.copyOf(tracker);
                if (copy != null) copy.getHurtFlash().set(tinted, System.nanoTime());
            });
        }
    }

    /** The flash of a hit, for a BetterModel that does not tell of its own: on the models it tints, for the same hits. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onModelDamage(EntityDamageEvent event) {
        if (bridge.hasDamageTint()) return;

        Map<Model, EntityData> copies = plugin.getModelManager().getEntitiesCache().get(event.getEntity().getEntityId());
        if (copies == null) return;

        long now = System.nanoTime();
        for (EntityData copy : copies.values()) {
            BetterModelEntityData model = (BetterModelEntityData) copy;
            if (model.getEntityTracker().modifier().damageTint()) model.getHurtFlash().hit(now);
        }
    }
}
