package com.lifesteal.auction.commands;

import com.lifesteal.auction.AuctionPlugin;
import com.lifesteal.auction.gui.AuctionGuiListener;
import com.lifesteal.auction.models.Listing;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class AuctionCommand implements CommandExecutor, TabCompleter {

    private final AuctionPlugin plugin;

    public AuctionCommand(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (args.length == 0) {
            AuctionGuiListener listener = getGuiListener();
            listener.getGui().open(player, 0, null, false);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "sell" -> handleSell(player, args);
            case "collect" -> getGuiListener().collectPayouts(player);
            case "help" -> sendHelp(player);
            default -> sendHelp(player);
        }

        return true;
    }

    private void handleSell(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§c[Auction] §fUsage: /auction sell <price>");
            return;
        }

        double price;
        try {
            price = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            player.sendMessage("§c[Auction] §fPrice must be a number, e.g. /auction sell 500000000");
            return;
        }

        if (price <= 0) {
            player.sendMessage("§c[Auction] §fPrice must be greater than 0.");
            return;
        }
        if (price > 1_000_000_000_000.0) {
            player.sendMessage("§c[Auction] §fPrice is too high.");
            return;
        }

        ItemStack handItem = player.getInventory().getItemInMainHand();
        if (handItem == null || handItem.getType() == Material.AIR) {
            player.sendMessage("§c[Auction] §fHold the item you want to sell in your main hand.");
            return;
        }

        ItemStack toList = handItem.clone();
        player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));

        Listing listing = new Listing(
                UUID.randomUUID(),
                player.getUniqueId(),
                player.getName(),
                toList,
                price,
                System.currentTimeMillis()
        );

        plugin.getStorage().addListing(listing);

        player.sendMessage("§a[Auction] §fListed §f" + describeItem(toList)
                + " §ffor §a" + plugin.getEconomyManager().format(price) + "§f!");
    }

    private String describeItem(ItemStack item) {
        String name = item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                ? item.getItemMeta().getDisplayName()
                : item.getType().name().toLowerCase().replace('_', ' ');
        return (item.getAmount() > 1 ? item.getAmount() + "x " : "") + name;
    }

    private void sendHelp(Player player) {
        player.sendMessage("§b--- Auction House ---");
        player.sendMessage("§f/auction §7- open the auction house");
        player.sendMessage("§f/auction sell <price> §7- list the item in your hand");
        player.sendMessage("§f/auction collect §7- collect payouts/unclaimed items");
    }

    private AuctionGuiListener getGuiListener() {
        return plugin.getGuiListener();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("sell", "collect", "help"));
            String partial = args[0].toLowerCase();
            options.removeIf(o -> !o.startsWith(partial));
            return options;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("sell")) {
            return Collections.singletonList("<price>");
        }
        return Collections.emptyList();
    }
}
