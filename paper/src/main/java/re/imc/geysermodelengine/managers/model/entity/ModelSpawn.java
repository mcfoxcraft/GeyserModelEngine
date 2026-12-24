package re.imc.geysermodelengine.managers.model.entity;

import org.bukkit.entity.Player;

/**
 * One time BetterModel spawned a model for a Bedrock player. Every spawn is a new object, also for the same player and
 * model: a copy whose spawn is an older one is sent again, because the player's client dropped it in between.
 */
public final class ModelSpawn {

    private final Player player;
    private final long time;

    /**
     * @param time {@link System#nanoTime()} at the spawn
     */
    public ModelSpawn(Player player, long time) {
        this.player = player;
        this.time = time;
    }

    public Player getPlayer() {
        return player;
    }

    public long getTime() {
        return time;
    }
}
