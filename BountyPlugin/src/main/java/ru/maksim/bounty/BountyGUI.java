package ru.maksim.bounty;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** GUI-список контрактов: 45 голов на страницу + стрелки пагинации */
public class BountyGUI implements Listener {

    private static final String TITLE_PREFIX = "Контракты";
    public static final int PAGE_SIZE = 45;

    private final BountyPlugin plugin;

    public BountyGUI(BountyPlugin plugin) {
        this.plugin = plugin;
    }

    public static void open(BountyPlugin plugin, Player p, int page) {
        List<BountyManager.Bounty> all = plugin.getBounties().all();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        Inventory inv = Bukkit.createInventory(null, 54,
                "§8" + TITLE_PREFIX + " §7(" + (page + 1) + "/" + pages + ")");

        int from = page * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        for (int i = from; i < to; i++) {
            BountyManager.Bounty b = all.get(i);
            var offline = Bukkit.getOfflinePlayer(b.target());
            var placer = Bukkit.getOfflinePlayer(b.placer());

            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(offline);
            meta.setDisplayName("§6" + offline.getName());
            List<String> lore = new ArrayList<>();
            lore.add("§7Награда: §6" + b.amount() + "$");
            lore.add("§7Заказчик: §f" + placer.getName());
            lore.add("");
            lore.add("§8/bounty set " + offline.getName() + " <сумма>");
            meta.setLore(lore);
            head.setItemMeta(meta);
            inv.setItem(i - from, head);
        }

        if (page > 0) inv.setItem(45, arrow("§e← Назад"));
        inv.setItem(49, panel("§7Всего контрактов: §f" + all.size()));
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

    private static ItemStack filler() {
        return panel(" ");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();
        if (!title.startsWith("§8" + TITLE_PREFIX)) return;
        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        // Заголовок всегда содержит "(X/Y)", страницы достаточно
        int cur = currentFromTitle(title);
        int pages = maxFromTitle(title);

        switch (e.getRawSlot()) {
            case 45 -> { if (cur > 0) open(plugin, p, cur - 1); }
            case 53 -> { if (cur < pages - 1) open(plugin, p, cur + 1); }
            case 49 -> p.closeInventory();
            default -> {}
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
