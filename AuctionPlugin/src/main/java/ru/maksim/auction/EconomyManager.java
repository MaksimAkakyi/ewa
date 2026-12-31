package ru.maksim.auction;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Встроенная экономика: балансы игроков в balances.yml */
public class EconomyManager {

    private final AuctionPlugin plugin;
    private final File file;
    private final Map<UUID, Integer> balances = new HashMap<>();

    public EconomyManager(AuctionPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            try {
                balances.put(UUID.fromString(key), yaml.getInt(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> e : balances.entrySet()) {
            yaml.set(e.getKey().toString(), e.getValue());
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить balances.yml: " + ex.getMessage());
        }
    }

    public int get(UUID id) {
        return balances.computeIfAbsent(id, k -> plugin.getConfig().getInt("economy.start-balance", 500));
    }

    public void set(UUID id, int value) {
        balances.put(id, Math.max(0, value));
    }

    public void deposit(UUID id, int amount) {
        set(id, get(id) + Math.max(0, amount));
    }

    public boolean withdraw(UUID id, int amount) {
        int have = get(id);
        if (have < amount) return false;
        set(id, have - amount);
        return true;
    }
}
