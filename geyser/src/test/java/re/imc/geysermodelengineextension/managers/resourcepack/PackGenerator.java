package re.imc.geysermodelengineextension.managers.resourcepack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.mockito.MockedStatic;
import re.imc.geysermodelengineextension.GeyserModelEngineExtension;
import re.imc.geysermodelengineextension.managers.ConfigManager;
import re.imc.geysermodelengineextension.util.FileConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** Runs the extension's pack generator in a folder, with the default settings and without a Geyser. */
final class PackGenerator {

    private PackGenerator() {
    }

    /** Generates from {@code <folder>/input} and returns the pack's folder. */
    static Path generate(Path folder) {
        GeyserModelEngineExtension extension = mock(GeyserModelEngineExtension.class);
        ConfigManager configManager = mock(ConfigManager.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(extension.dataFolder()).thenReturn(folder);
        when(extension.getConfigManager()).thenReturn(configManager);
        when(configManager.getConfig()).thenReturn(config);
        when(configManager.getResourcePackTemplatesCache()).thenReturn(new HashMap<>(Map.of("packmanifest", new JsonObject())));
        when(config.getBoolean(anyString(), anyBoolean())).thenAnswer(call -> call.getArgument(1));
        when(config.getString("models.namespace")).thenReturn("modelengine");

        try (MockedStatic<GeyserModelEngineExtension> instance = mockStatic(GeyserModelEngineExtension.class)) {
            instance.when(GeyserModelEngineExtension::getExtension).thenReturn(extension);
            ResourcePackManager manager = new ResourcePackManager(extension);
            when(extension.getResourcePackManager()).thenReturn(manager);
            manager.generatePack();
        }
        return folder.resolve("ResourcePack/generated_pack");
    }

    static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
