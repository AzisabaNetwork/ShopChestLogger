package net.azisaba.shopchestlogger;

import de.epiceric.shopchest.event.ShopBuySellEvent;
import de.epiceric.shopchest.shop.Shop;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class PlayerUseShopListener implements Listener {

    private static final Logger log = LoggerFactory.getLogger(PlayerUseShopListener.class);
    private final ShopChestLogger plugin;
    private final SimpleDateFormat fileDateFormat = new SimpleDateFormat("yyyy-MM-dd");
    private final SimpleDateFormat logDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public PlayerUseShopListener(ShopChestLogger plugin) {
        this.plugin = plugin;
    }


    @EventHandler
    public void useShop(ShopBuySellEvent event) {
        String type = event.getType().toString().toLowerCase();
        logTransaction(event.getPlayer(),
                event.getShop(),
                type,
                event.getShop().getProduct().getItemStack(),
                event.getShop().getProduct().getAmount(),
                event.getNewPrice()
        );
    }

    private void logTransaction(Player player, Shop shop, String type, ItemStack item, int amount, double price) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            String date = fileDateFormat.format(new Date());
            logToYaml(date, player, shop, type, item, amount, price);
            String logMessage = createTextMessage(player, shop, type, item, amount, price);
            writeToTextFile(date, logMessage);
            notifyAdminsAndConsole(logMessage);
        });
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

    private void logToYaml(String date, Player player, Shop shop, String type, ItemStack item, int amount, double price) {
        File dataFolder = new File(plugin.getDataFolder(), "data");
        if (!dataFolder.exists()) {
            dataFolder.mkdirs();
        }
        File logFile = new File(dataFolder, date + ".yml");
        FileConfiguration logConfig = YamlConfiguration.loadConfiguration(logFile);

        List<Map<?, ?>> logs = logConfig.getMapList("logs");

        Map<String, Object> logEntry = new LinkedHashMap<>();
        Location loc = shop.getLocation();

        String vendorName;
        String vendorUuid;
        if (shop.getShopType() == Shop.ShopType.ADMIN) {
            vendorName = "AdminShop";
            vendorUuid = "00000000-0000-0000-0000-000000000000";
        } else {
            vendorName = shop.getVendor().getName();
            vendorUuid = shop.getVendor().getUniqueId().toString();
        }

        logEntry.put("date", logDateFormat.format(new Date()));
        logEntry.put("player", player.getName());
        logEntry.put("UUID", player.getUniqueId().toString());
        logEntry.put("vendor", vendorName);
        logEntry.put("vendorUUID", vendorUuid);
        logEntry.put("type", type);
        logEntry.put("material", item.getType().toString());
        logEntry.put("itemName", getItemName(item));
        logEntry.put("amount", amount);
        logEntry.put("price", price);
        if (loc.getWorld() != null) {
            logEntry.put("world", loc.getWorld().getName());
        }
        logEntry.put("location", String.format("%d,%d,%d", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));

        logs.add(logEntry);
        logConfig.set("logs", logs);

        try {
            logConfig.save(logFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save YAML log file: " + logFile.getName());
            e.printStackTrace();
        }
    }

    private String createTextMessage(Player player, Shop shop, String type, ItemStack item, int amount, double price) {
        Location loc = shop.getLocation();
        String locationStr = String.format("%d,%d,%d", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        String worldName = loc.getWorld() != null ? loc.getWorld().getName() : "unknown_world";
        String itemName = getItemName(item);

        String vendorName;
        if (shop.getShopType() == Shop.ShopType.ADMIN) {
            vendorName = "AdminShop";
        } else {
            vendorName = shop.getVendor().getName();
        }


        if (type.equals("buy")) {
            return String.format("§e[%s] §b%s§fが§b%s§fのショップで%s§7(x%d)§fを§c%.1f§fで購入しました§7@%s,%s",
                    logDateFormat.format(new Date()), player.getName(), vendorName,
                    itemName, amount, price, worldName, locationStr);
        } else {
            return String.format("§e[%s] §b%s§fが§b%s§fのショップで%s§7(x%d)§fを§a%.1f§fで売却しました§7@%s,%s",
                    logDateFormat.format(new Date()), player.getName(), vendorName,
                    itemName, amount, price, worldName, locationStr);
        }
    }

    private void writeToTextFile(String date, String logMessage) {
        File logFile = new File(plugin.getDataFolder(), date + ".log");
        try (FileWriter fw = new FileWriter(logFile, true);
             PrintWriter pw = new PrintWriter(fw)) {
            pw.println(logMessage);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not write to text log file: " + logFile.getName());
            e.printStackTrace();
        }
    }

    private void notifyAdminsAndConsole(String logMessage) {
        plugin.getLogger().info(logMessage);
        for (UUID adminUuid : plugin.getAdminUuids()) {
            Player admin = plugin.getServer().getPlayer(adminUuid);
            if (admin != null && admin.isOnline()) {
                admin.sendMessage(logMessage);
            }
        }
    }
}
