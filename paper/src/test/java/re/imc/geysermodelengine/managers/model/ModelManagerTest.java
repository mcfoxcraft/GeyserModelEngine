package re.imc.geysermodelengine.managers.model;

import kr.toxicity.model.api.entity.BaseEntity;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.model.Model;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class ModelManagerTest {

    @Test
    void theJoinedBedrockPlayersCanBeReadWhileTheyChange() {
        // The model and mount tasks read this set on the scheduler pool while players join and quit on the server's
        // threads: a plain HashSet answers false for a player in it while it grows, or throws while it is walked.
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            Set<UUID> joined = new ModelManager(mock(GeyserModelEngine.class, RETURNS_DEEP_STUBS)).getPlayerJoinedCache();
            joined.add(UUID.randomUUID());
            joined.add(UUID.randomUUID());

            Iterator<UUID> reading = joined.iterator();
            reading.next();
            joined.add(UUID.randomUUID());

            assertDoesNotThrow(() -> reading.forEachRemaining(uuid -> { }));
        }
    }

    @Test
    void theCopyOfAMobThatChangedWorldsIsTakenOut() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            ModelManager manager = new ModelManager(mock(GeyserModelEngine.class, RETURNS_DEEP_STUBS));
            BaseEntity mob = mock(BaseEntity.class);
            when(mob.id()).thenReturn(43); // the mob has a new id there
            BetterModelEntityData copy = mock(BetterModelEntityData.class);
            when(copy.getEntitySource()).thenReturn(mob);
            when(copy.getEntityId()).thenReturn(42);
            Model model = mock(Model.class);
            when(model.getEntityData()).thenReturn(copy);
            manager.getEntitiesCache().put(42, new ConcurrentHashMap<>(Map.of(model, copy)));
            manager.getModelEntitiesCache().put(42, model);

            manager.removeCopy(copy);

            assertTrue(manager.getEntitiesCache().isEmpty());
            assertTrue(manager.getModelEntitiesCache().isEmpty());
        }
    }
}
