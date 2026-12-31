package ru.maksim.auction;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** GUI аукциона ("Аукцион") и почты ("Почта") */
public class AuctionGUI implements Listener {

    public static final int PAGE_SIZE = 45;
    private static final String MARKET_TITLE = "§8Аукцион";
    private static final String MAIL_TITLE = "§8Почта";

    private final AuctionPlugin plugin;

    public AuctionGUI(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    // ---- рынок ----

    public static void openMarket(AuctionPlugin plugin, Player p, int page) {
        List<AuctionManager.Lot> all = plugin.getAuction().all();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        Inventory inv = Bukkit.createInventory(null, 54, MARKET_TITLE + " §7(" + (page + 1) + "/" + pages + ")");

        int from = page * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        long now = System.currentTimeMillis();
        for (int i = from; i < to; i++) {
            AuctionManager.Lot lot = all.get(i);
            long leftMs = Math.max(0, lot.expiresAt - now);
            long hours = leftMs / 3_600_000;
            long minutes = (leftMs % 3_600_000) / 60_000;

            ItemStack display = lot.item.clone();
            var meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add("§8§m                    ");
            lore.add("§7Цена: §6" + lot.price + "$");
            var seller = Bukkit.getOfflinePlayer(lot.seller);
            lore.add("§7Продавец: §f" + (seller.getName() != null ? seller.getName() : "???"));
            lore.add("§7Истекает через: §e" + (hours >= 24 ? (hours / 24) + " дн. " : "") + (hours % 24) + " ч. " + minutes + " мин.");
            lore.add("");
            lore.add(lot.seller.equals(p.getUniqueId()) ? "§cЭто твой лот" : "§aЛКМ — купить");
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(i - from, display);
        }

        if (page > 0) inv.setItem(45, arrow("§e← Назад"));
        inv.setItem(49, panel("§7Лотов: §f" + all.size()));
        inv.setItem(53, arrow("§eВперёд →"));

        p.openInventory(inv);
    }

    // ---- почта ----

    public static void openMail(AuctionPlugin plugin, Player p, int page) {
        List<ItemStack> items = plugin.getAuction().mailOf(p.getUniqueId());
        int pages = Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        Inventory inv = Bukkit.createInventory(null, 54, MAIL_TITLE + " §7(" + (page + 1) + "/" + pages + ")");

        int from = page * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, items.size());
        for (int i = from; i < to; i++) {
            ItemStack display = items.get(i).clone();
            var meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add("§8§m                    ");
            lore.add("§eЛКМ — забрать");
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(i - from, display);
        }

        if (page > 0) inv.setItem(45, arrow("§e← Назад"));
        inv.setItem(49, panel("§7Предметов: §f" + items.size()));
        if (page < pages - 1) inv.setItem(53, arrow("§eВперёд →"));

        p.openInventory(inv);
    }

    private static ItemStack arrow(String name) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack panel(String name) {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return item;
    }

    // ---- клики ----

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();
        boolean market = title.startsWith(MARKET_TITLE);
        boolean mail = title.startsWith(MAIL_TITLE);
        if (!market && !mail) return;
        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR || clicked.getType() == Material.GRAY_STAINED_GLASS_PANE) return;

        int cur = currentFromTitle(title);
        int pages = maxFromTitle(title);

        int raw = e.getRawSlot();
        if (raw == 45) { if (cur > 0) { if (market) openMarket(plugin, p, cur - 1); else openMail(plugin, p, cur - 1); } return; }
        if (raw == 53) { if (cur < pages - 1) { if (market) openMarket(plugin, p, cur + 1); else openMail(plugin, p, cur + 1); } return; }
        if (raw == 49) { p.closeInventory(); return; }
        if (raw < 0 || raw >= PAGE_SIZE) return;

        int index = cur * PAGE_SIZE + raw;
        var auction = plugin.getAuction();

        if (market) {
            List<AuctionManager.Lot> all = auction.all();
            if (index >= all.size()) return;
            AuctionManager.Lot lot = all.get(index);
            if (lot.seller.equals(p.getUniqueId())) return; // свой лот не купить

            String error = auction.buy(p.getUniqueId(), lot.id);
            if (error != null) {
                p.sendMessage(error);
                return;
            }
            ItemStack item = lot.item.clone();
            var leftover = p.getInventory().addItem(item);
            if (!leftover.isEmpty()) {
                // места нет — полный откат: деньги обратно, лот обратно продавцу
                plugin.getEconomy().deposit(p.getUniqueId(), lot.price);
                plugin.getEconomy().save();
                auction.add(lot.seller, lot.item, lot.price);
                p.sendMessage(plugin.msg("inventory-full"));
                return;
            }
            p.sendMessage(plugin.msg("sold-to-you").replace("{price}", String.valueOf(lot.price)));
            p.closeInventory();
            openMarket(plugin, p, cur);
        } else {
            List<ItemStack> items = auction.mailOf(p.getUniqueId());
            if (index >= items.size()) return;
            ItemStack item = items.get(index).clone();
            var leftover = p.getInventory().addItem(item);
            if (!leftover.isEmpty()) {
                p.sendMessage(plugin.msg("inventory-full"));
                return;
            }
            auction.takeMail(p.getUniqueId(), index);
            openMail(plugin, p, cur);
        }
    }

    private static int currentFromTitle(String title) {
        try {
            String in = title.substring(title.indexOf('(') + 1);
            return Integer.parseInt(in.split("/")[0].trim()) - 1;
        } catch (Exception ex) {
            return 0;
        }
    }

    private static int maxFromTitle(String title) {
        try {
            String in = title.substring(title.indexOf('(') + 1);
            return Integer.parseInt(in.split("/")[1].replace(")", "").trim());
        } catch (Exception ex) {
            return 1;
        }
    }
}
