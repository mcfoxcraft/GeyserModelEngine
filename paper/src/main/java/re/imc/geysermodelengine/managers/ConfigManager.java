package re.imc.geysermodelengine.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import re.imc.geysermodelengine.GeyserModelEngine;

import java.io.File;

public class ConfigManager {

    private final GeyserModelEngine plugin;

    private FileConfiguration config, lang;

    public ConfigManager(GeyserModelEngine plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        this.config = loadFile("config.yml");
        this.lang = loadFile("Lang/messages.yml");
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
}
