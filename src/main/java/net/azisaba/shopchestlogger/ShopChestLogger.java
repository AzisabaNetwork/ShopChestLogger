package net.azisaba.shopchestlogger;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public final class ShopChestLogger extends JavaPlugin {

    private List<UUID> adminUuids = new ArrayList<>();
    private DatabaseManager databaseManager;

    @Override
    public void onEnable() {
        databaseManager = new DatabaseManager(this);
        try {
            databaseManager.connect();
            databaseManager.initializeDatabase();
        } catch (SQLException | ClassNotFoundException e) {
            getLogger().severe("データベースの初期化に失敗しました。");
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }


        this.saveDefaultConfig();
        loadAdmins();

        if (!getDataFolder().exists()) {
            getDataFolder().mkdir();
        }

        this.getCommand("shopchestlogger").setExecutor(new ShopLoggerCommand(this));
        this.getCommand("shopchestlogger").setTabCompleter(new ShopLoggerCommand(this));
        this.getServer().getPluginManager().registerEvents(new PlayerUseShopListener(this), this);
        this.getLogger().info("ShopChestLogger has been enabled.");
    }

    @Override
    public void onDisable() {
        databaseManager.disconnect();
        this.getLogger().info("ShopChestLogger has been disabled.");
    }

    public void loadAdmins() {
        this.reloadConfig();
        List<String> admins = this.getConfig().getStringList("admins");
        this.adminUuids = admins.stream()
                .map(uuidString -> {
                    try {
                        return UUID.fromString(uuidString);
                    } catch (IllegalArgumentException exception) {
                        this.getLogger().warning("config.yml内のUUIDが無効です：" + uuidString);
                        return null;
                    }
                })
                .filter(uuid -> uuid != null)
                .collect(Collectors.toList());

    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public List<UUID> getAdminUuids() {
        return this.adminUuids;
    }
}
