package net.azisaba.shopchestlogger;

import de.epiceric.shopchest.event.ShopBuySellEvent;
import de.epiceric.shopchest.shop.Shop;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class PlayerUseShopListener implements Listener {

    private final ShopChestLogger plugin;
    private final SimpleDateFormat logDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public PlayerUseShopListener(ShopChestLogger plugin) {
        this.plugin = plugin;
    }


    @EventHandler
    public void useShop(ShopBuySellEvent event) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            logAndNotify(event);
        });
    }

    private void logAndNotify(ShopBuySellEvent event) {
        Player player = event.getPlayer();
        Shop shop = event.getShop();
        String type = event.getType().toString().toLowerCase();
        ItemStack item = shop.getProduct().getItemStack();
        int amount = shop.getProduct().getAmount();
        double price = event.getNewPrice();

        String vendorName;
        String vendorUuid;
        if (shop.getShopType() == Shop.ShopType.ADMIN) {
            vendorName = "AdminShop";
            vendorUuid = "00000000-0000-0000-0000-000000000000";
        } else {
            vendorName = shop.getVendor().getName();
            vendorUuid = shop.getVendor().getUniqueId().toString();
        }

        String itemName = getItemName(item);

        plugin.getDatabaseManager().insertLog(
                System.currentTimeMillis(), player, vendorName, vendorUuid, type,
                item.getType().toString(), itemName, amount, price, shop.getLocation()
        );

        String messageForPlayers = createFormattedMessage(player, shop, vendorName, type, itemName, amount, price);
        String messageForConsole = ChatColor.stripColor(messageForPlayers);
        writeToTextFile(messageForConsole);
        notifyAdminsAndConsole(messageForPlayers, messageForConsole);
    }

    private String getItemName(ItemStack item) {
        if (item.hasItemMeta()) {
            ItemMeta meta = item.getItemMeta();
            if (meta.hasDisplayName()) {
                return meta.getDisplayName();
            }
        }
        return item.getType().toString();
    }

    private String createFormattedMessage(Player player, Shop shop, String vendorName, String type, String itemName, int amount, double price) {
        String locationStr = shop.getLocation().getWorld().getName() + "," + shop.getLocation().getBlockX() + "," + shop.getLocation().getBlockY() + "," + shop.getLocation().getBlockZ();

        if (type.equals("buy")) {
            return String.format("§e[%s] §b%s§fが§b%s§fから§d%s §7(x%d)§fを§c%.1f§fで購入しました@%s",
                    logDateFormat.format(new Date()), player.getName(), vendorName, itemName, amount, price, locationStr);
        } else {
            return String.format("§e[%s] §b%s§fが§b%s§fへ§d%s §7(x%d)§fを§a%.1f§fで売却しました@%s",
                    logDateFormat.format(new Date()), player.getName(), vendorName, itemName, amount, price, locationStr);
        }
    }

    private void writeToTextFile(String logMessage) {
        SimpleDateFormat fileDateFormat = new SimpleDateFormat("yyyy-MM-dd");
        String date = fileDateFormat.format(new Date());
        try (FileWriter fw = new FileWriter(new File(plugin.getDataFolder(), date + ".log"), true);
             PrintWriter pw = new PrintWriter(fw)) {
            pw.println(logMessage);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void notifyAdminsAndConsole(String messageForPlayers, String messageForConsole) {
        plugin.getLogger().info(messageForConsole);
        for (UUID adminUuid : plugin.getAdminUuids()) {
            Player admin = plugin.getServer().getPlayer(adminUuid);
            if (admin != null && admin.isOnline()) {
                admin.sendMessage(messageForPlayers);
            }
        }
    }
}
