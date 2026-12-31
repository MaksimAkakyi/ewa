package ru.maksim.bounty;

import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BountyManager {

    public record Bounty(UUID target, UUID placer, int amount) {}

    private final BountyPlugin plugin;
    private final File file;
    private final Map<UUID, Bounty> bounties = new HashMap<>();

    public BountyManager(BountyPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bounties.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            try {
                UUID target = UUID.fromString(key);
                UUID placer = UUID.fromString(yaml.getString(key + ".placer", ""));
                int amount = yaml.getInt(key + ".amount");
                if (amount > 0) {
                    bounties.put(target, new Bounty(target, placer, amount));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Bounty b : bounties.values()) {
            yaml.set(b.target() + ".placer", b.placer().toString());
            yaml.set(b.target() + ".amount", b.amount());
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить bounties.yml: " + ex.getMessage());
        }
    }

    public Bounty get(UUID target) { return bounties.get(target); }

    /** Все активные контракты, по убыванию суммы */
    public List<Bounty> all() {
        List<Bounty> list = new ArrayList<>(bounties.values());
        list.sort(Comparator.comparingInt(Bounty::amount).reversed());
        return list;
    }

    /**
     * Ставка/добавление к контракту.
     * Контракта нет — создаётся (placer = заказчик).
     * Контракт уже есть на этого заказчика — сумма увеличивается.
     * Контракт есть от другого заказчика — сумма добавляется, но заказчик контракта не меняется
     * (placer остаётся первым, зафиксировавшим контракт).
     * Возвращает итоговую сумму. false — превысил лимит своих контрактов.
     */
    public boolean add(UUID target, UUID placer, int amount) {
        Bounty existing = bounties.get(target);
        if (existing == null) {
            long own = bounties.values().stream().filter(b -> b.placer().equals(placer)).count();
            if (own >= plugin.getCfg().maxBountiesPerPlacer()) return false;
            bounties.put(target, new Bounty(target, placer, amount));
        } else {
            bounties.put(target, new Bounty(target, existing.placer(), existing.amount() + amount));
        }
        save();
        return true;
    }

    /** Полное снятие контракта; возвращает сумму к возврату */
    public int remove(UUID target) {
        Bounty b = bounties.remove(target);
        if (b == null) return 0;
        save();
        return b.amount();
    }

    public OfflinePlayer resolvePlayer(String name) {
        OfflinePlayer p = plugin.getServer().getOfflinePlayer(name);
        return (p.hasPlayedBefore() || p.isOnline()) ? p : null;
    }
}
