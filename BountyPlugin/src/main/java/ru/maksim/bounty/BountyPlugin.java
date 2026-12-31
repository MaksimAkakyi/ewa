package ru.maksim.bounty;

import org.bukkit.plugin.java.JavaPlugin;

public final class BountyPlugin extends JavaPlugin {

    private EconomyManager economy;
    private BountyManager bounties;
    private ConfigManager config;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        config = new ConfigManager(this);
        economy = new EconomyManager(this);
        bounties = new BountyManager(this);

        BountyCommand cmd = new BountyCommand(this);
        getCommand("bounty").setExecutor(cmd);
        getCommand("bounty").setTabCompleter(cmd);

        getServer().getPluginManager().registerEvents(new KillListener(this), this);
        getServer().getPluginManager().registerEvents(new BountyGUI(this), this);

        getLogger().info("BountyPlugin включён!");
    }

    @Override
    public void onDisable() {
        bounties.save();
        economy.save();
    }

    public EconomyManager getEconomy() { return economy; }
    public BountyManager getBounties() { return bounties; }
    public ConfigManager getCfg() { return config; }
}
