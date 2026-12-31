package ru.maksim.bounty;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ConfigManager {

    public enum NotifyChannel { CHAT, ACTIONBAR, TITLE }

    private final BountyPlugin plugin;
    private Set<NotifyChannel> channels;

    public ConfigManager(BountyPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        channels = EnumSet.noneOf(NotifyChannel.class);
        List<String> raw = plugin.getConfig().getStringList("notify");
        if (raw.isEmpty()) {
            String s = plugin.getConfig().getString("notify", "CHAT");
            raw = List.of(s.split(","));
        }
        for (String s : raw) {
            try {
                channels.add(NotifyChannel.valueOf(s.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (channels.isEmpty()) channels.add(NotifyChannel.CHAT);
    }

    public int startBalance() { return plugin.getConfig().getInt("economy.start-balance", 500); }
    public int minBounty() { return plugin.getConfig().getInt("economy.min-bounty", 10); }
    public int removeFeePercent() { return plugin.getConfig().getInt("remove-fee-percent", 10); }
    public int maxBountiesPerPlacer() { return plugin.getConfig().getInt("max-bounties-per-placer", 3); }
    public Set<NotifyChannel> notifyChannels() { return channels; }

    public String msg(String key) {
        String prefix = color(plugin.getConfig().getString("messages.prefix", ""));
        return prefix + color(plugin.getConfig().getString("messages." + key, key));
    }

    public static String color(String s) {
        return s.replace('&', '\u00A7');
    }
}
