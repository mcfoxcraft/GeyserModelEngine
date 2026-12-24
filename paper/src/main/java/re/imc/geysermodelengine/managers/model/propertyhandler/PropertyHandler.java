package re.imc.geysermodelengine.managers.model.propertyhandler;

import org.bukkit.entity.Player;
import re.imc.geysermodelengine.managers.model.entity.EntityData;

import java.awt.*;
import java.util.Collection;

public interface PropertyHandler {

    /**
     * Sends scale of the entity to the player, when it changed
     * @param entityData The data of the entity
     * @param players Collection of players from the entity view
     * @param lastScale The scale these players were sent last
     * @param firstSend Whether to send it also when it is the same as the last one
     * @return the scale the players have now
     */
    float sendScale(EntityData entityData, Collection<Player> players, float lastScale, boolean firstSend);

    /**
     * Sends a colour tint to the player, when it changed
     * @param entityData The data of the entity
     * @param players Collection of players from the entity view
     * @param lastColor The colour these players were sent last
     * @param firstSend Whether to send it also when it is the same as the last one
     * @return the colour the players have now
     */
    Color sendColor(EntityData entityData, Collection<Player> players, Color lastColor, boolean firstSend);

    /**
     * Sends a hitbox to the player
     * @param entityData The data of the entity
     * @param player Sends the player the entity hitbox
     */
    void sendHitBox(EntityData entityData, Player player);

    /**
     * Updates the entity to all viewable players
     * @param entityData The data of the entity
     * @param players Collection of players from the entity view
     * @param firstSend Checks if it's the first time to send the entity to the player
     * @param forceAnims Forces the entity to do an animation
     */
    void updateEntityProperties(EntityData entityData, Collection<Player> players, boolean firstSend, String... forceAnims);
}
