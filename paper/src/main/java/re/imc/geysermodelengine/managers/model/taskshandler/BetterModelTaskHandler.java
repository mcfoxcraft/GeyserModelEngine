package re.imc.geysermodelengine.managers.model.taskshandler;

import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.events.GeyserModelEngineEntityDeathEvent;
import re.imc.geysermodelengine.events.GeyserModelEngineEntitySpawnEvent;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.entity.ModelSpawn;
import re.imc.geysermodelengine.managers.model.propertyhandler.PropertyHandler;
import re.imc.geysermodelengine.packet.entity.PacketEntity;
import re.imc.geysermodelengine.runnables.BetterModelUpdateRunnable;
import re.imc.geysermodelengine.util.CustomEntitySpawnSynchronizer;

import java.awt.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Keeps one copy up to date. It has no timer: {@link BetterModelUpdateRunnable} calls {@link #runAsync()} for the copies
 * somebody on Bedrock can see, and now and then for the others.
 */
public class BetterModelTaskHandler implements TaskHandler {

    /** The animation BetterModel plays on the trackers of a mob that dies ({@code TrackerExtraAnimation.DEATH}). */
    private static final String DEATH_ANIMATION = "death";

    /** Everything a viewer was sent once is sent again this often, for a message that came before its entity. */
    static final long REFRESH_NANOS = TimeUnit.SECONDS.toNanos(5);
    /** BetterModel tells of a spawn before it does it; one that has not happened after this never will. */
    static final long SPAWN_GRACE_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final GeyserModelEngine plugin;

    private final BetterModelEntityData entityData;

    private long lastRefresh = System.nanoTime();

    private float lastScale = -1.0f;
    private Color lastColor = null;

    private boolean removed = false;
    private final TrackerLifetime lifetime = new TrackerLifetime();

    /**
     * Held while players join or leave the copy's viewers, while the copy goes, and while a spawn that waited for the
     * custom entity sync goes out: a spawn then never reaches a player after the destroy packet that took the copy
     * away from them, which no later packet would undo.
     */
    private final Object viewerLock = new Object();
    /** Which of BetterModel's spawns each viewer has the copy for. Guarded by {@link #viewerLock}. */
    private final Map<UUID, ModelSpawn> shown = new HashMap<>();

    private final AnimationSwitches animations;
    private volatile int[] parts;

    public BetterModelTaskHandler(GeyserModelEngine plugin, BetterModelEntityData entityData) {
        this.plugin = plugin;
        this.entityData = entityData;
        this.animations = new AnimationSwitches(entityData.getEntityTracker().renderer().animations().keySet());
    }

    @Override
    public void runAsync() {
        if (entityData.getEntity().isDead()) return;

        BaseEntity entitySource = entityData.getEntitySource();
        EntityTracker entityTracker = entityData.getEntityTracker();
        long now = System.nanoTime();

        // The copy lives as long as the tracker, so it plays BetterModel's death animation, which closes the tracker
        // when it is over (see TrackerLifetime).
        TrackerLifetime.Stage stage = lifetime.update(entityTracker.isClosed(), entitySource.dead() || entityTracker.forRemoval(), () -> deathSeconds(entityTracker), now);
        if (stage == TrackerLifetime.Stage.GONE) {
            remove();
            return;
        }

        if (entityData.getSpawns().isEmpty() && entityData.getViewers().isEmpty()) return;

        synchronized (viewerLock) {
            updateViewers(stage == TrackerLifetime.Stage.LIVING, now);
        }

        Set<Player> viewers = entityData.getViewers();
        if (viewers.isEmpty()) return;

        entityData.teleportToModel();

        PropertyHandler properties = plugin.getEntityTaskManager().getPropertyHandler();
        boolean refresh = now - lastRefresh >= REFRESH_NANOS;
        lastScale = properties.sendScale(entityData, viewers, lastScale, refresh);
        lastColor = properties.sendColor(entityData, viewers, lastColor, refresh);
        properties.updateEntityProperties(entityData, viewers, false);

        if (refresh) {
            lastRefresh = now;
            plugin.getEntityTaskManager().sendHitBoxToAll(entityData);
            properties.updateEntityProperties(entityData, viewers, true);
        }
    }

    /**
     * Shows the copy to the players BetterModel has the model spawned for, and takes it away from the others with a
     * destroy packet, so that it does not stay on their screen. While the mob dies the copy is shown to nobody new.
     * Call with {@link #viewerLock} held.
     */
    private void updateViewers(boolean living, long now) {
        entityData.getSpawns().forEach((uuid, spawn) -> {
            Player player = spawn.getPlayer();
            boolean online = player.isOnline();
            EntityTracker tracker = entityData.getEntityTracker();

            if (online && isTakenOn(uuid) && plugin.getModelManager().getModelHandler().canSee(player, tracker)) {
                ModelSpawn current = shown.get(uuid);
                if (current == spawn) return;
                if (current != null) hideFrom(current);
                if (living) showTo(spawn);
                return;
            }

            ModelSpawn current = shown.get(uuid);
            if (current != null) hideFrom(current);
            // Kept while BetterModel has the model spawned for them: they may only be hidden from it, or have just joined.
            if (!online || (!tracker.isSpawned(uuid) && now - spawn.getTime() >= SPAWN_GRACE_NANOS)) {
                entityData.getSpawns().remove(uuid, spawn);
            }
        });
    }

    private boolean isTakenOn(UUID player) {
        return plugin.getModelManager().getPlayerJoinedCache().contains(player);
    }

    private void showTo(ModelSpawn spawn) {
        shown.put(spawn.getPlayer().getUniqueId(), spawn);
        entityData.getViewers().add(spawn.getPlayer());
        sendEntityData(entityData, spawn.getPlayer(), plugin.getConfigManager().getConfig().getInt("models.spawn-send-delay", 1));

        Bukkit.getPluginManager().callEvent(new GeyserModelEngineEntitySpawnEvent(entityData, false));

        if (plugin.getConfigManager().getConfig().getBoolean("options.debug.spawn")) plugin.getLogger().info("Sending spawn Packet on spawn entity ID: " + entityData.getEntity().getEntityId());
    }

    private void hideFrom(ModelSpawn spawn) {
        Player player = spawn.getPlayer();
        shown.remove(player.getUniqueId(), spawn);
        entityData.getViewers().remove(player);
        if (player.isOnline()) entityData.getEntity().sendEntityDestroyPacket(Collections.singletonList(player));
    }

    /**
     * Takes the copy away from the players it is drawn for and out of the caches. Only this tracker's entry goes: a mob
     * can carry other models, and a tracker that replaces this one keeps its own entry (BetterModel makes it just before
     * it closes this one when the model is made again for the mob, and just after on a reload).
     */
    private void remove() {
        synchronized (viewerLock) {
            removed = true;
            entityData.getEntity().remove();
            shown.clear();
        }

        plugin.getModelManager().removeCopy(entityData);

        Bukkit.getPluginManager().callEvent(new GeyserModelEngineEntityDeathEvent(entityData));
    }

    private static double deathSeconds(EntityTracker tracker) {
        return tracker.renderer().animation(DEATH_ANIMATION).map(BlueprintAnimation::length).orElse(0F);
    }

    @Override
    public void sendEntityData(EntityData entityData, Player player, int delay) {
        long propertiesSendDelay = plugin.getConfigManager().getConfig().getInt("models.properties-send-delay", 1);
        String customIdentifier = plugin.getConfigManager().getNamespace() + ":" + this.entityData.getEntityTracker().name().toLowerCase();

        if (plugin.getConfigManager().getConfig().getBoolean("options.debug.send-data")) plugin.getLogger().info("Setting custom entity data for " + this.entityData.getEntityTracker().name());

        ModelSpawn spawn = shownSpawn(player);
        CustomEntitySpawnSynchronizer.sendAndSpawn(plugin, player, entityData.getEntity().getEntityId(), customIdentifier, delay, () -> {
            // The spawn waited for the custom entity sync: meanwhile the copy may have gone, let go of the player, or
            // been shown to them again, which has a spawn of its own on the way.
            synchronized (viewerLock) {
                if (!isDrawnFor(player, spawn)) return;
                entityData.getEntity().sendSpawnPacket(Collections.singletonList(player));
            }

            plugin.getSchedulerPool().schedule(() -> {
                if (!isDrawnFor(player, spawn)) return;

                PropertyHandler properties = plugin.getEntityTaskManager().getPropertyHandler();
                Set<Player> viewer = Collections.singleton(player);
                properties.sendHitBox(entityData, player);
                properties.sendScale(entityData, viewer, lastScale, true);
                properties.sendColor(entityData, viewer, lastColor, true);
                properties.updateEntityProperties(entityData, viewer, true);
            }, propertiesSendDelay, TimeUnit.MILLISECONDS);
        });
    }

    private ModelSpawn shownSpawn(Player player) {
        synchronized (viewerLock) {
            return shown.get(player.getUniqueId());
        }
    }

    private boolean isDrawnFor(Player player, ModelSpawn spawn) {
        return !entityData.getEntity().isDead() && spawn != null && shownSpawn(player) == spawn;
    }

    /** Nothing of its own to stop: {@link BetterModelUpdateRunnable} runs it. */
    @Override
    public void cancel() {
    }

    public AnimationSwitches getAnimations() {
        return animations;
    }

    /** The visible parts as packed numbers, null when the pack does not ask for them. */
    public int[] getParts() {
        return parts;
    }

    /** @return whether they changed */
    public boolean updateParts(int[] parts) {
        if (Arrays.equals(this.parts, parts)) return false;
        this.parts = parts;
        return true;
    }

    public boolean isRemoved() {
        return removed;
    }
}
