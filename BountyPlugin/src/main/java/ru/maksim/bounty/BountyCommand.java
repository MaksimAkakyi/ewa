package ru.maksim.bounty;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BountyCommand implements CommandExecutor, TabCompleter {

    private final BountyPlugin plugin;

    public BountyCommand(BountyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(plugin.getCfg().color("&6/" + label + " set <игрок> <сумма> &7— назначить награду"));
            sender.sendMessage(plugin.getCfg().color("&6/" + label + " list &7— список контрактов"));
            if (sender.hasPermission("bounty.admin")) {
                sender.sendMessage(plugin.getCfg().color("&6/" + label + " remove <игрок> &7— отменить контракт"));
                sender.sendMessage(plugin.getCfg().color("&6/" + label + " reload &7— перезагрузка конфига"));
            }
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "set" -> handleSet(sender, args);
            case "remove" -> handleRemove(sender, args);
            case "list" -> handleList(sender);
            case "reload" -> handleReload(sender);
            default -> sender.sendMessage(plugin.getCfg().msg("no-permission").replace("", ""));
        }
        return true;
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cТолько для игроков");
            return;
        }
        if (args.length < 3) {
            p.sendMessage(plugin.getCfg().color("&c/bounty set <игрок> <сумма>"));
            return;
        }
        var target = plugin.getBounties().resolvePlayer(args[1]);
        if (target == null) {
            p.sendMessage(plugin.getCfg().msg("player-not-found").replace("{player}", args[1]));
            return;
        }
        UUID targetId = target.getUniqueId();
        if (targetId.equals(p.getUniqueId())) {
            p.sendMessage(plugin.getCfg().msg("self-bounty"));
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            p.sendMessage(plugin.getCfg().color("&cСумма должна быть числом"));
            return;
        }
        int min = plugin.getCfg().minBounty();
        if (amount < min) {
            p.sendMessage(plugin.getCfg().msg("min-bounty").replace("{min}", String.valueOf(min)));
            return;
        }
        var existing = plugin.getBounties().get(targetId);
        if (!plugin.getEconomy().withdraw(p.getUniqueId(), amount)) {
            p.sendMessage(plugin.getCfg().msg("not-enough-money")
                    .replace("{need}", String.valueOf(amount))
                    .replace("{have}", String.valueOf(plugin.getEconomy().get(p.getUniqueId()))));
            return;
        }
        if (!plugin.getBounties().add(targetId, p.getUniqueId(), amount)) {
            // откат денег, если упёрлись в лимит контрактов
            plugin.getEconomy().deposit(p.getUniqueId(), amount);
            p.sendMessage(plugin.getCfg().color("&cУ тебя уже максимальное число активных контрактов"));
            return;
        }
        int total = plugin.getBounties().get(targetId).amount();
        String key = (existing != null ? "bounty-added" : "bounty-set");
        p.sendMessage(plugin.getCfg().msg(key)
                .replace("{amount}", String.valueOf(amount))
                .replace("{total}", String.valueOf(total))
                .replace("{target}", target.getName()));
        String broadcast = plugin.getCfg().color(existing != null
                ? "&8[&6Охота&8] &7Награда за &e" + target.getName() + " &7выросла до &6" + total + "$"
                : "&8[&6Охота&8] &e" + p.getName() + " &7назначил награду за голову &e"
                        + target.getName() + " &7— &6" + total + "$");
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (!pl.equals(p)) pl.sendMessage(broadcast);
        }
    }

    private void handleRemove(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cТолько для игроков");
            return;
        }
        if (args.length < 2) {
            p.sendMessage(plugin.getCfg().color("&c/bounty remove <игрок>"));
            return;
        }
        var target = plugin.getBounties().resolvePlayer(args[1]);
        if (target == null) {
            p.sendMessage(plugin.getCfg().msg("player-not-found").replace("{player}", args[1]));
            return;
        }
        var bounty = plugin.getBounties().get(target.getUniqueId());
        if (bounty == null) {
            p.sendMessage(plugin.getCfg().color("&cНа этого игрока нет контракта"));
            return;
        }
        boolean admin = p.hasPermission("bounty.admin");
        boolean own = bounty.placer().equals(p.getUniqueId());
        // Свой заказ может снять любой игрок; чужие — только админ (bounty.admin)
        if (!admin && !own) {
            p.sendMessage(plugin.getCfg().color("&cЭто не твой контракт"));
            return;
        }
        int amount = plugin.getBounties().remove(target.getUniqueId());
        int fee = admin ? 0 : amount * plugin.getCfg().removeFeePercent() / 100;
        int refund = amount - fee;
        plugin.getEconomy().deposit(bounty.placer(), refund);
        plugin.getEconomy().save();
        p.sendMessage(plugin.getCfg().msg("bounty-remove")
                .replace("{target}", target.getName())
                .replace("{refund}", String.valueOf(refund))
                .replace("{fee}", String.valueOf(fee)));
        if (!admin) {
            var placer = Bukkit.getOfflinePlayer(bounty.placer());
            if (placer.isOnline()) {
                placer.getPlayer().sendMessage(plugin.getCfg().color("&8[&6Охота&8] &7Ты отменил свой контракт на &e"
                        + target.getName() + " &7— возвращено &6" + refund + "$"));
            }
        }
    }

    private void handleList(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cТолько для игроков (GUI)");
            return;
        }
        BountyGUI.open(plugin, p, 0);
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("bounty.admin")) {
            sender.sendMessage(plugin.getCfg().msg("no-permission"));
            return;
        }
        plugin.getCfg().reload();
        sender.sendMessage(plugin.getCfg().color("&aКонфиг перезагружен"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 1) {
            List<String> subs = new java.util.ArrayList<>(List.of("set", "remove", "list"));
            if (sender.hasPermission("bounty.admin")) subs.add("reload");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && List.of("set", "remove").contains(args[0].toLowerCase())) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
