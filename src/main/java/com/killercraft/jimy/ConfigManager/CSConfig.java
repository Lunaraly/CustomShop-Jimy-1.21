package com.killercraft.jimy.ConfigManager;

import com.killercraft.jimy.CustomShop;
import com.killercraft.jimy.MySQL.CustomShopDatabase;
import com.killercraft.jimy.Utils.CSColor;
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
        langMap = newLangMap;
        costMap = newCostMap;
        day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);

        enableMySQL = false;
        if (config.getBoolean("MySQL", false)) {
            CustomShopDatabase database = new CustomShopDatabase();
            database.host = config.getString("MySQLHost");
            database.port = config.getString("MySQLPort");
            database.username = config.getString("MySQLUsername");
            database.password = config.getString("MySQLPassword");
            database.databaseName = config.getString("MySQLDatabase");
            try (Connection connection = database.getConnection()) {
                if (connection != null) {
                    csb = database;
                    database.createCostsTable();
                    database.createPlayerDataTable();
                    database.createRefreshTable();
                    database.createShopsTable();
                    enableMySQL = true;
                }
            } catch (SQLException e) {
                e.printStackTrace();
                enableMySQL = false;
            }
        }
        loadData();
        loadShops();
        loadRefresh();
    }

    public static FileConfiguration load(File file) {
        return CSDataUtil.load(file);
    }
}
