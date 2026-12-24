package re.imc.geysermodelengine.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import re.imc.geysermodelengine.GeyserModelEngine;

import java.io.File;

public class ConfigManager {

    private final GeyserModelEngine plugin;

    private FileConfiguration config, lang;

    // Read many times a second for every model a Bedrock player sees
    private volatile String namespace;
    private volatile boolean partVisibility, debugLocation, debugAnimations;

    public ConfigManager(GeyserModelEngine plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        this.config = loadFile("config.yml");
        this.lang = loadFile("Lang/messages.yml");

        this.namespace = config.getString("models.namespace", "modelengine");
        this.partVisibility = config.getBoolean("models.part-visibility", false);
        this.debugLocation = config.getBoolean("options.debug.location", false);
        this.debugAnimations = config.getBoolean("options.debug.animations", false);
    }

    /** A file that is not there yet is written first, also in a folder that has the other one already. */
    private FileConfiguration loadFile(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) plugin.saveResource(name, false);
        return YamlConfiguration.loadConfiguration(file);
    }

    public FileConfiguration getConfig() {
        return config;
    }

    public FileConfiguration getLang() {
        return lang;
    }

    /** The namespace of the entities and properties in the Bedrock resource pack. */
    public String getNamespace() {
        return namespace;
    }

    /** Whether Bedrock players are told which parts of a BetterModel model are visible. */
    public boolean isPartVisibility() {
        return partVisibility;
    }

    public boolean isDebugLocation() {
        return debugLocation;
    }

    public boolean isDebugAnimations() {
        return debugAnimations;
    }
}
