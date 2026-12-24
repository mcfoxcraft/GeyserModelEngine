package re.imc.geysermodelengine.managers.model.entity;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.BoneTag;
import kr.toxicity.model.api.bone.BoneTags;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.bukkit.platform.BukkitLocation;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.data.renderer.RenderPipeline;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotation;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import re.imc.geysermodelengine.BetterModelStub;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.ConfigManager;
import re.imc.geysermodelengine.packet.entity.PacketEntity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Where a copy stands and which way it faces. */
class BetterModelEntityDataTest {

    static {
        BetterModelStub.install();
        // The entity types' names and numbers come with PacketEvents and are loaded for the server's version.
        PacketEventsAPI<?> packetEvents = mock(PacketEventsAPI.class);
        ServerManager server = mock(ServerManager.class);
        when(server.getVersion()).thenReturn(ServerVersion.V_26_3);
        when(packetEvents.getServerManager()).thenReturn(server);
        when(packetEvents.getSettings()).thenReturn(new PacketEventsSettings());
        PacketEvents.setAPI(packetEvents);
    }

    private static final float HEAD = 90;
    private static final float BODY = 45;

    private final GeyserModelEngine plugin = mock(GeyserModelEngine.class);
    private final BaseEntity mob = mock(BaseEntity.class);
    private final EntityTracker tracker = mock(EntityTracker.class);
    private final RenderPipeline pipeline = mock(RenderPipeline.class);

    private MockedConstruction<PacketEntity> copies;
    private Location spawnedAt;

    @BeforeEach
    void setUp() {
        ConfigManager configManager = mock(ConfigManager.class);
        when(plugin.getConfigManager()).thenReturn(configManager);
        when(mob.location()).thenAnswer(call -> new BukkitLocation(new Location(mock(World.class), 1, 2, 3, HEAD, 0)));
        when(mob.headYaw()).thenReturn(HEAD);
        when(tracker.getPipeline()).thenReturn(pipeline);
        when(tracker.renderer()).thenReturn(new ModelRenderer("guard", ModelRenderer.Type.GENERAL, new LinkedHashMap<>(), Map.of()));
        when(pipeline.getRotation()).thenReturn(new ModelRotation(0, BODY));
        copies = mockConstruction(PacketEntity.class, (copy, context) -> spawnedAt = (Location) context.arguments().get(2));
    }

    @AfterEach
    void tearDown() {
        copies.close();
    }

    @Test
    void theCopyFacesWhereTheModelDoes() {
        BetterModelEntityData data = copyWithBone(Set.of());

        data.teleportToModel();

        assertEquals(BODY, spawnedAt.getYaw());
        verify(data.getEntity()).teleport(argThat(location -> location.getYaw() == BODY));
        verify(data.getEntity(), never()).turnHead(anyFloat());
    }

    @Test
    void aModelNotDrawnYetFacesWhereTheMobDoes() {
        when(pipeline.getRotation()).thenReturn(ModelRotation.INVALID);

        copyWithBone(Set.of());

        assertEquals(HEAD, spawnedAt.getYaw());
    }

    @Test
    void aHeadThatFollowsTheMobsIsTurned() {
        BetterModelEntityData data = copyWithBone(Set.of(BoneTags.HEAD));

        data.teleportToModel();

        verify(data.getEntity()).teleport(any());
        verify(data.getEntity()).turnHead(HEAD);
    }

    private BetterModelEntityData copyWithBone(Set<BoneTag> tags) {
        RenderedBone bone = mock(RenderedBone.class);
        when(bone.name()).thenReturn(new BoneName(tags, "head", "head"));
        when(tracker.bones()).thenReturn(List.of(bone));
        return new BetterModelEntityData(plugin, mob, tracker);
    }
}
