package ru.maksim.auction;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class AuctionPlugin extends JavaPlugin {

    private EconomyManager economy;
    private AuctionManager auction;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        economy = new EconomyManager(this);
        auction = new AuctionManager(this);

        AhCommand cmd = new AhCommand(this);
        getCommand("ah").setExecutor(cmd);
        getCommand("ah").setTabCompleter(cmd);

        getServer().getPluginManager().registerEvents(new AuctionGUI(this), this);

        // раз в минуту проверяем истёкшие лоты
        Bukkit.getScheduler().runTaskTimer(this, () -> auction.processExpired(null), 20L * 60, 20L * 60);

        getLogger().info("AuctionPlugin включён!");
    }

    @Override
    public void onDisable() {
        auction.save();
        economy.save();
    }

    public EconomyManager getEconomy() { return economy; }
    public AuctionManager getAuction() { return auction; }

    public String msg(String key) {
        String prefix = color(getConfig().getString("messages.prefix", ""));
        return prefix + color(getConfig().getString("messages." + key, key));
    }

    public static String color(String s) {
        return s.replace('&', '\u00A7');
    }
}
