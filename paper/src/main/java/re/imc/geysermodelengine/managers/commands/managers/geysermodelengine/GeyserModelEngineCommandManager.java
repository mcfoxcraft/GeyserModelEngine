package re.imc.geysermodelengine.managers.commands.managers.geysermodelengine;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.command.CommandSender;
import re.imc.geysermodelengine.GeyserModelEngine;
import re.imc.geysermodelengine.commands.geysermodelenginecommands.GeyserModelEngineReloadCommand;
import re.imc.geysermodelengine.managers.commands.CommandManagers;
import re.imc.geysermodelengine.managers.commands.subcommands.SubCommands;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Registers the command through Paper's own command API: it has one level of plain subcommands, and needs no library
 * that has to know every Minecraft version.
 */
public class GeyserModelEngineCommandManager implements CommandManagers, BasicCommand {

    private final ArrayList<SubCommands> commands = new ArrayList<>();

    public GeyserModelEngineCommandManager(GeyserModelEngine plugin) {
        commands.add(new GeyserModelEngineReloadCommand(plugin));

        plugin.registerCommand(getName(), this);
    }

    @Override
    public boolean canUse(CommandSender sender) {
        return commands.stream().anyMatch(command -> sender.hasPermission(command.getPermission()));
    }

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        CommandSender sender = source.getSender();

        if (args.length == 1) {
            for (SubCommands command : commands) {
                if (command.getName().equalsIgnoreCase(args[0]) && sender.hasPermission(command.getPermission())) {
                    command.execute(sender);
                    return;
                }
            }
        }

        sender.sendMessage("Usage: /" + getName() + " <" + String.join("|", names(sender, "")) + ">");
    }

    @Override
    public Collection<String> suggest(CommandSourceStack source, String[] args) {
        if (args.length > 1) return List.of();
        return names(source.getSender(), args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT));
    }

    private List<String> names(CommandSender sender, String prefix) {
        return commands.stream()
                .filter(command -> sender.hasPermission(command.getPermission()))
                .map(SubCommands::getName)
                .filter(name -> name.startsWith(prefix))
                .toList();
    }

    @Override
    public String getName() {
        return "geysermodelengine";
    }

    @Override
    public ArrayList<SubCommands> getCommands() {
        return commands;
    }
}
