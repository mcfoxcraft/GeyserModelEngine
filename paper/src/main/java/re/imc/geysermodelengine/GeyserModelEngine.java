package re.imc.geysermodelengine;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;
import re.imc.geysermodelengine.hooks.FloodgateAPIHook;
import re.imc.geysermodelengine.listener.ModelListener;
import re.imc.geysermodelengine.listener.MountPacketListener;
import re.imc.geysermodelengine.managers.ConfigManager;
import re.imc.geysermodelengine.managers.commands.CommandManager;
import re.imc.geysermodelengine.managers.model.EntityTaskManager;
import re.imc.geysermodelengine.managers.model.ModelManager;
import re.imc.geysermodelengine.runnables.BedrockMountControlRunnable;
import re.imc.geysermodelengine.runnables.BetterModelUpdateRunnable;
import re.imc.geysermodelengine.runnables.UpdateTaskRunnable;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public class GeyserModelEngine extends JavaPlugin {

    private ConfigManager configManager;

    private CommandManager commandManager;

    private ModelManager modelManager;
    private EntityTaskManager entityTaskManager;

    private ScheduledExecutorService schedulerPool;

    @Override
    public void onLoad() {
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
        PacketEvents.getAPI().load();

        preLoadManagers();
    }

    @Override
    public void onEnable() {
        loadHooks();
        loadManagers();
        if (modelManager.getModelHandler() == null) return; // no model plugin: this one has disabled itself
        loadRunnables();

        loadBStats();

        // Riding a model is only supported with ModelEngine.
        if (modelManager.isUsingModelEngine()) PacketEvents.getAPI().getEventManager().registerListener(new MountPacketListener(this), PacketListenerPriority.NORMAL);

        ModelListener modelListener = new ModelListener(this);
        Bukkit.getPluginManager().registerEvents(modelListener, this);

        FloodgateApi floodgate = FloodgateAPIHook.getAPI();
        if (floodgate != null) modelManager.getModelHandler().takeOverViewers(floodgate::isFloodgatePlayer);

        // On a running server: the players and models that are there already.
        Bukkit.getOnlinePlayers().forEach(modelListener::takeOn);
        modelManager.getModelHandler().adoptModels();
    }

    @Override
    public void onDisable() {
        // Null when the start failed, or found no model plugin.
        if (modelManager != null && modelManager.getModelHandler() != null) {
            try {
                modelManager.getModelHandler().unload();
            } catch (RuntimeException | LinkageError e) {
                getLogger().log(Level.WARNING, "The model plugin could not be let go of", e);
            }
        }
        if (schedulerPool != null) schedulerPool.shutdownNow();
        if (modelManager != null) modelManager.removeEntities();

        PacketEvents.getAPI().terminate();
    }

    private void loadHooks() {
        PacketEvents.getAPI().init();
        FloodgateAPIHook.loadHook(this);
    }

    private void loadBStats() {
        if (this.configManager.getConfig().getBoolean("metrics.bstats", true)) new Metrics(this, 26981);
    }

    private void preLoadManagers() {
        this.configManager = new ConfigManager(this);
    }

    private void loadManagers() {
        this.commandManager = new CommandManager(this);

        this.modelManager = new ModelManager(this);
        this.entityTaskManager = new EntityTaskManager(this);
    }

    private void loadRunnables() {
        AtomicInteger number = new AtomicInteger();
        this.schedulerPool = Executors.newScheduledThreadPool(configManager.getConfig().getInt("models.thread-pool-size", 4), task -> {
            Thread thread = new Thread(task, "GeyserModelEngine-" + number.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });

        if (modelManager.isUsingModelEngine()) {
            this.schedulerPool.scheduleAtFixedRate(new UpdateTaskRunnable(this), 10, configManager.getConfig().getLong("models.entity-position-update-period", 35), TimeUnit.MILLISECONDS);
            this.schedulerPool.scheduleAtFixedRate(new BedrockMountControlRunnable(this), 1, 1, TimeUnit.MILLISECONDS);
        } else {
            this.schedulerPool.scheduleAtFixedRate(new BetterModelUpdateRunnable(this), BetterModelUpdateRunnable.PERIOD_MILLIS, BetterModelUpdateRunnable.PERIOD_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public CommandManager getCommandManager() {
        return commandManager;
    }

    public ModelManager getModelManager() {
        return modelManager;
    }

    public EntityTaskManager getEntityTaskManager() {
        return entityTaskManager;
    }

    public ScheduledExecutorService getSchedulerPool() {
        return schedulerPool;
    }
}
