package re.imc.geysermodelengine.managers.model.modelhandler;

import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import re.imc.geysermodelengine.BetterModelStub;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.hooks.BetterModelBridge;
import re.imc.geysermodelengine.listener.BetterModelListener;
import re.imc.geysermodelengine.managers.ConfigManager;
import re.imc.geysermodelengine.managers.model.EntityTaskManager;
import re.imc.geysermodelengine.managers.model.ModelManager;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.entity.HurtFlash;
import re.imc.geysermodelengine.managers.model.model.Model;
import re.imc.geysermodelengine.managers.model.propertyhandler.PropertyHandler;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

/**
 * A new tracker of a model a mob already has a copy of gets its own copy: BetterModel closes the tracker it
 * replaces, and that one's copy goes then.
 */
class BetterModelHandlerTest {

    static {
        BetterModelStub.install();
    }

    private static final int MOB_ID = 42;

    private final GeyserModelEngine plugin = mock(GeyserModelEngine.class);
    private final ConcurrentHashMap<Integer, Map<Model, EntityData>> entities = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Model> models = new ConcurrentHashMap<>();
    private final BaseEntity mob = mock(BaseEntity.class);

    private MockedConstruction<BetterModelEntityData> copies;
    private BetterModelHandler handler;

    @BeforeEach
    void setUp() {
        ModelManager modelManager = mock(ModelManager.class);
        EntityTaskManager taskManager = mock(EntityTaskManager.class);
        ConfigManager configManager = mock(ConfigManager.class);
        when(plugin.getModelManager()).thenReturn(modelManager);
        when(modelManager.getEntitiesCache()).thenReturn(entities);
        when(modelManager.getModelEntitiesCache()).thenReturn(models);
        when(plugin.getEntityTaskManager()).thenReturn(taskManager);
        when(taskManager.getPropertyHandler()).thenReturn(mock(PropertyHandler.class));
        when(plugin.getConfigManager()).thenReturn(configManager);
        when(configManager.getConfig()).thenReturn(mock(FileConfiguration.class));
        when(mob.id()).thenReturn(MOB_ID);

        // A copy starts its task and its packet entity when made: stand-ins that answer for their tracker.
        copies = mockConstruction(BetterModelEntityData.class,
                (copy, context) -> {
                    when(copy.getModelInstance()).thenReturn(context.arguments().get(2));
                    when(copy.getEntityId()).thenReturn(MOB_ID);
                });
        handler = new BetterModelHandler(plugin);
    }

    @AfterEach
    void tearDown() {
        copies.close();
    }

    private EntityTracker tracker(String name) {
        EntityTracker tracker = mock(EntityTracker.class);
        when(tracker.name()).thenReturn(name);
        when(tracker.sourceEntity()).thenReturn(mob);
        when(tracker.modifier()).thenReturn(TrackerModifier.DEFAULT);
        return tracker;
    }

    @Test
    void aTrackerGetsACopy() {
        EntityTracker tracker = tracker("goblin_giant");

        handler.createModel(tracker);

        assertEquals(1, copies.constructed().size());
        EntityData copy = copies.constructed().get(0);
        assertEquals(List.of(copy), List.copyOf(entities.get(MOB_ID).values()));
        assertSame(copy, models.get(MOB_ID).getEntityData());
        assertInstanceOf(ConcurrentHashMap.class, entities.get(MOB_ID));
    }

    @Test
    void aNewTrackerOfTheSameModelGetsItsOwnCopy() {
        // A reload closes the mob's tracker and makes a new one; the old copy has not gone yet.
        handler.createModel(tracker("goblin_giant"));
        EntityTracker replacement = tracker("goblin_giant");

        handler.createModel(replacement);

        assertEquals(2, copies.constructed().size());
        EntityData newCopy = copies.constructed().get(1);
        assertEquals(2, entities.get(MOB_ID).size());
        assertSame(newCopy, models.get(MOB_ID).getEntityData());
        assertSame(replacement, newCopy.getModelInstance());
    }

    @Test
    void theSameTrackerTwiceGetsOneCopy() {
        EntityTracker tracker = tracker("goblin_giant");

        handler.createModel(tracker);
        handler.createModel(tracker);

        assertEquals(1, copies.constructed().size());
        assertEquals(1, entities.get(MOB_ID).size());
    }

    @Test
    void aHitFlashesEveryModelOfTheMobButNotOneBetterModelDoesNotTint() {
        HurtFlash first = copyWithFlash(tracker("body"));
        HurtFlash second = copyWithFlash(tracker("armour"));
        EntityTracker plain = tracker("plain");
        when(plain.modifier()).thenReturn(TrackerModifier.builder().damageTint(false).build());
        HurtFlash untinted = copyWithFlash(plain);
        BetterModelListener listener = new BetterModelListener(plugin, handler, new BetterModelBridge());

        listener.onModelDamage(damage(MOB_ID));

        long now = System.nanoTime();
        assertTrue(first.isActive(now));
        assertTrue(second.isActive(now));
        assertFalse(untinted.isActive(now));
        listener.onModelDamage(damage(MOB_ID + 1)); // no model: nothing happens
    }

    private HurtFlash copyWithFlash(EntityTracker tracker) {
        handler.createModel(tracker);
        BetterModelEntityData copy = handler.copyOf(tracker);
        HurtFlash flash = new HurtFlash();
        when(copy.getHurtFlash()).thenReturn(flash);
        when(copy.getEntityTracker()).thenReturn(tracker);
        return flash;
    }

    private static EntityDamageEvent damage(int entityId) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        Entity entity = mock(Entity.class);
        when(entity.getEntityId()).thenReturn(entityId);
        when(event.getEntity()).thenReturn(entity);
        return event;
    }
}
