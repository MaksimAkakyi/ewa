package ru.maksim.bounty;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

public class KillListener implements Listener {

    private final BountyPlugin plugin;

    public KillListener(BountyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;

        BountyManager.Bounty bounty = plugin.getBounties().get(victim.getUniqueId());
        if (bounty == null) return;

        int amount = plugin.getBounties().remove(victim.getUniqueId());
        if (amount <= 0) return;

        plugin.getEconomy().deposit(killer.getUniqueId(), amount);
        plugin.getEconomy().save();

        String chatMsg = plugin.getCfg().msg("bounty-claimed-chat")
                .replace("{killer}", killer.getName())
                .replace("{target}", victim.getName())
                .replace("{amount}", String.valueOf(amount));
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.sendMessage(chatMsg);
        }
        Bukkit.getConsoleSender().sendMessage(chatMsg);

        // уведомления убийце согласно конфигу
        for (ConfigManager.NotifyChannel ch : plugin.getCfg().notifyChannels()) {
            switch (ch) {
                case ACTIONBAR -> {
                    killer.sendActionBar(Component.text("§6+" + amount + "$ §7за голову " + victim.getName()));
                }
                case TITLE -> {
                    String title = plugin.getCfg().color(plugin.getConfig().getString("messages.bounty-claimed-title", ""))
                            .replace("{amount}", String.valueOf(amount))
                            .replace("{target}", victim.getName());
                    String subtitle = plugin.getCfg().color(plugin.getConfig().getString("messages.bounty-claimed-subtitle", ""))
                            .replace("{amount}", String.valueOf(amount))
                            .replace("{target}", victim.getName());
                    killer.showTitle(net.kyori.adventure.title.Title.title(
                            Component.text(title), Component.text(subtitle)));
                }
                case CHAT -> killer.sendMessage(chatMsg);
            }
        }
    }
}
