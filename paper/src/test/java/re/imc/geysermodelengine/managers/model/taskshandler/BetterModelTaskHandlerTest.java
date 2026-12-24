package re.imc.geysermodelengine.managers.model.taskshandler;

import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.data.renderer.RenderPipeline;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import re.imc.geysermodelengine.BetterModelStub;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.events.GeyserModelEngineEntityDeathEvent;
import re.imc.geysermodelengine.managers.ConfigManager;
import re.imc.geysermodelengine.managers.model.EntityTaskManager;
import re.imc.geysermodelengine.managers.model.ModelManager;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.entity.ModelSpawn;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.modelhandler.BetterModelHandler;
import re.imc.geysermodelengine.managers.model.propertyhandler.PropertyHandler;
import re.imc.geysermodelengine.packet.entity.PacketEntity;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The Bedrock copy of a BetterModel tracker lives as long as the tracker, through BetterModel's death animation
 *.
 */
class BetterModelTaskHandlerTest {

    static {
        BetterModelStub.install();
    }

    private static final int MOB_ID = 42;

    private final GeyserModelEngine plugin = mock(GeyserModelEngine.class);
    private final EntityTaskManager taskManager = mock(EntityTaskManager.class);
    private final PluginManager pluginManager = mock(PluginManager.class);
    private final PropertyHandler properties = mock(PropertyHandler.class);
    private final ScheduledExecutorService pool = mock(ScheduledExecutorService.class);
    /** What the pool was given to run later: the spawn that waits for the custom entity sync, then its properties. */
    private final List<Runnable> scheduled = new ArrayList<>();

    private Map<Integer, Map<Model, EntityData>> entities;
    private Map<Integer, Model> models;

    private final BaseEntity mob = mock(BaseEntity.class);
    private final EntityTracker tracker = mock(EntityTracker.class);
    private final RenderPipeline pipeline = mock(RenderPipeline.class);
    private final PacketEntity copy = mock(PacketEntity.class);
    private final Set<Player> viewers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, ModelSpawn> spawns = new ConcurrentHashMap<>();
    private final BetterModelEntityData data = mock(BetterModelEntityData.class);
    private final Model model = mock(Model.class);

    private MockedStatic<Bukkit> bukkit;
    private ModelManager modelManager;
    private BetterModelTaskHandler handler;

    @BeforeEach
    void setUp() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
        bukkit.when(Bukkit::getGlobalRegionScheduler).thenReturn(mock(GlobalRegionScheduler.class));

        when(pluginManager.getPlugin("BetterModel")).thenReturn(mock(Plugin.class));
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(plugin.getEntityTaskManager()).thenReturn(taskManager);
        when(taskManager.getPropertyHandler()).thenReturn(properties);
        when(plugin.getSchedulerPool()).thenReturn(pool);
        when(pool.schedule(any(Runnable.class), anyLong(), any(TimeUnit.class))).thenAnswer(call -> {
            scheduled.add(call.getArgument(0));
            return null;
        });
        ConfigManager configManager = mock(ConfigManager.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(plugin.getConfigManager()).thenReturn(configManager);
        when(configManager.getConfig()).thenReturn(config);
        when(config.getInt(anyString(), anyInt())).thenAnswer(call -> call.getArgument(1));
        when(configManager.getNamespace()).thenReturn("modelengine");

        modelManager = new ModelManager(plugin);
        when(plugin.getModelManager()).thenReturn(modelManager);
        entities = modelManager.getEntitiesCache();
        models = modelManager.getModelEntitiesCache();

        // A death animation of 7.2917 s (records, which Mockito cannot mock).
        BlueprintAnimation death = new BlueprintAnimation("death", AnimationIterator.Type.PLAY_ONCE, 7.2917F, false, Map.of(), null, null);
        ModelRenderer renderer = new ModelRenderer("goblin_giant", ModelRenderer.Type.GENERAL, new LinkedHashMap<>(), Map.of("death", death));
        when(mob.id()).thenReturn(MOB_ID);
        when(tracker.renderer()).thenReturn(renderer);
        when(tracker.name()).thenReturn("goblin_giant");
        when(tracker.sourceEntity()).thenReturn(mob);
        when(tracker.getPipeline()).thenReturn(pipeline);
        // Like the real copy, it is dead once removed.
        AtomicBoolean copyRemoved = new AtomicBoolean();
        doAnswer(call -> {
            copyRemoved.set(true);
            return null;
        }).when(copy).remove();
        when(copy.isDead()).thenAnswer(call -> copyRemoved.get());

        when(data.getEntity()).thenReturn(copy);
        when(data.getViewers()).thenReturn(viewers);
        when(data.getSpawns()).thenReturn(spawns);
        when(data.getEntitySource()).thenReturn(mob);
        when(data.getEntityId()).thenReturn(MOB_ID);
        when(data.getEntityTracker()).thenReturn(tracker);
        when(data.getModelInstance()).thenReturn(tracker);
        when(model.getEntityData()).thenReturn(data);

        handler = new BetterModelTaskHandler(plugin, data);
        when(data.getEntityTask()).thenReturn(handler);

        Map<Model, EntityData> mobModels = new ConcurrentHashMap<>();
        mobModels.put(model, data);
        entities.put(MOB_ID, mobModels);
        models.put(MOB_ID, model);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    @Test
    void aCopyWithoutABedrockPlayerDoesNothing() {
        handler.runAsync();

        verify(data, never()).teleportToModel();
        verifyNoInteractions(properties);
        verify(copy, never()).remove();
    }

    @Test
    void aPlayerBetterModelSpawnsTheModelForGetsTheCopy() {
        Player player = joiningViewer();

        assertEquals(Set.of(player), viewers);
        assertTrue(modelManager.getWatchedCopies().contains(data));
        verify(data).teleportToModel();
        verify(properties).updateEntityProperties(data, viewers, false);
    }

    @Test
    void aSpawnThatAnotherPluginStoppedShowsNothing() {
        // BetterModel tells of a spawn before it does it, and lets a plugin cancel it.
        Player player = bedrockPlayer();
        spawnFor(player);
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(false);

        handler.runAsync();

        assertTrue(viewers.isEmpty());
        assertTrue(scheduled.isEmpty());
        assertEquals(1, spawns.size(), "it may still come");
    }

    @Test
    void aJavaPlayerGetsNoCopy() {
        Player java = bedrockPlayer();
        when(java.getClientBrandName()).thenReturn("vanilla");
        spawnFor(java);

        handler.runAsync();

        assertTrue(spawns.isEmpty());
        assertTrue(viewers.isEmpty());
        assertTrue(modelManager.getWatchedCopies().isEmpty());
    }

    @Test
    void aPlayerWhoJustJoinedGetsTheCopyOnceTakenOn() {
        Player player = bedrockPlayer();
        modelManager.getPlayerJoinedCache().clear();
        spawnFor(player);
        handler.runAsync();
        assertTrue(viewers.isEmpty());

        modelManager.getPlayerJoinedCache().add(player.getUniqueId());
        handler.runAsync();

        assertEquals(Set.of(player), viewers);
    }

    @Test
    void aPlayerTheModelIsHiddenFromLosesTheCopyUntilItIsShownAgain() {
        Player player = joiningViewer();
        when(pipeline.isHide(any())).thenReturn(true);
        handler.runAsync();
        assertTrue(viewers.isEmpty());
        verify(copy).sendEntityDestroyPacket(List.of(player));

        when(pipeline.isHide(any())).thenReturn(false);
        handler.runAsync();

        assertEquals(Set.of(player), viewers);
    }

    @Test
    void aPlayerOutOfTheModelsRangeLosesTheCopy() {
        Player player = joiningViewer();
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(false);

        handler.runAsync();

        assertTrue(viewers.isEmpty());
        verify(copy).sendEntityDestroyPacket(List.of(player));
    }

    @Test
    void aModelSpawnedAgainBetweenTwoRunsIsSentAgain() {
        // Out of range and back within 20 ms, or a new world: the client may have dropped the copy.
        Player player = joiningViewer();
        runScheduled();
        scheduled.clear();
        spawnFor(player);

        handler.runAsync();
        runScheduled();

        verify(copy).sendEntityDestroyPacket(List.of(player));
        verify(copy, times(2)).sendSpawnPacket(List.of(player));
        assertEquals(Set.of(player), viewers);
    }

    @Test
    void aSpawnForAViewerLetGoAndTakenBackIsSentOnce() {
        Player player = joiningViewer();
        spawnFor(player);
        handler.runAsync();

        runScheduled(); // both spawns that waited

        verify(copy, times(1)).sendSpawnPacket(List.of(player));
    }

    @Test
    void aKilledMobsCopyStaysWhileBetterModelPlaysItsDeath() {
        joiningViewer();
        when(mob.dead()).thenReturn(true);
        when(tracker.forRemoval()).thenReturn(true);

        handler.runAsync();
        handler.runAsync();

        verify(copy, never()).remove();
        assertSame(data, entities.get(MOB_ID).get(model), "the update task keeps sending its animation");
        verify(data, times(3)).teleportToModel();
        verify(pluginManager, never()).callEvent(isA(GeyserModelEngineEntityDeathEvent.class));
    }

    @Test
    void aMobThatIsDeadBeforeBetterModelMarksItsTrackerKeepsItsCopyToo() {
        // The death event's handlers before BetterModel's: the mob is dead, the tracker not marked yet.
        when(mob.dead()).thenReturn(true);

        handler.runAsync();

        verify(copy, never()).remove();
    }

    @Test
    void theCopyGoesWhenTheDeathAnimationEndsAndClosesTheTracker() {
        joiningViewer();
        when(mob.dead()).thenReturn(true);
        when(tracker.forRemoval()).thenReturn(true);
        handler.runAsync();

        when(tracker.isClosed()).thenReturn(true);
        handler.runAsync();

        verify(copy).remove();
        assertFalse(entities.containsKey(MOB_ID));
        assertFalse(models.containsKey(MOB_ID));
        assertFalse(modelManager.getWatchedCopies().contains(data));
        verify(pluginManager).callEvent(isA(GeyserModelEngineEntityDeathEvent.class));
        assertTrue(handler.isRemoved());
    }

    @Test
    void aTrackerClosedOnALivingMobTakesItsCopyAway() {
        when(tracker.isClosed()).thenReturn(true);

        handler.runAsync();

        verify(copy).remove();
        assertFalse(entities.containsKey(MOB_ID));
    }

    @Test
    void onlyThisTrackersEntryLeavesTheCaches() {
        // Another model on the same mob, or the tracker that replaced this one (a reload), keeps its entry.
        BetterModelEntityData other = mock(BetterModelEntityData.class);
        Model otherModel = mock(Model.class);
        when(otherModel.getEntityData()).thenReturn(other);
        entities.get(MOB_ID).put(otherModel, other);
        models.put(MOB_ID, otherModel);
        when(tracker.isClosed()).thenReturn(true);

        handler.runAsync();

        assertEquals(Map.of(otherModel, other), Map.copyOf(entities.get(MOB_ID)));
        assertSame(otherModel, models.get(MOB_ID));
    }

    @Test
    void aDyingCopyIsShownToNobodyNewAndLeavesThoseWhoCanNoLongerSeeIt() {
        Player watching = joiningViewer();
        Player walkedAway = joiningViewer();
        when(tracker.isSpawned(walkedAway.getUniqueId())).thenReturn(false);
        Player late = bedrockPlayer();
        spawnFor(late);
        when(mob.dead()).thenReturn(true);
        when(tracker.forRemoval()).thenReturn(true);

        handler.runAsync();

        assertEquals(Set.of(watching), Set.copyOf(viewers));
        verify(copy).sendEntityDestroyPacket(List.of(walkedAway));
    }

    @Test
    void aViewerWhoLeftTheServerIsDroppedWithoutAPacket() {
        Player quit = joiningViewer();
        when(quit.isOnline()).thenReturn(false);

        handler.runAsync();

        assertTrue(viewers.isEmpty());
        assertTrue(spawns.isEmpty());
        verify(copy, never()).sendEntityDestroyPacket(any());
    }

    @Test
    void aRemovedCopyIsLeftAlone() {
        joiningViewer();
        when(copy.isDead()).thenReturn(true);

        handler.runAsync();

        verify(data, times(1)).teleportToModel();
    }

    @Test
    void scaleAndColourAreGivenWhatWasSentLast() {
        when(properties.sendScale(any(), any(), anyFloat(), anyBoolean())).thenReturn(1.5F);
        when(properties.sendColor(any(), any(), any(), anyBoolean())).thenReturn(Color.RED);
        joiningViewer();

        handler.runAsync();

        verify(properties).sendScale(data, viewers, 1.5F, false);
        verify(properties).sendColor(data, viewers, Color.RED, false);
        verify(properties, never()).sendScale(any(), any(), anyFloat(), eq(true));
        verify(properties, never()).updateEntityProperties(any(), any(), eq(true));
    }

    @Test
    void aSpawnThatWaitedForTheSyncReachesAPlayerWhoStillSeesTheCopy() {
        Player player = joiningViewer();

        runScheduled();

        verify(copy).sendSpawnPacket(List.of(player));
        verify(properties).sendHitBox(data, player);
        verify(properties).sendScale(eq(data), eq(Set.of(player)), anyFloat(), eq(true));
        verify(properties).sendColor(eq(data), eq(Set.of(player)), any(), eq(true));
        verify(properties).updateEntityProperties(data, Set.of(player), true);
    }

    @Test
    void aSpawnThatWaitedIsNotSentOnceTheTrackerClosed() {
        // The copy went while the spawn waited: nothing would destroy it again.
        joiningViewer();
        when(tracker.isClosed()).thenReturn(true);
        handler.runAsync();

        runScheduled();

        verify(copy).remove();
        verify(copy, never()).sendSpawnPacket(any());
    }

    @Test
    void aSpawnThatWaitedIsNotSentToAViewerTheDyingCopyLetGo() {
        // The mob died and the player went out of sight while the spawn waited: a dying copy never takes them back.
        Player player = joiningViewer();
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(false);
        when(mob.dead()).thenReturn(true);
        handler.runAsync();
        verify(copy).sendEntityDestroyPacket(List.of(player));

        runScheduled();

        assertFalse(viewers.contains(player));
        verify(copy, never()).sendSpawnPacket(any());
    }

    @Test
    void theSpawnsPropertiesAreNotSentToAViewerLetGoInBetween() {
        Player player = joiningViewer();
        scheduled.get(scheduled.size() - 1).run(); // the spawn goes out and schedules its properties
        verify(copy).sendSpawnPacket(List.of(player));
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(false);
        handler.runAsync();

        scheduled.get(scheduled.size() - 1).run();

        verify(properties, never()).sendHitBox(any(), any());
        verify(properties, never()).updateEntityProperties(any(), any(), eq(true));
    }

    @Test
    void aSpawnWaitsWhileTheTaskChangesTheViewers() throws InterruptedException {
        // The spawn runs on another pool thread: it must not go out between the task's check and its destroy packet.
        Player player = joiningViewer();
        Runnable spawn = scheduled.get(scheduled.size() - 1);
        AtomicReference<Thread> spawner = new AtomicReference<>();
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(false);
        doAnswer(call -> {
            // The sync delay elapses while the destroy packet goes out.
            spawner.set(spawnOnAnotherThread(spawn));
            return null;
        }).when(copy).sendEntityDestroyPacket(List.of(player));

        handler.runAsync();
        spawner.get().join(2000);

        verify(copy).sendEntityDestroyPacket(List.of(player));
        verify(copy, never()).sendSpawnPacket(any());
    }

    @Test
    void aSpawnWaitsWhileTheCopyGoes() throws InterruptedException {
        // The tracker closed: the spawn must not go out between the copy's check and its destroy packet.
        joiningViewer();
        Runnable spawn = scheduled.get(scheduled.size() - 1);
        AtomicReference<Thread> spawner = new AtomicReference<>();
        AtomicBoolean gone = new AtomicBoolean();
        when(copy.isDead()).thenAnswer(call -> gone.get());
        doAnswer(call -> {
            // The sync delay elapses while the copy goes.
            spawner.set(spawnOnAnotherThread(spawn));
            // What PacketEntity#remove does: marks itself removed, then sends the viewers the destroy packet.
            gone.set(true);
            copy.sendEntityDestroyPacket(viewers);
            return null;
        }).when(copy).remove();
        when(tracker.isClosed()).thenReturn(true);

        handler.runAsync();
        spawner.get().join(2000);

        verify(copy).remove();
        verify(copy, never()).sendSpawnPacket(any());
    }

    /**
     * Runs the waiting spawn on another thread, as the pool does when its delay elapses, and returns once that
     * thread waits for the copy's lock (or has run, when nothing holds it).
     */
    private static Thread spawnOnAnotherThread(Runnable spawn) {
        Thread thread = new Thread(spawn);
        thread.start();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (thread.getState() != Thread.State.BLOCKED && thread.isAlive() && System.nanoTime() < until) {
            Thread.onSpinWait();
        }
        return thread;
    }

    /** A Bedrock player who joined a while ago. */
    private Player bedrockPlayer() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getClientBrandName()).thenReturn("Geyser");
        when(player.isOnline()).thenReturn(true);
        modelManager.getPlayerJoinedCache().add(player.getUniqueId());
        return player;
    }

    /** BetterModel spawns the model for the player. */
    private void spawnFor(Player player) {
        ((BetterModelHandler) modelManager.getModelHandler()).onModelSpawn(tracker, player);
        when(tracker.isSpawned(player.getUniqueId())).thenReturn(true);
    }

    /** A Bedrock player comes into range and is shown the copy, whose spawn then waits for the custom entity sync. */
    private Player joiningViewer() {
        Player player = bedrockPlayer();
        spawnFor(player);
        handler.runAsync();
        return player;
    }

    /** The sync delay (and the properties delay after it) elapses. */
    private void runScheduled() {
        for (int i = 0; i < scheduled.size(); i++) {
            scheduled.get(i).run();
        }
    }
}
