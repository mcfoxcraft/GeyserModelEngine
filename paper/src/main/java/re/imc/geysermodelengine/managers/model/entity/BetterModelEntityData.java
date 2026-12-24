package re.imc.geysermodelengine.managers.model.entity;

import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.google.common.collect.Sets;
import kr.toxicity.model.api.bukkit.platform.BukkitLocation;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.taskshandler.BetterModelTaskHandler;
import re.imc.geysermodelengine.packet.entity.PacketEntity;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BetterModelEntityData implements EntityData {

    private final GeyserModelEngine plugin;

    private final PacketEntity entity;
    private final Set<Player> viewers = Sets.newConcurrentHashSet();
    /** The latest spawn of the model for each Bedrock player BetterModel spawned it for. */
    private final Map<UUID, ModelSpawn> spawns = new ConcurrentHashMap<>();

    private final BaseEntity entitySource;
    private final EntityTracker entityTracker;
    // TODO DummyTracker support

    private final HurtFlash hurtFlash = new HurtFlash();

    private BetterModelTaskHandler entityTask;

    public BetterModelEntityData(GeyserModelEngine plugin, BaseEntity entitySource, EntityTracker entityTracker) {
        this.plugin = plugin;

        this.entitySource = entitySource;
        this.entityTracker = entityTracker;

        this.entity = new PacketEntity(EntityTypes.PIG, viewers, currentLocation());

        runEntityTask();
    }

    @Override
    public void teleportToModel() {
        Location location = currentLocation();
        entity.teleport(location);

        if (plugin.getConfigManager().isDebugLocation()) plugin.getLogger().info(entityTracker.name() + " " + location);
    }

    private Location currentLocation() {
        return ((BukkitLocation) entitySource.location()).source();
    }

    public void runEntityTask() {
        entityTask = new BetterModelTaskHandler(plugin, this);
    }

    @Override
    public PacketEntity getEntity() {
        return entity;
    }

    @Override
    public Set<Player> getViewers() {
        return viewers;
    }

    public Map<UUID, ModelSpawn> getSpawns() {
        return spawns;
    }

    @Override
    public BetterModelTaskHandler getEntityTask() {
        return entityTask;
    }

    @Override
    public Object getModelInstance() {
        return entityTracker;
    }

    public BaseEntity getEntitySource() {
        return entitySource;
    }

    public EntityTracker getEntityTracker() {
        return entityTracker;
    }

    public HurtFlash getHurtFlash() {
        return hurtFlash;
    }
}
