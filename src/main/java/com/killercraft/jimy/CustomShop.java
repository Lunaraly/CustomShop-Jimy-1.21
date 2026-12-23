package com.killercraft.jimy;

import com.killercraft.jimy.Listeners.CSInvListener;
import com.killercraft.jimy.Listeners.CSItemUseListener;
import com.killercraft.jimy.Manager.CSPAPIHooker;
import com.killercraft.jimy.Manager.CSShopHolder;
import com.killercraft.jimy.Manager.GuiShop;
import com.killercraft.jimy.Manager.PlayerPointsHook;
import com.killercraft.jimy.MySQL.CustomShopDatabase;
import com.killercraft.jimy.MySQL.CustomShopSQLUpdate;
import com.killercraft.jimy.Runnables.CSInvCooldown;
import com.killercraft.jimy.Runnables.CSMySQLRetryRunnable;
import com.killercraft.jimy.Runnables.CSRefreshRunnable;
import com.killercraft.jimy.Runnables.CSSaveDataRunnable;
import com.killercraft.jimy.Utils.CSColor;
import com.killercraft.jimy.Utils.CSUtil;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.inventory.InventoryView;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static com.killercraft.jimy.ConfigManager.CSConfig.update;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShopAPI.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;
import static com.killercraft.jimy.Utils.CSCostUtil.delCost;
import static com.killercraft.jimy.Utils.CSCostUtil.giveCost;
import static com.killercraft.jimy.Utils.CSUtil.*;

public final class CustomShop extends org.bukkit.plugin.java.JavaPlugin implements CommandExecutor, TabCompleter {

    public static String root;

    public static CustomShop plugin;
    public static CustomShopDatabase csb;

    public static Economy economy;
    public static boolean poiLoad;

    public static HashSet<String> cancelSet = new HashSet<>();
    public static HashMap<UUID, Integer> invClickCooldownMap = new HashMap<>();

    public static volatile HashMap<String, String> langMap = new HashMap<>();
    public static volatile HashMap<String, String> costMap = new HashMap<>();
    public static HashMap<String, HashMap<String, Integer>> playerData = new HashMap<>();
    public static HashMap<String, GuiShop> customShops = new HashMap<>();
    public static HashMap<String, Integer> refreshShops = new HashMap<>();

    private static final HashSet<String> safetyLock = new HashSet<>();
    private static final HashSet<String> safetyLock2 = new HashSet<>();

    public static int day;

    @Override
    public void onEnable() {
        plugin = this;
        root = getDataFolder().getAbsolutePath();
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        Plugin papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        if (papi != null) {
            try {
                boolean isLoadPAPI = new CSPAPIHooker().register();
                getLogger().info("PlaceholderAPI hook " + (isLoadPAPI ? "loaded" : "failed"));
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI hook failed: " + t);
            }
        }
        setupEconomy();
        poiLoad = PlayerPointsHook.setup();
        if (poiLoad) {
            getLogger().info("PlayerPoints hooked");
        }
        saveDefaultConfig();
        update();
        Bukkit.getScheduler().runTaskTimer(this, new CSRefreshRunnable(), 1200, 1200);
        Bukkit.getScheduler().runTaskTimer(this, new CSSaveDataRunnable(), 6000, 6000);
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, new CustomShopSQLUpdate(), 30, 30);
        } else if (CustomShopDatabase.mysqlConfigured) {
            // MySQL is configured but unreachable: retry every minute instead of staying on local data forever.
            new CSMySQLRetryRunnable().runTaskTimer(this, 1200L, 1200L);
        }
        Bukkit.getScheduler().runTaskTimer(this, new CSInvCooldown(), 2, 2);
        Bukkit.getPluginManager().registerEvents(new CSInvListener(), this);
        Bukkit.getPluginManager().registerEvents(new CSItemUseListener(), this);
    }

    private void setupEconomy() {
        RegisteredServiceProvider<Economy> economyProvider = getServer().getServicesManager().getRegistration(Economy.class);
        if (economyProvider != null) {
            economy = economyProvider.getProvider();
        } else {
            getLogger().warning("No Vault Economy provider found. Economy costs will fail until an economy plugin is installed.");
        }
    }

    private static final String ADMIN_PERMISSION = "customshop.admin";
    private static final long UPLOAD_CONFIRM_MS = 30_000L;

    private final HashMap<String, Long> uploadConfirm = new HashMap<>();

    private boolean isAdmin(CommandSender sender) {
        return !(sender instanceof Player) || sender.hasPermission(ADMIN_PERMISSION);
    }

    private boolean requireAdmin(CommandSender sender) {
        if (isAdmin(sender)) return true;
        sender.sendMessage(langMap.getOrDefault("NoPermission", "").replace("<perm>", ADMIN_PERMISSION));
        return false;
    }

    private void sendHelp(CommandSender sender, boolean admin) {
        sender.sendMessage(CSColor.color("&a=============CustomShop============="));
        sender.sendMessage(CSColor.color("&9/cshop open <商店名> &7- 打开指定商店"));
        sender.sendMessage(CSColor.color("&9/cshop costs &7- 查看自己拥有的所有货币"));
        if (admin) {
            sender.sendMessage(CSColor.color("&9/cshop reload &7- 重载插件配置"));
            sender.sendMessage(CSColor.color("&9/cshop list &7- 查看当前所有商店"));
            sender.sendMessage(CSColor.color("&9/cshop open <商店名> <玩家名> &7- 为指定玩家打开指定商店"));
            sender.sendMessage(CSColor.color("&9/cshop edit <商店名> &7- 编辑指定商店"));
            sender.sendMessage(CSColor.color("&9/cshop refresh <商店名> &7- 刷新该商店"));
            sender.sendMessage(CSColor.color("&9/cshop create <商店名> <行数1-6> &7- 创建一个新商店"));
            sender.sendMessage(CSColor.color("&9/cshop delete <商店名> &7- 删除指定商店"));
            sender.sendMessage(CSColor.color("&9/cshop givecost <玩家名> <货币id> <数量> &7- 给予指定玩家货币"));
            sender.sendMessage(CSColor.color("&9/cshop takecost <玩家名> <货币id> <数量> &7- 扣除指定玩家货币"));
            sender.sendMessage(CSColor.color("&9/cshop cost list &7- 查看所有货币列表"));
            sender.sendMessage(CSColor.color("&9/cshop cost create <货币id> <显示名> &7- 创建新货币"));
            sender.sendMessage(CSColor.color("&9/cshop cost rename <货币id> <显示名> &7- 修改货币显示名"));
            sender.sendMessage(CSColor.color("&9/cshop cost delete <货币id> <true/false> &7- 删除货币(是否清空玩家余额)"));
            sender.sendMessage(CSColor.color("&9/cshop cost clear <货币id> &7- 清空所有玩家的该货币"));
            sender.sendMessage(CSColor.color("&9/cshop upload shops|playerdata &7- 上传本地商店/玩家数据到 MySQL"));
        }
        sender.sendMessage(CSColor.color("&a=============CustomShop============="));
    }

    @Override
    public boolean onCommand(@Nonnull CommandSender sender, @Nonnull Command command, @Nonnull String label, @Nonnull String[] args) {
        if (!command.getName().equalsIgnoreCase("cshop")) return false;
        Player player = sender instanceof Player ? (Player) sender : null;
        boolean admin = isAdmin(sender);
        if (args.length < 1) {
            sendHelp(sender, admin);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload":
                if (requireAdmin(sender)) CSUtil.reloadConfig(sender);
                break;
            case "list":
                if (requireAdmin(sender)) sendList(sender);
                break;
            case "open":
                if (args.length == 2) {
                    if (player == null) {
                        sender.sendMessage(CSColor.color("&c控制台请使用 /cshop open <商店名> <玩家名>"));
                        break;
                    }
                    if (!player.hasPermission("customshop.open." + args[1])) {
                        player.sendMessage(langMap.getOrDefault("NoPermission", "").replace("<perm>", "customshop.open." + args[1]));
                        break;
                    }
                    openShop(player, args[1]);
                } else if (args.length == 3) {
                    if (!requireAdmin(sender)) break;
                    Player target = Bukkit.getPlayer(args[2]);
                    if (target == null) {
                        sender.sendMessage(CSColor.color("&c玩家不在线: " + args[2]));
                        break;
                    }
                    openShop(target, args[1]);
                } else {
                    sendHelp(sender, admin);
                }
                break;
            case "edit":
                if (args.length != 2) { sendHelp(sender, admin); break; }
                if (!requireAdmin(sender)) break;
                if (player == null) {
                    sender.sendMessage(CSColor.color("&c该命令只能由玩家执行"));
                    break;
                }
                openEditInv(player, args[1]);
                break;
            case "refresh":
                if (args.length != 2) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) refreshShop(sender, args[1]);
                break;
            case "create":
                if (args.length != 3) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) createShop(sender, args);
                break;
            case "delete":
                if (args.length != 2) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) deleteShop(sender, args[1]);
                break;
            case "costs":
                if (player == null) {
                    sender.sendMessage(CSColor.color("&c该命令只能由玩家执行"));
                    break;
                }
                sendCosts(player);
                break;
            case "cost":
                if (args.length < 2) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) handleCostCommand(sender, args);
                break;
            case "givecost":
                if (args.length != 4) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) handleGiveOrTake(sender, args, true);
                break;
            case "takecost":
                if (args.length != 4) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) handleGiveOrTake(sender, args, false);
                break;
            case "upload":
                if (args.length != 2) { sendHelp(sender, admin); break; }
                if (requireAdmin(sender)) handleUpload(sender, args[1]);
                break;
            default:
                sendHelp(sender, admin);
                break;
        }
        return true;
    }

    private void handleCostCommand(CommandSender sender, String[] args) {
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("create") && args.length == 4) {
            runCostAction(sender, () -> createCost(args[2], args[3])
                    ? langMap.getOrDefault("CostCreate", "")
                    : langMap.getOrDefault("CostCreateNull", ""));
        } else if (action.equals("delete") && args.length == 4) {
            runCostAction(sender, () -> deleteCost(args[2], Boolean.parseBoolean(args[3]))
                    ? langMap.getOrDefault("CostDelete", "")
                    : langMap.getOrDefault("CostDeleteNull", ""));
        } else if (action.equals("clear") && args.length == 3) {
            runCostAction(sender, () -> {
                clearCost(args[2]);
                return langMap.getOrDefault("CostClear", "");
            });
        } else if (action.equals("rename") && args.length == 4) {
            runCostAction(sender, () -> renameCost(args[2], args[3])
                    ? langMap.getOrDefault("CostRename", "")
                    : langMap.getOrDefault("CostRenameNull", ""));
        } else if (action.equals("list")) {
            sendCostList(sender);
        } else {
            sendHelp(sender, true);
        }
    }

    /**
     * Cost create/rename/delete/clear touch the database in MySQL mode; run them off the
     * main thread and send the result back on the main thread.
     */
    private void runCostAction(CommandSender sender, java.util.function.Supplier<String> action) {
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                String message = action.get();
                Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(message));
            });
        } else {
            sender.sendMessage(action.get());
        }
    }

    private void handleGiveOrTake(CommandSender sender, String[] args, boolean give) {
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage(CSColor.color("&c数量必须是整数"));
            return;
        }
        if (amount <= 0) {
            sender.sendMessage(CSColor.color("&c数量必须是正整数"));
            return;
        }
        String message = give
                ? giveCost(args[1], args[2], amount)
                : delCost(args[1], args[2], amount);
        if (message != null) sender.sendMessage(message);
    }

    private void handleUpload(CommandSender sender, String type) {
        if (!type.equalsIgnoreCase("shops") && !type.equalsIgnoreCase("playerdata")) {
            sender.sendMessage(CSColor.color("&c用法: /cshop upload shops|playerdata"));
            return;
        }
        if (sender instanceof Player) {
            String key = sender.getName() + ":" + type.toLowerCase(Locale.ROOT);
            long now = System.currentTimeMillis();
            Long expire = uploadConfirm.get(key);
            if (expire == null || now > expire) {
                uploadConfirm.put(key, now + UPLOAD_CONFIRM_MS);
                sender.sendMessage(CSColor.color("&a=============CustomShop============="));
                if (type.equalsIgnoreCase("shops")) {
                    sender.sendMessage(CSColor.color("&c警告:该功能会将本地商店与货币数据覆盖上传到数据库"));
                } else {
                    sender.sendMessage(CSColor.color("&c警告:该功能会将本地玩家货币数据覆盖上传到数据库"));
                }
                sender.sendMessage(CSColor.color("&c请在 30 秒内再次输入 &b/cshop upload " + type.toLowerCase(Locale.ROOT) + " &c确认执行上传"));
                sender.sendMessage(CSColor.color("&a=============CustomShop============="));
                return;
            }
            uploadConfirm.remove(key);
        }
        if (!enableMySQL) {
            sender.sendMessage(CSColor.color("&c当前没有开启数据库功能!"));
            return;
        }
        sender.sendMessage(CSColor.color("&e正在上传，请稍候..."));
        if (type.equalsIgnoreCase("shops")) {
            HashMap<String, GuiShop> snapshot = new HashMap<>(customShops);
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                boolean ok = upLoadShopCostData(snapshot);
                Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(ok
                        ? CSColor.color("&a上传完毕!")
                        : CSColor.color("&c上传失败，请查看控制台日志")));
            });
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                boolean ok = upLoadPlayerData();
                Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(ok
                        ? CSColor.color("&a上传完毕!")
                        : CSColor.color("&c上传失败，请查看控制台日志")));
            });
        }
    }

    @Override
    public List<String> onTabComplete(@Nonnull CommandSender sender, @Nonnull Command command, @Nonnull String alias, @Nonnull String[] args) {
        if (!command.getName().equalsIgnoreCase("cshop")) return Collections.emptyList();
        boolean admin = isAdmin(sender);
        List<String> base = new ArrayList<>();
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (args.length == 1) {
            base.add("open");
            base.add("costs");
            if (admin) {
                base.add("reload");
                base.add("list");
                base.add("edit");
                base.add("refresh");
                base.add("create");
                base.add("delete");
                base.add("givecost");
                base.add("takecost");
                base.add("upload");
                base.add("cost");
            }
        } else if (args.length == 2) {
            if (sub.equals("open")) {
                if (admin) {
                    base.addAll(shopNames());
                } else if (sender instanceof Player) {
                    for (String name : shopNames()) {
                        if (sender.hasPermission("customshop.open." + name)) base.add(name);
                    }
                }
            } else if (admin) {
                if (sub.equals("edit") || sub.equals("refresh") || sub.equals("delete")) {
                    base.addAll(shopNames());
                } else if (sub.equals("cost")) {
                    base.add("list");
                    base.add("create");
                    base.add("rename");
                    base.add("delete");
                    base.add("clear");
                } else if (sub.equals("upload")) {
                    base.add("shops");
                    base.add("playerdata");
                } else if (sub.equals("givecost") || sub.equals("takecost")) {
                    for (Player online : Bukkit.getOnlinePlayers()) base.add(online.getName());
                }
            }
        } else if (args.length == 3 && admin) {
            if (sub.equals("open")) {
                for (Player online : Bukkit.getOnlinePlayers()) base.add(online.getName());
            } else if (sub.equals("givecost") || sub.equals("takecost")) {
                base.addAll(costMap.keySet());
            } else if (sub.equals("cost")) {
                String action = args[1].toLowerCase(Locale.ROOT);
                if (action.equals("rename") || action.equals("delete") || action.equals("clear")) {
                    base.addAll(costMap.keySet());
                }
            } else if (sub.equals("create")) {
                for (int line = 1; line <= 6; line++) base.add(String.valueOf(line));
            }
        } else if (args.length == 4 && admin) {
            if (sub.equals("cost") && args[1].equalsIgnoreCase("delete")) {
                base.add("true");
                base.add("false");
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : base) {
            if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) result.add(option);
        }
        return result;
    }

    private Collection<String> shopNames() {
        // Avoid hitting MySQL on the main thread during tab completion.
        if (enableMySQL) return Collections.emptyList();
        return customShops.keySet();
    }

    @Override
    public void onDisable() {
        // Persist any edit sessions that are still open before shutting down.
        for (Player online : Bukkit.getOnlinePlayers()) {
            InventoryView view = online.getOpenInventory();
            if (view != null && view.getTopInventory().getHolder() instanceof CSShopHolder holder
                    && holder.getType() == CSShopHolder.Type.EDIT) {
                online.closeInventory();
            }
        }
        if (!enableMySQL) {
            saveData();
            saveShops();
            saveRefresh();
        }
    }
}
