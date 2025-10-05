package net.azisaba.shopchestlogger;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LogSearcher {

    private final ShopChestLogger plugin;
    private final SimpleDateFormat logDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public LogSearcher(ShopChestLogger plugin) {
        this.plugin = plugin;
    }

    public static class SearchCriteria {
        public String playerName;
        public String playerUuid;
        public String type;
        public String item;
        public Long timeMillis;
        public Date date;
        public Integer radius;
        public Location searcherLocation;
        public String world;
    }

    public List<String> searchLogs(SearchCriteria criteria) {
        List<String> results = new ArrayList<>();
        File dataFolder = new File(plugin.getDataFolder(), "data");
        File[] logFiles = dataFolder.listFiles((dir, name) -> name.endsWith(".yml"));

        if (logFiles == null) {
            return results;
        }

        for (File logFile : logFiles) {
            if (criteria.date != null) {
                SimpleDateFormat fileDateFormat = new SimpleDateFormat("yyyy-MM-dd");
                if (!logFile.getName().equals(fileDateFormat.format(criteria.date) + ".yml")) {
                    continue;
                }
            }

            YamlConfiguration logConfig = YamlConfiguration.loadConfiguration(logFile);
            List<Map<?, ?>> logs = logConfig.getMapList("logs");

            for (Map<?, ?> logEntry : logs) {
                if (matches(logEntry, criteria)) {
                    results.add(formatLogEntry(logEntry));
                }
            }
        }
        return results;
    }

    private boolean matches(Map<?, ?> logEntry, SearchCriteria criteria) {
        // (player, uuid, type, item, world, time checks are unchanged)
        if (criteria.playerName != null) {
            String name = (String) logEntry.get("player");
            if (name == null || !name.equalsIgnoreCase(criteria.playerName)) return false;
        }
        if (criteria.playerUuid != null) {
            String uuid = (String) logEntry.get("UUID");
            if (uuid == null || !uuid.equalsIgnoreCase(criteria.playerUuid)) return false;
        }
        if (criteria.type != null) {
            String type = (String) logEntry.get("type");
            if (type == null || !type.equalsIgnoreCase(criteria.type)) return false;
        }
        if (criteria.item != null) {
            String searchInput = criteria.item.toLowerCase();
            String itemId = (String) logEntry.get("item");
            boolean idMatch = (itemId != null && itemId.toLowerCase().contains(searchInput));
            String itemNameWithColor = (String) logEntry.get("itemName");
            boolean nameMatch = false;
            if (itemNameWithColor != null) {
                String strippedItemName = ChatColor.stripColor(itemNameWithColor);
                nameMatch = strippedItemName.toLowerCase().contains(searchInput);
            }
            if (!idMatch && !nameMatch) {
                return false;
            }
        }
        if (criteria.world != null) {
            String logWorld = (String) logEntry.get("world");
            if (logWorld == null || !logWorld.equalsIgnoreCase(criteria.world)) {
                return false;
            }
        }
        try {
            Date logDate = logDateFormat.parse((String) logEntry.get("date"));
            if (criteria.timeMillis != null) {
                if (System.currentTimeMillis() - logDate.getTime() > criteria.timeMillis) return false;
            }
        } catch (ParseException e) { return false; }

        if (criteria.radius != null && criteria.searcherLocation != null) {
            String logWorldName = (String) logEntry.get("world");
            if (logWorldName == null) return false;
            if (criteria.searcherLocation.getWorld() == null || !criteria.searcherLocation.getWorld().getName().equalsIgnoreCase(logWorldName)) {
                return false;
            }

            String locationString = (String) logEntry.get("location");
            if (locationString == null) return false;

            String[] locParts;
            if (locationString.contains(",")) {
                locParts = locationString.split(",");
            } else {
                locParts = locationString.split("-");
            }

            if (locParts.length < 3) return false;

            try {
                double x = Double.parseDouble(locParts[0].trim());
                double y = Double.parseDouble(locParts[1].trim());
                double z = Double.parseDouble(locParts[2].trim());
                Location logLocation = new Location(criteria.searcherLocation.getWorld(), x, y, z);
                if (logLocation.distance(criteria.searcherLocation) > criteria.radius) {
                    return false;
                }
            } catch (Exception e) { return false; }
        }
        return true;
    }

    public static Long parseTime(String timeString) {
        Pattern pattern = Pattern.compile("(\\d+)([smhdw])");
        Matcher matcher = pattern.matcher(timeString.toLowerCase());

        if (matcher.matches()) {
            long value = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2);

            switch (unit) {
                case "s": return TimeUnit.SECONDS.toMillis(value);
                case "m": return TimeUnit.MINUTES.toMillis(value);
                case "h": return TimeUnit.HOURS.toMillis(value);
                case "d": return TimeUnit.DAYS.toMillis(value);
                case "w": return TimeUnit.DAYS.toMillis(value * 7);
            }
        }
        return null;
    }

    private String formatLogEntry(Map<?, ?> logEntry) {
        String date = (String) logEntry.get("date");
        String player = (String) logEntry.get("player");
        String vendor = (String) logEntry.get("vendor");
        String itemName = (String) logEntry.get("itemName");
        if (itemName == null || itemName.isEmpty()) {
            itemName = (String) logEntry.get("item");
        }
        Object amountObj = logEntry.get("amount");
        int amount = (amountObj instanceof Number) ? ((Number) amountObj).intValue() : 0;
        Object priceObj = logEntry.get("price");
        double price = (priceObj instanceof Number) ? ((Number) priceObj).doubleValue() : 0.0;
        String world = (String) logEntry.get("world");
        String location = (String) logEntry.get("location");
        String type = (String) logEntry.get("type");

        if ("buy".equalsIgnoreCase(type)) {
            return String.format("§e[%s] §b%s§fが§b%s§fから§d%s§7(x%d)§fを§c%.1f§fで購入しました§7@%s",
                    date, player, vendor, itemName, amount, price, location);
        } else {
            return String.format("§e[%s] §b%s§fが§b%s§fへ§d%s§7(x%d)§fを§a%.1f§fで売却しました§7@%s",
                    date, player, vendor, itemName, amount, price, location);
        }
    }
}
