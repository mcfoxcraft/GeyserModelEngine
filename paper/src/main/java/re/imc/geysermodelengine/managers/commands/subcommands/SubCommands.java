package re.imc.geysermodelengine.managers.commands.subcommands;

import org.bukkit.command.CommandSender;

public interface SubCommands {

    /**
     * Gets the name that is typed after the main command
     */
    String getName();

    /**
     * Gets the permission needed to see and run the subcommand
     */
    String getPermission();

    /**
     * Runs the subcommand
     * @param sender Who typed it
     */
    void execute(CommandSender sender);
}
