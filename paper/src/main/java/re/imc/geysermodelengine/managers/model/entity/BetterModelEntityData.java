package re.imc.geysermodelengine.managers.model.entity;

import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.google.common.collect.Sets;
import kr.toxicity.model.api.bone.BoneTags;
import kr.toxicity.model.api.bukkit.platform.BukkitLocation;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotation;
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
    /** What the copy is found under. The mob's own id is another one once it has changed worlds. */
    private final int entityId;
    private final EntityTracker entityTracker;
    // TODO DummyTracker support

    /** Whether a bone turns with the mob's head: only then does the client need to know where it looks. */
    private final boolean turnsHead;

    private final HurtFlash hurtFlash = new HurtFlash();

    private BetterModelTaskHandler entityTask;

    public BetterModelEntityData(GeyserModelEngine plugin, BaseEntity entitySource, EntityTracker entityTracker) {
        this.plugin = plugin;

        this.entitySource = entitySource;
        this.entityId = entitySource.id();
        this.entityTracker = entityTracker;
        this.turnsHead = entityTracker.bones().stream().anyMatch(bone -> bone.name().tagged(BoneTags.HEAD, BoneTags.HEAD_WITH_CHILDREN));

        this.entity = new PacketEntity(EntityTypes.PIG, viewers, currentLocation());

        runEntityTask();
    }

    @Override
    public void teleportToModel() {
        Location location = currentLocation();
        entity.teleport(location);
        if (turnsHead) entity.turnHead(entitySource.headYaw());

        if (plugin.getConfigManager().isDebugLocation()) plugin.getLogger().info(entityTracker.name() + " " + location);
    }

    /** Where the mob is, turned the way BetterModel draws the model: a mob's own yaw is that of its head. */
    private Location currentLocation() {
        Location location = ((BukkitLocation) entitySource.location()).source();
        ModelRotation rotation = entityTracker.getPipeline().getRotation();
        // INVALID until BetterModel has drawn the model for the first time.
        if (rotation != ModelRotation.INVALID) location.setYaw(rotation.y());
        return location;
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

    public int getEntityId() {
        return entityId;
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
