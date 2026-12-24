package re.imc.geysermodelengine.managers.model.propertyhandler;

import kr.toxicity.model.api.animation.RunningAnimation;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.nms.ModelDisplay;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.util.function.BonePredicate;
import me.zimzaza4.geyserutils.spigot.api.EntityUtils;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.managers.model.entity.BetterModelEntityData;
import re.imc.geysermodelengine.managers.model.entity.EntityData;
import re.imc.geysermodelengine.managers.model.taskshandler.AnimationSwitches;
import re.imc.geysermodelengine.util.BooleanPacker;

import java.awt.*;
import java.util.*;
import java.util.List;

public class BetterModelPropertyHandler implements PropertyHandler {

    private static final Color NO_TINT = new Color(0xFFFFFF);

    private final GeyserModelEngine plugin;

    public BetterModelPropertyHandler(GeyserModelEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public float sendScale(EntityData entityData, Collection<Player> players, float lastScale, boolean firstSend) {
        EntityTracker tracker = ((BetterModelEntityData) entityData).getEntityTracker();
        float scale = tracker.scaler().scale(tracker);
        if (!firstSend && scale == lastScale) return scale;

        int entity = entityData.getEntity().getEntityId();
        players.forEach(player -> EntityUtils.sendCustomScale(player, entity, scale));
        return scale;
    }

    @Override
    public Color sendColor(EntityData entityData, Collection<Player> players, Color lastColor, boolean firstSend) {
        BetterModelEntityData model = (BetterModelEntityData) entityData;
        Color color = model.getHurtFlash().isActive(System.nanoTime()) ? new Color(model.getEntityTracker().damageTintValue()) : NO_TINT;
        if (!firstSend && color.equals(lastColor)) return color;

        int entity = entityData.getEntity().getEntityId();
        players.forEach(player -> EntityUtils.sendCustomColor(player, entity, color));
        return color;
    }

    @Override
    public void sendHitBox(EntityData entityData, Player player) {
        float w = 0;
        EntityUtils.sendCustomHitBox(player, entityData.getEntity().getEntityId(), 0.02f, w);
    }

    @Override
    public void updateEntityProperties(EntityData entityData, Collection<Player> players, boolean firstSend, String... forceAnims) {
        BetterModelEntityData model = (BetterModelEntityData) entityData;
        AnimationSwitches animations = model.getEntityTask().getAnimations();

        boolean changed = false;
        // Only the update task reads the bones; a first send is what it read last.
        if (!firstSend) {
            changed = animations.update(runningAnimations(model.getEntityTracker()), System.nanoTime());
            if (plugin.getConfigManager().isPartVisibility()) changed |= model.getEntityTask().updateParts(visibleParts(model.getEntityTracker()));
            if (changed && plugin.getConfigManager().isDebugAnimations()) plugin.getLogger().info(model.getEntityTracker().name() + " " + animations);
        }
        if (!firstSend && !changed) return;

        Map<String, Integer> properties = new HashMap<>();
        String namespace = plugin.getConfigManager().getNamespace();
        put(properties, namespace + ":bone", model.getEntityTask().getParts());
        put(properties, namespace + ":anim", animations.packed());
        if (properties.isEmpty()) return;

        int entity = entityData.getEntity().getEntityId();
        players.forEach(player -> EntityUtils.sendIntProperties(player, entity, properties));
    }

    private static void put(Map<String, Integer> properties, String name, int[] numbers) {
        if (numbers == null) return;
        for (int i = 0; i < numbers.length; i++) {
            properties.put(name + i, numbers[i]);
        }
    }

    /** What each bone runs at this moment. */
    private static RunningAnimation[] runningAnimations(EntityTracker tracker) {
        // One read per bone: BetterModel's own threads change it at any time.
        return tracker.getPipeline().bones().stream().map(RenderedBone::runningAnimation).toArray(RunningAnimation[]::new);
    }

    private int[] visibleParts(EntityTracker tracker) {
        Map<String, Boolean> parts = new HashMap<>();
        tracker.bones().forEach(bone -> processBone(tracker, bone, parts));
        List<Integer> numbers = BooleanPacker.mapBooleansToInts(parts);
        return numbers.stream().mapToInt(Integer::intValue).toArray();
    }

    public String unstripName(RenderedBone bone) {
        @NotNull String name = bone.name().rawName();

        if (name.equals("head")) {
            if (!bone.getGroup().getChildren().isEmpty()) return "hi_" + name;
            return "h_" + name;
        }

        return name;
    }

    private void processBone(EntityTracker tracker, RenderedBone bone, Map<String, Boolean> map) {
        String name = unstripName(bone).toLowerCase();
        if (name.equals("hitbox") || name.equals("shadow") || name.equals("mount") || name.startsWith("p_") || name.startsWith("b_") || name.startsWith("ob_")) return;

        bone.matchTree(BonePredicate.TRUE.children(false), (child, p) -> {
            if (p.test(child)) {
                return false;
            }
            processBone(tracker, child, map);
            return true;
        });

        RenderedBone activeBone = tracker.bone(bone.name());

        ModelDisplay modelDisplay = activeBone.getDisplay();
        if (modelDisplay == null) return;

        map.put(name, !modelDisplay.invisible());
    }
}
