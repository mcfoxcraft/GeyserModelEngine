package re.imc.geysermodelengineextension.managers.resourcepack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A client adds up the animations that play at the same time, in the order of the entity's animate list. A server plays
 * one per bone: an attack takes the arms, the walk keeps the legs.
 */
class AnimationLayersTest {

    @TempDir
    Path folder;

    @BeforeEach
    void setUp() throws IOException {
        write("guard/guard.geo.json", """
                {"format_version": "1.12.0", "minecraft:geometry": [{
                  "description": {"identifier": "geometry.guard", "texture_width": 16, "texture_height": 16},
                  "bones": [{"name": "arm", "pivot": [0, 0, 0]}, {"name": "leg", "pivot": [0, 0, 0]}]
                }]}""");
        write("guard/guard.animation.json", """
                {"format_version": "1.8.0", "animations": {
                  "walk": {"loop": true, "bones": {"arm": {"rotation": [10, 0, 0]}, "leg": {"rotation": [30, 0, 0]}}},
                  "attack": {"animation_length": 1, "bones": {"arm": {"rotation": {"0.0": [0, 0, 0], "1.0": [90, 0, 0]}}, "leg": {}}},
                  "death": {"loop": "hold_on_last_frame", "bones": {"arm": {"rotation": {"0.0": [0, 0, 0]}}}},
                  "shoot": {"override_previous_animation": true, "bones": {"arm": {"rotation": {"0.0": [0, 0, 0]}}}},
                  "zap": {"loop": false, "bones": {"arm": {"rotation": {"0.0": [0, 0, 0]}}}},
                  "hold": {"loop": "hold_on_last_frame"},
                  "idle": {"loop": true, "bones": {"arm": {"rotation": [1, 0, 0]}}}
                }}""");
    }

    @Test
    void loopsComeFirstAndADeathLast() throws IOException {
        JsonObject entity = PackGenerator.read(PackGenerator.generate(folder).resolve("entity/guard.json"));

        List<String> animate = StreamSupport.stream(entity.getAsJsonObject("minecraft:client_entity").getAsJsonObject("description")
                .getAsJsonObject("scripts").getAsJsonArray("animate").spliterator(), false).map(JsonElement::getAsString).toList();

        assertEquals(List.of("look_at_target", "idle_control", "walk_control", "attack_control", "hold_control",
                "shoot_control", "zap_control", "death_control"), animate);
    }

    @Test
    void whatPlaysOnceTakesTheBonesItMoves() throws IOException {
        Path pack = PackGenerator.generate(folder);

        for (String once : List.of("attack", "death", "shoot", "zap", "hold")) {
            assertTrue(animation(pack, once).get("override_previous_animation").getAsBoolean(), once);
        }
        assertFalse(animation(pack, "walk").has("override_previous_animation"));
        assertFalse(animation(pack, "idle").has("override_previous_animation"));
        assertEquals("hold_on_last_frame", animation(pack, "shoot").get("loop").getAsString());
        assertFalse(animation(pack, "attack").has("loop"));
    }

    @Test
    void aBoneWithoutMovementKeepsItsWalk() throws IOException {
        JsonObject bones = animation(PackGenerator.generate(folder), "attack").getAsJsonObject("bones");

        assertEquals(List.of("arm"), List.copyOf(bones.keySet()));
    }

    @Test
    void aModelCanBeLeftOut() throws IOException {
        write("guard/config.json", "{\"layer_animations\": false}");

        Path pack = PackGenerator.generate(folder);

        for (String name : List.of("walk", "attack", "death", "shoot")) {
            assertFalse(animation(pack, name).has("override_previous_animation"), name);
        }
    }

    @Test
    void theSwitchesStayInTheOrderOfTheNames() throws IOException {
        // The server packs the switches in this order.
        JsonObject controllers = PackGenerator.read(PackGenerator.generate(folder).resolve("animation_controllers/guard.json"))
                .getAsJsonObject("animation_controllers");

        int bit = 1;
        for (String name : List.of("attack", "death", "hold", "idle", "shoot", "walk", "zap")) {
            String play = controllers.getAsJsonObject("controller.animation.guard." + name).getAsJsonObject("states")
                    .getAsJsonObject("stop").getAsJsonArray("transitions").get(0).getAsJsonObject().get("play").getAsString();
            assertEquals("math.mod(math.floor(query.property('modelengine:anim0') / " + bit + "), 2) != 0", play);
            bit *= 2;
        }
    }

    private static JsonObject animation(Path pack, String name) throws IOException {
        return PackGenerator.read(pack.resolve("animations/guard.json")).getAsJsonObject("animations").getAsJsonObject("animation.guard." + name);
    }

    private void write(String name, String content) throws IOException {
        Path file = folder.resolve("input").resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
