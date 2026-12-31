package ru.maksim.auction;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Level;

public class AuctionManager {

    public static final long DAY_MS = 86_400_000L;

    public static final class Lot {
        public final UUID id;
        public final UUID seller;
        public final ItemStack item;
        public final int price;
        public final long expiresAt;

        Lot(UUID id, UUID seller, ItemStack item, int price, long expiresAt) {
            this.id = id;
            this.seller = seller;
            this.item = item;
            this.price = price;
            this.expiresAt = expiresAt;
        }
    }

    private final AuctionPlugin plugin;
    private final File file;
    // id -> lot
    private final Map<UUID, Lot> lots = new TreeMap<>();
    // player -> items waiting in mail (expired lots)
    private final Map<UUID, List<ItemStack>> mail = new TreeMap<>();

    public AuctionManager(AuctionPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auction.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            if (key.startsWith("lot.")) {
                try {
                    UUID id = UUID.fromString(key.substring(4));
                    UUID seller = UUID.fromString(yaml.getString(key + ".seller", ""));
                    ItemStack item = deserialize(yaml.getString(key + ".item", ""));
                    int price = yaml.getInt(key + ".price");
                    long expiresAt = yaml.getLong(key + ".expiresAt");
                    if (item != null && price > 0) {
                        lots.put(id, new Lot(id, seller, item, price, expiresAt));
                    }
                } catch (Exception ex) {
                    plugin.getLogger().warning("Битый лот " + key + ": " + ex.getMessage());
                }
            } else if (key.startsWith("mail.")) {
                try {
                    UUID player = UUID.fromString(key.substring(5));
                    List<String> raw = yaml.getStringList(key);
                    List<ItemStack> items = new ArrayList<>();
                    for (String s : raw) {
                        ItemStack item = deserialize(s);
                        if (item != null) items.add(item);
                    }
                    if (!items.isEmpty()) mail.put(player, items);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Битая почта " + key + ": " + ex.getMessage());
                }
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Lot lot : lots.values()) {
            String key = "lot." + lot.id;
            yaml.set(key + ".seller", lot.seller.toString());
            yaml.set(key + ".item", serialize(lot.item));
            yaml.set(key + ".price", lot.price);
            yaml.set(key + ".expiresAt", lot.expiresAt);
        }
        for (Map.Entry<UUID, List<ItemStack>> e : mail.entrySet()) {
            List<String> raw = new ArrayList<>();
            for (ItemStack item : e.getValue()) raw.add(serialize(item));
            yaml.set("mail." + e.getKey(), raw);
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить auction.yml: " + ex.getMessage());
        }
    }

    private static String serialize(ItemStack item) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            BukkitObjectOutputStream oos = new BukkitObjectOutputStream(out);
            oos.writeObject(item);
            oos.close();
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ItemStack deserialize(String base64) {
        if (base64 == null || base64.isEmpty()) return null;
        try {
            ByteArrayInputStream in = new ByteArrayInputStream(Base64.getDecoder().decode(base64));
            BukkitObjectInputStream ois = new BukkitObjectInputStream(in);
            Object obj = ois.readObject();
            ois.close();
            return (ItemStack) obj;
        } catch (Exception ex) {
            return null;
        }
    }

    // ---- лоты ----

    public List<Lot> all() {
        List<Lot> list = new ArrayList<>(lots.values());
        list.sort(Comparator.comparingLong(l -> l.expiresAt));
        return list;
    }

    public int countBySeller(UUID seller) {
        return (int) lots.values().stream().filter(l -> l.seller.equals(seller)).count();
    }

    public int maxLotsPerPlayer() {
        return plugin.getConfig().getInt("max-lots-per-player", 10);
    }

    public boolean add(UUID seller, ItemStack item, int price) {
        UUID id = UUID.randomUUID();
        long expiresAt = System.currentTimeMillis()
                + plugin.getConfig().getInt("lot-days", 2) * DAY_MS;
        lots.put(id, new Lot(id, seller, item, price, expiresAt));
        save();
        return true;
    }

    /** Покупка лота; null — успех, иначе строка с причиной */
    public String buy(UUID buyer, UUID lotId) {
        Lot lot = lots.get(lotId);
        if (lot == null) return plugin.msg("mail-empty").isEmpty() ? "§cЛот не найден" : "§cЛот уже не существует";
        if (lot.seller.equals(buyer)) return "§cНельзя купить свой лот";
        EconomyManager eco = plugin.getEconomy();
        if (!eco.withdraw(buyer, lot.price)) {
            return plugin.msg("not-enough-money")
                    .replace("{need}", String.valueOf(lot.price))
                    .replace("{have}", String.valueOf(eco.get(buyer)));
        }
        lots.remove(lotId);
        save();

        int fee = lot.price * plugin.getConfig().getInt("sale-fee-percent", 0) / 100;
        eco.deposit(lot.seller, lot.price - fee);
        eco.save();

        var seller = Bukkit.getOfflinePlayer(lot.seller);
        String name = seller.getName() != null ? seller.getName() : lot.seller.toString();
        var online = seller.getPlayer();
        if (online != null) {
            online.sendMessage(plugin.msg("item-sold")
                    .replace("{buyer}", Bukkit.getOfflinePlayer(buyer).getName())
                    .replace("{price}", String.valueOf(lot.price)));
        }
        return null;
    }

    public Lot getLot(UUID id) { return lots.get(id); }

    public ItemStack takeLotItem(UUID lotId) {
        Lot lot = lots.remove(lotId);
        if (lot == null) return null;
        save();
        return lot.item;
    }

    // ---- почта (истёкшие лоты) ----

    public List<ItemStack> mailOf(UUID player) {
        return mail.getOrDefault(player, new ArrayList<>());
    }

    public void addToMail(UUID player, ItemStack item) {
        mail.computeIfAbsent(player, k -> new ArrayList<>()).add(item);
        save();
    }

    public ItemStack takeMail(UUID player, int index) {
        List<ItemStack> items = mail.get(player);
        if (items == null || index < 0 || index >= items.size()) return null;
        ItemStack item = items.remove(index);
        if (items.isEmpty()) mail.remove(player);
        save();
        return item;
    }

    /** Перенести истёкшие лоты в почту продавцов; если online — уведомить */
    public void processExpired(UUID notifyPlayerOnly) {
        long now = System.currentTimeMillis();
        List<Lot> expired = new ArrayList<>();
        for (Lot lot : lots.values()) {
            if (lot.expiresAt <= now) expired.add(lot);
        }
        for (Lot lot : expired) {
            lots.remove(lot.id);
            addToMail(lot.seller, lot.item);
            var online = Bukkit.getPlayer(lot.seller);
            if (online != null && (notifyPlayerOnly == null || notifyPlayerOnly.equals(lot.seller))) {
                online.sendMessage(plugin.msg("lot-expired"));
            }
        }
        if (!expired.isEmpty()) save();
    }
}
