package ru.maksim.auction;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class AhCommand implements CommandExecutor, TabCompleter {

    private final AuctionPlugin plugin;

    public AhCommand(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("§cТолько для игроков (GUI)");
                return true;
            }
            plugin.getAuction().processExpired(p.getUniqueId());
            AuctionGUI.openMarket(plugin, p, 0);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "sell" -> handleSell(sender, args);
            case "mail" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("§cТолько для игроков (GUI)");
                    return true;
                }
                plugin.getAuction().processExpired(p.getUniqueId());
                if (plugin.getAuction().mailOf(p.getUniqueId()).isEmpty()) {
                    p.sendMessage(plugin.msg("mail-empty"));
                    return true;
                }
                AuctionGUI.openMail(plugin, p, 0);
            }
            case "reload" -> {
                if (!sender.hasPermission("ah.admin")) {
                    sender.sendMessage(plugin.msg("no-permission"));
                    return true;
                }
                plugin.reloadConfig();
                sender.sendMessage(plugin.msg("reloaded"));
            }
            default -> sender.sendMessage(plugin.color("&7/" + label + " sell <цена> &8— выставить предмет, /" + label + " mail &8— почта"));
        }
        return true;
    }

    private void handleSell(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cТолько для игроков");
            return;
        }
        if (args.length < 2) {
            p.sendMessage(plugin.color("&c/ah sell <цена>"));
            return;
        }
        int price;
        try {
            price = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            p.sendMessage(plugin.msg("bad-price").replace("{min}", String.valueOf(plugin.getConfig().getInt("min-price", 1))));
            return;
        }
        int min = plugin.getConfig().getInt("min-price", 1);
        if (price < min) {
            p.sendMessage(plugin.msg("bad-price").replace("{min}", String.valueOf(min)));
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            p.sendMessage(plugin.msg("empty-hand"));
            return;
        }
        var auction = plugin.getAuction();
        if (auction.countBySeller(p.getUniqueId()) >= auction.maxLotsPerPlayer()) {
            p.sendMessage(plugin.msg("lot-limit").replace("{max}", String.valueOf(auction.maxLotsPerPlayer())));
            return;
        }
        auction.add(p.getUniqueId(), hand.clone(), price);
        p.getInventory().setItemInMainHand(null);
        p.sendMessage(plugin.msg("listed").replace("{price}", String.valueOf(price)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 1) {
            List<String> subs = new java.util.ArrayList<>(List.of("sell", "mail"));
            if (sender.hasPermission("ah.admin")) subs.add("reload");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
