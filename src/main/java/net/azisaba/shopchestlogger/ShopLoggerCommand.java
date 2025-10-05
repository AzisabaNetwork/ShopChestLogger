package net.azisaba.shopchestlogger;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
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
    private final DatabaseManager databaseManager;
    private final Map<UUID, List<String>> lastSearchResults = new HashMap<>();
    private static final int RESULTS_PER_PAGE = 8;

    public ShopLoggerCommand(ShopChestLogger plugin) {
        this.plugin = plugin;
        this.databaseManager = plugin.getDatabaseManager();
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
        if (args.length == 1) {
            try {
                int page = Integer.parseInt(args[0]);
                handlePageFlip(sender, page);
                return;
            } catch (NumberFormatException e) {
            }
        }
        handleNewSearch(sender, args);
    }

    private void handleNewSearch(CommandSender sender, String[] args) {
        if (Arrays.stream(args).anyMatch(arg -> arg.toLowerCase().startsWith("radius:")) && !(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "radiusオプションはプレイヤーのみが使用できます。");
            return;
        }

        DatabaseManager.SearchCriteria criteria = new DatabaseManager.SearchCriteria();
        if (!parseLookupArgs(sender, args, criteria)) {
            return;
        }

        sender.sendMessage(ChatColor.YELLOW + "ログを検索しています...");
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            DatabaseManager.SearchResult searchResult = databaseManager.searchLogs(criteria);
            List<String> results = searchResult.formattedResults;

            if (sender instanceof Player) {
                lastSearchResults.put(((Player) sender).getUniqueId(), results);
            }

            displayPage(sender, results, 1);
        });
    }

    private void handlePageFlip(CommandSender sender, int page) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "ページめくり機能はプレイヤーのみ使用できます。");
            return;
        }
        Player player = (Player) sender;
        List<String> cachedResults = lastSearchResults.get(player.getUniqueId());

        if (cachedResults == null) {
            player.sendMessage(ChatColor.RED + "表示する検索結果がありません。初めに/scl lookup <条件>で検索してください。");
            return;
        }
        displayPage(player, cachedResults, page);
    }

    private void displayPage(CommandSender sender, List<String> results, int page) {
        int totalResults = results.size();
        if (totalResults == 0) {
            sender.sendMessage(ChatColor.GREEN + "--- ログ検索結果 (0件) ---");
            sender.sendMessage(ChatColor.GRAY + "指定された条件に一致するログは見つかりませんでした。");
            return;
        }

        int totalPages = (int) Math.ceil((double) totalResults / RESULTS_PER_PAGE);
        if (page < 1 || page > totalPages) {
            sender.sendMessage(ChatColor.RED + "無効なページ番号です。 (1-" + totalPages + ")");
            return;
        }

        sender.sendMessage(ChatColor.GREEN + "--- ログ検索結果 ("+totalResults+"件) ページ (" + page + "/" + totalPages + ") ---");

        int startIndex = (page - 1) * RESULTS_PER_PAGE;
        int endIndex = Math.min(startIndex + RESULTS_PER_PAGE, totalResults);

        for (int i = startIndex; i < endIndex; i++) {
            sender.sendMessage(results.get(i));
        }

        if (sender instanceof Player) {
            Player player = (Player) sender;
            TextComponent navigation = new TextComponent("");

            if (page > 1) {
                TextComponent prev = new TextComponent("§a<< 前のページ ");
                prev.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/scl lookup " + (page - 1)));
                prev.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("§fページ " + (page - 1) + " を表示").create()));
                navigation.addExtra(prev);
            } else {
                navigation.addExtra(new TextComponent("§7<< 前のページ "));
            }

            navigation.addExtra(new TextComponent("§e(" + page + "/" + totalPages + ")"));

            if (page < totalPages) {
                TextComponent next = new TextComponent(" §a次のページ >>");
                next.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/scl lookup " + (page + 1)));
                next.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("§fページ " + (page + 1) + " を表示").create()));
                navigation.addExtra(next);
            } else {
                navigation.addExtra(new TextComponent(" §7次のページ >>"));
            }

            player.spigot().sendMessage(navigation);
        }
    }

    private boolean parseLookupArgs(CommandSender sender, String[] args, DatabaseManager.SearchCriteria criteria) {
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
                case "vendor":
                    criteria.vendorName = value;
                    break;
                case "vendoruuid":
                    criteria.vendorUuid = value;
                    break;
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
                List<String> options = new ArrayList<>(Arrays.asList("player:", "uuid:", "vendor:", "vendoruuid:", "type:", "include:", "time:", "date:", "radius:", "world:"));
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
                    case "vendor":
                        valueSuggestions.add("AdminShop"); // AdminShopも候補に入れる
                        valueSuggestions.addAll(plugin.getServer().getOnlinePlayers().stream()
                                .map(Player::getName)
                                .collect(Collectors.toList()));
                        break;
                    case "vendoruuid":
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