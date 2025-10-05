package net.azisaba.shopchestlogger;

import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

public class ShopLoggerCommand implements CommandExecutor, TabCompleter {

    private final ShopChestLogger plugin;
    private final LogSearcher logSearcher;

    public ShopLoggerCommand(ShopChestLogger plugin) {
        this.plugin = plugin;
        this.logSearcher = new LogSearcher(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "on":
                handleNotifyOn(sender);
                break;
            case "off":
                handleNotifyOff(sender);
                break;
            case "reload":
                handleReload(sender);
                break;
            case "lookup":
                handleLookup(sender, Arrays.copyOfRange(args, 1, args.length));
                break;
            default:
                sendHelp(sender);
                break;
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "--- ShopChestLogger コマンドヘルプ ---");
        if (sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.AQUA + "/scl on" + ChatColor.GRAY + " - ログ通知を有効にします。");
            sender.sendMessage(ChatColor.AQUA + "/scl off" + ChatColor.GRAY + " - ログ通知を無効にします。");
        }
        if (sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.AQUA + "/scl reload" + ChatColor.GRAY + " - 設定ファイルをリロードします。");
            sender.sendMessage(ChatColor.AQUA + "/scl lookup <options>" + ChatColor.GRAY + " - ログを検索します。");
        }
    }

    private void handleNotifyOn(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "このコマンドはプレイヤーのみ使用できます。");
            return;
        }
        if (!sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.RED + "このコマンドを実行する権限がありません。");
            return;
        }

        Player player = (Player) sender;
        UUID uuid = player.getUniqueId();
        List<String> admins = plugin.getConfig().getStringList("admins");

        if (!admins.contains(uuid.toString())) {
            admins.add(uuid.toString());
            plugin.getConfig().set("admins", admins);
            plugin.saveConfig();
            plugin.loadAdmins();
            player.sendMessage(ChatColor.GREEN + "あなたはログ通知リストに追加されました。");
        } else {
            player.sendMessage(ChatColor.RED + "すでにログ通知リストに登録されています。");
        }
    }

    private void handleNotifyOff(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "このコマンドはプレイヤーのみ使用できます。");
            return;
        }
        if (!sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.RED + "このコマンドを実行する権限がありません。");
            return;
        }

        Player player = (Player) sender;
        UUID uuid = player.getUniqueId();
        List<String> admins = plugin.getConfig().getStringList("admins");

        if (admins.contains(uuid.toString())) {
            admins.remove(uuid.toString());
            plugin.getConfig().set("admins", admins);
            plugin.saveConfig();
            plugin.loadAdmins();
            player.sendMessage(ChatColor.GREEN + "あなたはログ通知リストから削除されました。");
        } else {
            player.sendMessage(ChatColor.RED + "あなたはログ通知リストに登録されていません。");
        }
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.RED + "このコマンドを実行する権限がありません。");
            return;
        }
        plugin.reloadConfig();
        plugin.loadAdmins();
        sender.sendMessage(ChatColor.GREEN + "Configを再読み込みしました。");
    }

    private void handleLookup(CommandSender sender, String[] args) {
        if (!sender.hasPermission("shopchestlogger.admin")) {
            sender.sendMessage(ChatColor.RED + "このコマンドを実行する権限がありません。");
            return;
        }

        if (Arrays.stream(args).anyMatch(arg -> arg.toLowerCase().startsWith("radius:")) && !(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "radiusオプションはプレイヤーのみが使用できます。");
            return;
        }

        LogSearcher.SearchCriteria criteria = new LogSearcher.SearchCriteria();
        if (!parseLookupArgs(sender, args, criteria)) {
            return;
        }

        sender.sendMessage(ChatColor.YELLOW + "ログを検索しています...");
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            List<String> results = logSearcher.searchLogs(criteria);
            sender.sendMessage(ChatColor.GREEN + "--- ログ検索結果 (" + results.size() + "件) ---");
            if (results.isEmpty()) {
                sender.sendMessage(ChatColor.GRAY + "指定された条件に一致するログは見つかりませんでした。");
            } else {
                results.forEach(sender::sendMessage);
            }
        });
    }

    private boolean parseLookupArgs(CommandSender sender, String[] args, LogSearcher.SearchCriteria criteria) {
        for (String arg : args) {
            String[] parts = arg.split(":", 2);
            if (parts.length != 2) {
                sender.sendMessage(ChatColor.RED + "引数の形式が不正です: " + arg + " (正しくは key:value)");
                return false;
            }
            String key = parts[0].toLowerCase();
            String value = parts[1];

            switch (key) {
                case "player": criteria.playerName = value; break;
                case "uuid": criteria.playerUuid = value; break;
                case "type":
                    if (!value.equalsIgnoreCase("buy") && !value.equalsIgnoreCase("sell")) {
                        sender.sendMessage(ChatColor.RED + "typeにはbuyまたはsellを指定してください。");
                        return false;
                    }
                    criteria.type = value;
                    break;
                case "include": criteria.item = value; break;
                case "time":
                    Long millis = LogSearcher.parseTime(value);
                    if (millis == null) {
                        sender.sendMessage(ChatColor.RED + "timeの形式が不正です。例: 10m, 1h, 3d");
                        return false;
                    }
                    criteria.timeMillis = millis;
                    break;
                case "date":
                    try {
                        criteria.date = new SimpleDateFormat("yyyy-MM-dd").parse(value);
                    } catch (ParseException e) {
                        sender.sendMessage(ChatColor.RED + "dateの形式が不正です。例: 2025-10-04");
                        return false;
                    }
                    break;
                case "radius":
                    try {
                        criteria.radius = Integer.parseInt(value);
                        criteria.searcherLocation = ((Player) sender).getLocation();
                    } catch (NumberFormatException e) {
                        sender.sendMessage(ChatColor.RED + "radiusには数値を指定してください。");
                        return false;
                    }
                    break;
                default:
                    sender.sendMessage(ChatColor.RED + "不明なオプション: " + key);
                    return false;
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subCommands = new ArrayList<>();
            if (sender.hasPermission("shopchestlogger.admin")) {
                subCommands.addAll(Arrays.asList("on", "off"));
            }
            if (sender.hasPermission("shopchestlogger.admin")) {
                subCommands.addAll(Arrays.asList("reload", "lookup"));
            }
            StringUtil.copyPartialMatches(args[0], subCommands, completions);
        }
        else if (args.length >= 2 && args[0].equalsIgnoreCase("lookup")) {
            String lastArg = args[args.length - 1];

            if (!lastArg.contains(":")) {
                List<String> options = new ArrayList<>(Arrays.asList("player:", "uuid:", "type:", "include:", "time:", "date:", "radius:", "world:"));
                List<String> usedOptions = Arrays.stream(args, 1, args.length - 1)
                        .map(s -> s.split(":")[0].toLowerCase())
                        .collect(Collectors.toList());
                options.removeIf(opt -> usedOptions.contains(opt.replace(":", "")));

                StringUtil.copyPartialMatches(lastArg, options, completions);

            }
            else {
                String[] parts = lastArg.split(":", 2);
                String key = parts[0].toLowerCase();

                List<String> valueSuggestions = new ArrayList<>();

                switch (key) {
                    case "player":
                        valueSuggestions.addAll(plugin.getServer().getOnlinePlayers().stream()
                                .map(Player::getName)
                                .collect(Collectors.toList()));
                        break;
                    case "uuid":
                        valueSuggestions.addAll(plugin.getServer().getOnlinePlayers().stream()
                                .map(p -> p.getUniqueId().toString())
                                .collect(Collectors.toList()));
                        break;
                    case "type":
                        valueSuggestions.addAll(Arrays.asList("buy", "sell"));
                        break;
                    case "date":
                        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
                        valueSuggestions.add(sdf.format(new Date()));
                        Calendar cal = Calendar.getInstance();
                        cal.add(Calendar.DATE, -1);
                        valueSuggestions.add(sdf.format(cal.getTime()));
                        break;
                    case "time":
                        valueSuggestions.addAll(Arrays.asList("1s", "1m", "1h", "1d", "7d"));
                        break;
                    case "world":
                        valueSuggestions.addAll(plugin.getServer().getWorlds().stream()
                                .map(World::getName)
                                .collect(Collectors.toList()));
                        break;
                }

                for (String suggestion : valueSuggestions) {
                    String fullCompletion = key + ":" + suggestion;
                    if (fullCompletion.toLowerCase().startsWith(lastArg.toLowerCase())) {
                        completions.add(fullCompletion);
                    }
                }
            }
        }

        Collections.sort(completions);
        return completions;
    }
}