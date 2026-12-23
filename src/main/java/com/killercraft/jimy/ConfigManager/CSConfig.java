package com.killercraft.jimy.ConfigManager;

import com.killercraft.jimy.CustomShop;
import com.killercraft.jimy.MySQL.CustomShopDatabase;
import com.killercraft.jimy.Utils.CSColor;
import com.killercraft.jimy.Utils.CSCostUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Calendar;
import java.util.HashMap;

import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CSConfig {

    public static void update() {
        File file = new File(CustomShop.root, "config.yml");
        if (!file.exists() && CustomShop.plugin != null) {
            CustomShop.plugin.saveResource("config.yml", false);
        }
        FileConfiguration config = load(file);

        ConfigurationSection langs = config.getConfigurationSection("Lang");
        HashMap<String, String> newLangMap = new HashMap<>();
        if (langs != null) {
            for (String temp : langs.getKeys(false)) {
                String value = langs.getString(temp);
                if (value != null) {
                    newLangMap.put(temp, CSColor.color(value));
                }
            }
        }
        ConfigurationSection costs = config.getConfigurationSection("Costs");
        HashMap<String, String> newCostMap = new HashMap<>();
        if (costs != null) {
            for (String temp : costs.getKeys(false)) {
                String value = costs.getString(temp);
                if (value != null) {
                    newCostMap.put(temp, CSColor.color(value));
                }
            }
        }
        ConfigurationSection iaCosts = config.getConfigurationSection("ItemsAdder.CostItems");
        HashMap<String, String> newIaCostItems = new HashMap<>();
        if (iaCosts != null) {
            for (String temp : iaCosts.getKeys(false)) {
                String costId = iaCosts.getString(temp);
                if (costId != null && !costId.trim().isEmpty()) {
                    newIaCostItems.put(temp.toLowerCase(java.util.Locale.ROOT), costId.trim());
                }
            }
        }
        if (!newLangMap.containsKey("IaString")) {
            newLangMap.put("IaString", CSColor.color("&7>> &dItemsAdder物品&7[<item>&7]: &b<value> &c个"));
        }
        langMap = newLangMap;
        costMap = newCostMap;
        iaCostItems = newIaCostItems;
        day = currentDay();

        enableMySQL = false;
        boolean mysqlEnabled = config.getBoolean("MySQL", false);
        CustomShopDatabase.mysqlConfigured = mysqlEnabled;
        if (csb != null) {
            csb.closePool();
            csb = null;
        }
        if (mysqlEnabled) {
            CustomShopDatabase database = new CustomShopDatabase();
            database.host = config.getString("MySQLHost");
            database.port = config.getString("MySQLPort");
            database.username = config.getString("MySQLUsername");
            database.password = config.getString("MySQLPassword");
            database.databaseName = config.getString("MySQLDatabase");
            try (Connection connection = database.getConnection()) {
                if (connection != null && connection.isValid(3)) {
                    csb = database;
                    database.createCostsTable();
                    database.createPlayerDataTable();
                    database.createRefreshTable();
                    database.createShopsTable();
                    enableMySQL = true;
                }
            } catch (SQLException e) {
                enableMySQL = false;
                if (CustomShop.plugin != null) {
                    CustomShop.plugin.getLogger().severe("MySQL connection failed (" + e.getMessage()
                            + "). Falling back to local YAML data; retrying every minute.");
                }
            }
            if (!enableMySQL) {
                database.closePool();
            }
        }
        CSCostUtil.clearAllCache();
        loadData();
        loadShops();
        loadRefresh();
    }

    /**
     * Tests the MySQL connection using the current config.yml without switching storage.
     * Called from the async retry task while the plugin is running on local data.
     */
    public static boolean tryReconnect() {
        try {
            File file = new File(CustomShop.root, "config.yml");
            FileConfiguration config = load(file);
            if (!config.getBoolean("MySQL", false)) return false;
            CustomShopDatabase database = new CustomShopDatabase();
            database.host = config.getString("MySQLHost");
            database.port = config.getString("MySQLPort");
            database.username = config.getString("MySQLUsername");
            database.password = config.getString("MySQLPassword");
            database.databaseName = config.getString("MySQLDatabase");
            try (Connection connection = database.getConnection()) {
                return connection != null && connection.isValid(3);
            } catch (SQLException e) {
                return false;
            } finally {
                database.closePool();
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static FileConfiguration load(File file) {
        return CSDataUtil.load(file);
    }

    /**
     * Returns the current date as yyyyMMdd. Using the full date (instead of DAY_OF_YEAR)
     * avoids daily limits/refresh being treated as unchanged across a year boundary.
     */
    public static int currentDay() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.YEAR) * 10000
                + (calendar.get(Calendar.MONTH) + 1) * 100
                + calendar.get(Calendar.DAY_OF_MONTH);
    }
}
