package net.azisaba.shopchestlogger;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.io.File;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {

    private final ShopChestLogger plugin;
    private Connection connection;

    public DatabaseManager(ShopChestLogger plugin) {
        this.plugin = plugin;
    }

    public void connect() throws SQLException, ClassNotFoundException {
        if (connection != null && !connection.isClosed()) {
            return;
        }
        File dbFile = new File(plugin.getDataFolder(), "logs.db");
        Class.forName("org.sqlite.JDBC");
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        plugin.getLogger().info("データベースに接続しました。");
    }

    public void disconnect() {
        if (connection != null) {
            try {
                connection.close();
                plugin.getLogger().info("データベースから切断しました。");
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    public void initializeDatabase() {
        String sql = "CREATE TABLE IF NOT EXISTS shop_logs (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "timestamp INTEGER NOT NULL," +
                "player_name TEXT NOT NULL," +
                "player_uuid TEXT NOT NULL," +
                "vendor_name TEXT NOT NULL," +
                "vendor_uuid TEXT NOT NULL," +
                "type TEXT NOT NULL," +
                "item_id TEXT NOT NULL," +
                "item_name TEXT NOT NULL," +
                "item_name_stripped TEXT NOT NULL," +
                "amount INTEGER NOT NULL," +
                "price REAL NOT NULL," +
                "world TEXT NOT NULL," +
                "x INTEGER NOT NULL," +
                "y INTEGER NOT NULL," +
                "z INTEGER NOT NULL" +
                ");";
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void insertLog(long timestamp, Player player, String vendorName, String vendorUuid, String type,
                          String itemId, String itemName, int amount, double price, Location location) {
        String sql = "INSERT INTO shop_logs(timestamp, player_name, player_uuid, vendor_name, vendor_uuid, type, item_id, item_name, item_name_stripped, amount, price, world, x, y, z) " +
                "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setLong(1, timestamp);
            pstmt.setString(2, player.getName());
            pstmt.setString(3, player.getUniqueId().toString());
            pstmt.setString(4, vendorName);
            pstmt.setString(5, vendorUuid);
            pstmt.setString(6, type);
            pstmt.setString(7, itemId);
            pstmt.setString(8, itemName);
            pstmt.setString(9, ChatColor.stripColor(itemName));
            pstmt.setInt(10, amount);
            pstmt.setDouble(11, price);
            pstmt.setString(12, location.getWorld().getName());
            pstmt.setInt(13, location.getBlockX());
            pstmt.setInt(14, location.getBlockY());
            pstmt.setInt(15, location.getBlockZ());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public static class SearchResult {
        public final List<String> formattedResults;
        public final int totalCount;

        public SearchResult(List<String> formattedResults, int totalCount) {
            this.formattedResults = formattedResults;
            this.totalCount = totalCount;
        }
    }

    public static class SearchCriteria {
        public String playerName, playerUuid, type, item, world;
        public Long timeMillis;
        public java.util.Date date;
        public Integer radius;
        public Location searcherLocation;
        public String vendorName;
        public String vendorUuid;
    }

    public SearchResult searchLogs(SearchCriteria criteria) {
        List<String> results = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM shop_logs WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (criteria.playerName != null) {
            sql.append(" AND player_name = ?");
            params.add(criteria.playerName);
        }
        if (criteria.playerUuid != null) {
            sql.append(" AND player_uuid = ?");
            params.add(criteria.playerUuid);
        }
        if (criteria.vendorName != null) {
            sql.append(" AND vendor_name = ?");
            params.add(criteria.vendorName);
        }
        if (criteria.vendorUuid != null) {
            sql.append(" AND vendor_uuid = ?");
            params.add(criteria.vendorUuid);
        }
        if (criteria.type != null) {
            sql.append(" AND type = ?");
            params.add(criteria.type);
        }
        if (criteria.world != null) {
            sql.append(" AND world = ?");
            params.add(criteria.world);
        }
        if (criteria.item != null) {
            sql.append(" AND (item_id LIKE ? OR item_name_stripped LIKE ?)");
            params.add("%" + criteria.item + "%");
            params.add("%" + ChatColor.stripColor(criteria.item) + "%");
        }
        if (criteria.timeMillis != null) {
            sql.append(" AND timestamp >= ?");
            params.add(System.currentTimeMillis() - criteria.timeMillis);
        }
        if (criteria.date != null) {
            sql.append(" AND timestamp >= ? AND timestamp < ?");
            params.add(criteria.date.getTime());
            params.add(criteria.date.getTime() + 86400000);
        }
        if (criteria.radius != null && criteria.searcherLocation != null) {
            sql.append(" AND world = ?");
            params.add(criteria.searcherLocation.getWorld().getName());
        }
        sql.append(" ORDER BY timestamp DESC");

        try (PreparedStatement pstmt = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                pstmt.setObject(i + 1, params.get(i));
            }
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                if (criteria.radius != null && criteria.searcherLocation != null) {
                    Location logLocation = new Location(criteria.searcherLocation.getWorld(),
                            rs.getInt("x"), rs.getInt("y"), rs.getInt("z"));
                    if (logLocation.distance(criteria.searcherLocation) > criteria.radius) {
                        continue;
                    }
                }
                results.add(formatLogEntry(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return new SearchResult(results, results.size());
    }

    private String formatLogEntry(ResultSet rs) throws SQLException {
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(rs.getLong("timestamp")));
        String player = rs.getString("player_name");
        String vendor = rs.getString("vendor_name");
        String itemName = rs.getString("item_name");
        int amount = rs.getInt("amount");
        double price = rs.getDouble("price");
        String location = rs.getString("world") + " " + rs.getInt("x") + "," + rs.getInt("y") + "," + rs.getInt("z");
        String type = rs.getString("type");

        if ("buy".equalsIgnoreCase(type)) {
            return String.format("§e[%s] §b%s§fが§b%s§fから§d%s §7(x%d)§fを§c%.1f§fで購入しました§7@%s",
                    date, player, vendor, itemName, amount, price, location);
        } else {
            return String.format("§§e[%s] §b%s§fが§b%s§fへ§d%s§ 7(x%d)§fを§a%.1f§fで売却しました§7@%s",
                    date, player, vendor, itemName, amount, price, location);
        }
    }
}
