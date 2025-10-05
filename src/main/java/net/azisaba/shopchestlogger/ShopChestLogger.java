package net.azisaba.shopchestlogger;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public final class ShopChestLogger extends JavaPlugin {

    private List<UUID> adminUuids = new ArrayList<>();

    @Override
    public void onEnable() {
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

    public List<UUID> getAdminUuids() {
        return this.adminUuids;
    }
}
