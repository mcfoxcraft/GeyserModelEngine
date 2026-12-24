package re.imc.geysermodelengine.runnables;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import re.imc.geysermodelengine.BetterModelStub;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.ModelManager;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.ModelSpawn;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.taskshandler.BetterModelTaskHandler;
import re.imc.geysermodelengine.packet.entity.PacketEntity;

import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** One task for all BetterModel copies: often for those somebody on Bedrock sees, once a second for the others. */
class BetterModelUpdateRunnableTest {

    static {
        BetterModelStub.install();
    }

    private static final int SECOND = BetterModelUpdateRunnable.SWEEP_EVERY;

    private final GeyserModelEngine plugin = mock(GeyserModelEngine.class);
    private final Logger logger = Logger.getAnonymousLogger();

    private MockedStatic<Bukkit> bukkit;
    private ModelManager models;
    private BetterModelUpdateRunnable task;
    private int logged = 0;

    @BeforeEach
    void setUp() {
        logger.setUseParentHandlers(false);
        when(plugin.getLogger()).thenReturn(logger);
        PluginManager pluginManager = mock(PluginManager.class);
        when(pluginManager.getPlugin("BetterModel")).thenReturn(mock(Plugin.class));
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);

        models = new ModelManager(plugin);
        when(plugin.getModelManager()).thenReturn(models);
        task = new BetterModelUpdateRunnable(plugin);

        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                logged++;
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    @Test
    void aSecondCostsOneUpdateForACopyNobodySees() {
        BetterModelEntityData unseen = copy(1);
        BetterModelEntityData seen = copy(2);
        spawnFor(seen);

        for (int i = 0; i < SECOND; i++) task.run();

        verify(unseen.getEntityTask(), times(1)).runAsync();
        verify(seen.getEntityTask(), times(SECOND)).runAsync();
    }

    @Test
    void aCopyTheLastPlayerLeftIsNotUpdatedOftenAnyMore() {
        BetterModelEntityData copy = copy(1);
        spawnFor(copy);
        task.run();
        copy.getSpawns().clear();

        task.run();

        assertTrue(models.getWatchedCopies().isEmpty());
    }

    @Test
    void aCopyThatFailsDoesNotHoldUpTheOthersOrFloodTheLog() {
        BetterModelEntityData failing = copy(1);
        BetterModelEntityData working = copy(2);
        spawnFor(failing);
        spawnFor(working);
        BetterModelTaskHandler failingTask = failing.getEntityTask();
        doThrow(new IllegalStateException()).when(failingTask).runAsync();

        for (int i = 0; i < SECOND; i++) task.run();

        verify(working.getEntityTask(), times(SECOND)).runAsync();
        assertEquals(1, logged);
    }

    private BetterModelEntityData copy(int mob) {
        BetterModelEntityData copy = mock(BetterModelEntityData.class);
        when(copy.getEntity()).thenReturn(mock(PacketEntity.class));
        when(copy.getEntityTask()).thenReturn(mock(BetterModelTaskHandler.class));
        when(copy.getSpawns()).thenReturn(new ConcurrentHashMap<>());
        when(copy.getViewers()).thenReturn(new HashSet<>());
        models.getEntitiesCache().put(mob, new ConcurrentHashMap<>(Map.of(mock(Model.class), copy)));
        return copy;
    }

    private void spawnFor(BetterModelEntityData copy) {
        copy.getSpawns().put(UUID.randomUUID(), new ModelSpawn(mock(Player.class), 0));
        models.watch(copy);
    }
}
