package re.imc.geysermodelengineextension.managers.resourcepack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A client leaves out every animation of a model over one expression without content, which Blockbench does export. */
class EmptyExpressionsTest {

    @TempDir
    Path folder;

    @Test
    void anEmptyExpressionIsZero() throws IOException {
        Path input = Files.createDirectories(folder.resolve("input/orb"));
        Files.writeString(input.resolve("orb.geo.json"), """
                {"format_version": "1.12.0", "minecraft:geometry": [{
                  "description": {"identifier": "geometry.orb", "texture_width": 16, "texture_height": 16},
                  "bones": [{"name": "ball", "pivot": [0, 0, 0]}]
                }]}""");
        Files.writeString(input.resolve("orb.animation.json"), """
                {"format_version": "1.8.0", "animations": {"idle": {"loop": true, "bones": {"ball": {
                  "rotation": ["-()", "", "-(math.sin(query.anim_time * 20))"],
                  "position": {"0.0": ["( )", 1, "2"], "1.0": {"pre": ["-()", 0, 0], "post": [0, "- ( )", 0], "lerp_mode": "catmullrom"}}
                }}}}}""");

        JsonObject ball = PackGenerator.read(PackGenerator.generate(folder).resolve("animations/orb.json"))
                .getAsJsonObject("animations").getAsJsonObject("animation.orb.idle").getAsJsonObject("bones").getAsJsonObject("ball");

        assertEquals(JsonParser.parseString("""
                {
                  "rotation": [0, 0, "-(math.sin(query.anim_time * 20))"],
                  "position": {"0.0": [0, 1, "2"], "1.0": {"pre": [0, 0, 0], "post": [0, 0, 0], "lerp_mode": "catmullrom"}}
                }"""), ball);
    }
}
