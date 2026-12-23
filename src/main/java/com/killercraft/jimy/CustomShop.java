package com.killercraft.jimy;

import com.killercraft.jimy.Listeners.CSInvListener;
import com.killercraft.jimy.Listeners.CSItemUseListener;
import com.killercraft.jimy.Manager.CSPAPIHooker;
import com.killercraft.jimy.Manager.GuiShop;
import com.killercraft.jimy.Manager.PlayerPointsHook;
import com.killercraft.jimy.MySQL.CustomShopDatabase;
import com.killercraft.jimy.MySQL.CustomShopSQLUpdate;
import com.killercraft.jimy.Runnables.CSInvCooldown;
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
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import javax.annotation.Nonnull;
import java.util.ArrayList;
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
    public static volatile HashMap<String, HashMap<String, Integer>> hookPlayerData = new HashMap<>();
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

        if (sender instanceof Player) {
            Player player = (Player) sender;
            boolean admin = player.isOp();
            if (args.length < 1) {
                sendHelp(player, admin);
                return true;
            }
            if (args[0].equalsIgnoreCase("reload")) {
                if (!player.isOp()) return true;
                CSUtil.reloadConfig(player);
            } else if (args[0].equalsIgnoreCase("list")) {
                if (!player.isOp()) return true;
                sendList(player);
            } else if (args[0].equalsIgnoreCase("open")) {
                if (args.length == 2) {
                    if (!player.hasPermission("customshop.open." + args[1])) {
                        player.sendMessage(langMap.getOrDefault("NoPermission", "").replace("<perm>", "customshop.open." + args[1]));
                        return true;
                    }
                    openShop(player, args[1]);
                } else if (args.length == 3) {
                    if (!player.isOp()) return true;
                    Player target = Bukkit.getPlayer(args[2]);
                    if (target == null) return true;
                    openShop(target, args[1]);
                }
            } else if (args[0].equalsIgnoreCase("edit") && args.length == 2) {
                if (!player.isOp()) return true;
                openEditInv(player, args[1]);
            } else if (args[0].equalsIgnoreCase("refresh") && args.length == 2) {
                if (!player.isOp()) return true;
                refreshShop(player, args[1]);
            } else if (args[0].equalsIgnoreCase("create") && args.length == 3) {
                if (!player.isOp()) return true;
                createShop(player, args);
            } else if (args[0].equalsIgnoreCase("delete") && args.length == 2) {
                if (!player.isOp()) return true;
                deleteShop(player, args[1]);
            } else if (args[0].equalsIgnoreCase("costs") && args.length == 1) {
                sendCosts(player);
            } else if (args[0].equalsIgnoreCase("cost") && args.length >= 2) {
                if (!player.isOp()) return true;
                handleCostCommand(player, args);
            } else if (args[0].equalsIgnoreCase("givecost") && args.length == 4) {
                if (!player.isOp()) return true;
                handleGiveOrTake(player, args, true);
            } else if (args[0].equalsIgnoreCase("takecost") && args.length == 4) {
                if (!player.isOp()) return true;
                handleGiveOrTake(player, args, false);
            } else if (args[0].equalsIgnoreCase("upload") && args.length == 2) {
                if (!player.isOp()) return true;
                handleUpload(player, args[1]);
            } else {
                sendHelp(player, admin);
            }
            return true;
        }

        // Console
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            CSUtil.reloadConfig(sender);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("open")) {
            Player target = Bukkit.getPlayer(args[2]);
            if (target != null) openShop(target, args[1]);
        } else if (args.length == 4 && args[0].equalsIgnoreCase("givecost")) {
            handleGiveOrTake(sender, args, true);
        } else if (args.length == 4 && args[0].equalsIgnoreCase("takecost")) {
            handleGiveOrTake(sender, args, false);
        } else {
            sender.sendMessage(CSColor.color("&cUsage: /cshop reload|open|givecost|takecost"));
        }
        return true;
    }

    private void handleCostCommand(Player player, String[] args) {
        if (args[1].equalsIgnoreCase("create") && args.length == 4) {
            player.sendMessage(createCost(args[2], args[3])
                    ? langMap.getOrDefault("CostCreate", "")
                    : langMap.getOrDefault("CostCreateNull", ""));
        } else if (args[1].equalsIgnoreCase("delete") && args.length == 4) {
            player.sendMessage(deleteCost(args[2], Boolean.parseBoolean(args[3]))
                    ? langMap.getOrDefault("CostDelete", "")
                    : langMap.getOrDefault("CostDeleteNull", ""));
        } else if (args[1].equalsIgnoreCase("clear") && args.length == 3) {
            clearCost(args[2]);
            player.sendMessage(langMap.getOrDefault("CostClear", ""));
        } else if (args[1].equalsIgnoreCase("rename") && args.length == 4) {
            player.sendMessage(renameCost(args[2], args[3])
                    ? langMap.getOrDefault("CostRename", "")
                    : langMap.getOrDefault("CostRenameNull", ""));
        } else if (args[1].equalsIgnoreCase("list")) {
            sendCostList(player);
        } else {
            sendHelp(player, true);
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
        String message = give
                ? giveCost(args[1], args[2], amount)
                : delCost(args[1], args[2], amount);
        if (message != null) sender.sendMessage(message);
    }

    private void handleUpload(Player player, String type) {
        String pName = player.getName();
        if (type.equalsIgnoreCase("shops")) {
            if (!safetyLock.contains(pName)) {
                player.sendMessage(CSColor.color("&a=============CustomShop============="));
                player.sendMessage(CSColor.color("&c警告:该功能会将本地商店与货币数据覆盖上传到数据库"));
                player.sendMessage(CSColor.color("&c再次输入 &b/cshop upload shops &c确认执行上传"));
                player.sendMessage(CSColor.color("&a=============CustomShop============="));
                safetyLock.add(pName);
            } else {
                safetyLock.remove(pName);
                if (enableMySQL) {
                    upLoadShopCostData();
                    player.sendMessage(CSColor.color("&a上传完毕!"));
                } else {
                    player.sendMessage(CSColor.color("&c当前没有开启数据库功能!"));
                }
            }
        } else if (type.equalsIgnoreCase("playerdata")) {
            if (!safetyLock2.contains(pName)) {
                player.sendMessage(CSColor.color("&a=============CustomShop============="));
                player.sendMessage(CSColor.color("&c警告:该功能会将本地玩家货币数据覆盖上传到数据库"));
                player.sendMessage(CSColor.color("&c再次输入 &b/cshop upload playerdata &c确认执行上传"));
                player.sendMessage(CSColor.color("&a=============CustomShop============="));
                safetyLock2.add(pName);
            } else {
                safetyLock2.remove(pName);
                if (enableMySQL) {
                    upLoadPlayerData();
                    player.sendMessage(CSColor.color("&a上传完毕!"));
                } else {
                    player.sendMessage(CSColor.color("&c当前没有开启数据库功能!"));
                }
            }
        }
    }

    @Override
    public List<String> onTabComplete(@Nonnull CommandSender sender, @Nonnull Command command, @Nonnull String alias, @Nonnull String[] args) {
        if (!command.getName().equalsIgnoreCase("cshop")) return Collections.emptyList();
        boolean admin = !(sender instanceof Player) || sender.isOp();
        List<String> base = new ArrayList<>();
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
        } else if (args.length == 2 && admin) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("open") || sub.equals("edit") || sub.equals("refresh") || sub.equals("delete")) {
                base.addAll(getShops().keySet());
            } else if (sub.equals("cost")) {
                base.add("list");
                base.add("create");
                base.add("rename");
                base.add("delete");
                base.add("clear");
            } else if (sub.equals("upload")) {
                base.add("shops");
                base.add("playerdata");
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : base) {
            if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) result.add(option);
        }
        return result;
    }

    @Override
    public void onDisable() {
        if (!enableMySQL) {
            saveData();
            saveShops();
            saveRefresh();
        }
    }
}
