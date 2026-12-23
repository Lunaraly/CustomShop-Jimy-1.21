package com.killercraft.jimy.MySQL;

import com.killercraft.jimy.CustomShop;
import com.killercraft.jimy.Manager.GuiShop;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;

import static com.killercraft.jimy.MySQL.CSUnicodeUtil.toUnicode;
import static com.killercraft.jimy.MySQL.CSUnicodeUtil.toWord;

/**
 * MySQL storage backend. Every query now closes its connection/statement/result set
 * (the old implementation leaked connections on every successful call) and uses
 * prepared statements instead of string concatenation.
 */
public class CustomShopDatabase {
    public static boolean enableMySQL = false;
    private final String type = "MySQL";
    public String host;
    public String port;
    public String databaseName;
    public String username;
    public String password;

    public Connection getConnection() throws SQLException {
        String encodedDb = URLEncoder.encode(databaseName == null ? "" : databaseName, StandardCharsets.UTF_8)
                .replace("+", "%20");
        String jdbcURL = "jdbc:" + type.toLowerCase() + "://" + host + ":" + port + "/" + encodedDb
                + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&useUnicode=true";
        return DriverManager.getConnection(jdbcURL, username, password);
    }

    private void logError(String message, SQLException e) {
        if (CustomShop.plugin != null) {
            CustomShop.plugin.getLogger().warning(message + ": " + e.getMessage());
        } else {
            System.out.println("[CustomShop] " + message + ": " + e.getMessage());
        }
    }

    private void createTable(String sql) {
        try (Connection conn = getConnection(); Statement statement = conn.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            logError("MySQL create table error", e);
        }
    }

    public void createPlayerDataTable() {
        createTable("CREATE TABLE IF NOT EXISTS `playerdata` (" +
                "  `playername` varchar(32) NOT NULL," +
                "  `costid` varchar(64) NOT NULL," +
                "  `costbal` bigint NOT NULL DEFAULT 0," +
                "  UNIQUE INDEX `player_cost`(`playername`, `costid`)" +
                ") DEFAULT CHARSET=utf8mb4");
    }

    public void createRefreshTable() {
        createTable("CREATE TABLE IF NOT EXISTS `refreshshops` (" +
                "  `shopname` varchar(255) NOT NULL," +
                "  `day` int NOT NULL DEFAULT 0," +
                "  UNIQUE INDEX `shopname`(`shopname`)" +
                ") DEFAULT CHARSET=utf8mb4");
    }

    public void createCostsTable() {
        createTable("CREATE TABLE IF NOT EXISTS `costs` (" +
                "  `costid` varchar(64) NOT NULL," +
                "  `costname` varchar(255) NOT NULL," +
                "  UNIQUE INDEX `costid`(`costid`)" +
                ") DEFAULT CHARSET=utf8mb4");
    }

    public void createShopsTable() {
        createTable("CREATE TABLE IF NOT EXISTS `shops` (" +
                "  `shopname` varchar(255) NOT NULL," +
                "  `shopline` char(1) NOT NULL DEFAULT '1'," +
                "  `shopitems` longtext," +
                "  UNIQUE INDEX `shopname`(`shopname`)" +
                ") DEFAULT CHARSET=utf8mb4");
    }

    public void deleteShopData(String shopName) {
        String encoded = toUnicode(shopName);
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `shops` WHERE `shopname`=?")) {
            statement.setString(1, encoded);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL delete shop error", e);
        }
    }

    public void deleteAllShop() {
        try (Connection conn = getConnection(); Statement statement = conn.createStatement()) {
            statement.execute("TRUNCATE TABLE `shops`");
        } catch (SQLException e) {
            logError("MySQL truncate shops error", e);
        }
    }

    public void deleteAllRefresh() {
        try (Connection conn = getConnection(); Statement statement = conn.createStatement()) {
            statement.execute("TRUNCATE TABLE `refreshshops`");
        } catch (SQLException e) {
            logError("MySQL truncate refresh error", e);
        }
    }

    public void deleteAllPlayerData() {
        try (Connection conn = getConnection(); Statement statement = conn.createStatement()) {
            statement.execute("TRUNCATE TABLE `playerdata`");
        } catch (SQLException e) {
            logError("MySQL truncate playerdata error", e);
        }
    }

    public void deleteRefresh(String shopName) {
        String encoded = toUnicode(shopName);
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `refreshshops` WHERE `shopname`=?")) {
            statement.setString(1, encoded);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL delete refresh error", e);
        }
    }

    public boolean deleteCosts(String costId) {
        if (!getCosts().containsKey(costId)) return false;
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `costs` WHERE `costid`=?")) {
            statement.setString(1, costId);
            statement.executeUpdate();
            clearCost(costId);
            return true;
        } catch (SQLException e) {
            logError("MySQL delete cost error", e);
            return false;
        }
    }

    public void clearPlayerData(String playerName) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `playerdata` WHERE `playername`=?")) {
            statement.setString(1, playerName);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL clear playerdata error", e);
        }
    }

    public void clearCost(String costId) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `playerdata` WHERE `costid`=?")) {
            statement.setString(1, costId);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL clear cost error", e);
        }
    }

    public void clearPlayerCost(String playerName, String costId) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "DELETE FROM `playerdata` WHERE `playername`=? AND `costid`=?")) {
            statement.setString(1, playerName);
            statement.setString(2, costId);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL clear player cost error", e);
        }
    }

    public GuiShop selectShop(String shopName) {
        String encoded = toUnicode(shopName);
        GuiShop gs = null;
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT * FROM `shops` WHERE `shopname`=?")) {
            statement.setString(1, encoded);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    gs = new GuiShop(result);
                }
            }
        } catch (SQLException e) {
            logError("MySQL select shop error", e);
        }
        return gs;
    }

    public int selectRefresh(String shopName) {
        String encoded = toUnicode(shopName);
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT `day` FROM `refreshshops` WHERE `shopname`=?")) {
            statement.setString(1, encoded);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt(1);
                }
            }
        } catch (SQLException e) {
            logError("MySQL select refresh error", e);
        }
        return -1;
    }

    public HashMap<String, String> getCosts() {
        HashMap<String, String> costs = loadCosts();
        return costs == null ? new HashMap<>() : costs;
    }

    /**
     * Loads all costs, or returns null when the query failed so callers can keep their cached data.
     */
    public HashMap<String, String> loadCosts() {
        HashMap<String, String> costs = new HashMap<>();
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT `costid`, `costname` FROM `costs`");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                costs.put(result.getString(1), toWord(result.getString(2)));
            }
            return costs;
        } catch (SQLException e) {
            logError("MySQL select costs error", e);
            return null;
        }
    }

    public HashMap<String, Integer> selectPlayerData(String playerName) {
        HashMap<String, Integer> costs = new HashMap<>();
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "SELECT `costid`, `costbal` FROM `playerdata` WHERE `playername`=?")) {
            statement.setString(1, playerName);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    costs.put(result.getString(1), result.getInt(2));
                }
            }
        } catch (SQLException e) {
            logError("MySQL select playerdata error", e);
        }
        return costs;
    }

    public HashMap<String, HashMap<String, Integer>> selectAllPlayerData() {
        HashMap<String, HashMap<String, Integer>> data = new HashMap<>();
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT `playername`, `costid`, `costbal` FROM `playerdata`");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                String playerName = result.getString(1);
                String costId = result.getString(2);
                int costNum = result.getInt(3);
                data.computeIfAbsent(playerName, k -> new HashMap<>()).put(costId, costNum);
            }
        } catch (SQLException e) {
            logError("MySQL select all playerdata error", e);
        }
        return data;
    }

    public HashMap<String, GuiShop> getShops() {
        HashMap<String, GuiShop> shops = new HashMap<>();
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT * FROM `shops`");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                GuiShop gs = new GuiShop(result);
                shops.put(gs.getShopName(), gs);
            }
        } catch (SQLException e) {
            logError("MySQL select shops error", e);
        }
        return shops;
    }

    public void insertShop(GuiShop gs) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "INSERT INTO `shops` (`shopname`, `shopline`, `shopitems`) VALUES (?,?,?) "
                             + "ON DUPLICATE KEY UPDATE `shopline`=VALUES(`shopline`), `shopitems`=VALUES(`shopitems`)")) {
            statement.setString(1, toUnicode(gs.getShopName()));
            statement.setInt(2, gs.getLine());
            statement.setString(3, gs.getItemsString());
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL insert shop error", e);
        }
    }

    public void insertRefresh(String shopName, int day) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "INSERT INTO `refreshshops` (`shopname`, `day`) VALUES (?,?) "
                             + "ON DUPLICATE KEY UPDATE `day`=VALUES(`day`)")) {
            statement.setString(1, toUnicode(shopName));
            statement.setInt(2, day);
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL insert refresh error", e);
        }
    }

    public void insertCost(String playerName, String costId, int bal) {
        if (bal <= 0) return;
        try (Connection conn = getConnection()) {
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE `playerdata` SET `costbal`=? WHERE `playername`=? AND `costid`=?")) {
                update.setInt(1, bal);
                update.setString(2, playerName);
                update.setString(3, costId);
                if (update.executeUpdate() > 0) return;
            }
            try (PreparedStatement insert = conn.prepareStatement(
                    "INSERT INTO `playerdata` (`playername`, `costid`, `costbal`) VALUES (?,?,?)")) {
                insert.setString(1, playerName);
                insert.setString(2, costId);
                insert.setInt(3, bal);
                insert.executeUpdate();
            }
        } catch (SQLException e) {
            logError("MySQL insert playerdata error", e);
        }
    }

    public boolean insertNewCost(String costId, String costName) {
        if (getCosts().containsKey(costId)) return false;
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "INSERT INTO `costs` (`costid`, `costname`) VALUES (?,?)")) {
            statement.setString(1, costId);
            statement.setString(2, toUnicode(costName));
            statement.executeUpdate();
            return true;
        } catch (SQLException e) {
            logError("MySQL insert cost error", e);
            return false;
        }
    }

    public void updateShop(GuiShop gs) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "UPDATE `shops` SET `shopline`=?, `shopitems`=? WHERE `shopname`=?")) {
            statement.setInt(1, gs.getLine());
            statement.setString(2, gs.getItemsString());
            statement.setString(3, toUnicode(gs.getShopName()));
            statement.executeUpdate();
        } catch (SQLException e) {
            logError("MySQL update shop error", e);
        }
    }

    public boolean updateCost(String costId, String costName) {
        if (!getCosts().containsKey(costId)) return false;
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(
                     "UPDATE `costs` SET `costname`=? WHERE `costid`=?")) {
            statement.setString(1, toUnicode(costName));
            statement.setString(2, costId);
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            logError("MySQL update cost error", e);
            return false;
        }
    }

    public void updatePlayerCost(String playerName, String costId, int newBal) {
        if (newBal <= 0) {
            clearPlayerCost(playerName, costId);
            return;
        }
        try (Connection conn = getConnection()) {
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE `playerdata` SET `costbal`=? WHERE `playername`=? AND `costid`=?")) {
                update.setInt(1, newBal);
                update.setString(2, playerName);
                update.setString(3, costId);
                if (update.executeUpdate() > 0) return;
            }
            try (PreparedStatement insert = conn.prepareStatement(
                    "INSERT INTO `playerdata` (`playername`, `costid`, `costbal`) VALUES (?,?,?)")) {
                insert.setString(1, playerName);
                insert.setString(2, costId);
                insert.setInt(3, newBal);
                insert.executeUpdate();
            }
        } catch (SQLException e) {
            logError("MySQL update playerdata error", e);
        }
    }

    /**
     * Atomically deducts cost balance. Returns false when the player has insufficient balance,
     * avoiding the check-then-act race of the old implementation.
     */
    public boolean takeCostAtomic(String playerName, String costId, int amount) {
        if (amount <= 0) return false;
        try (Connection conn = getConnection()) {
            int updated;
            try (PreparedStatement update = conn.prepareStatement(
                    "UPDATE `playerdata` SET `costbal`=`costbal`-? WHERE `playername`=? AND `costid`=? AND `costbal`>=?")) {
                update.setInt(1, amount);
                update.setString(2, playerName);
                update.setString(3, costId);
                update.setInt(4, amount);
                updated = update.executeUpdate();
            }
            if (updated <= 0) return false;
            try (PreparedStatement delete = conn.prepareStatement(
                    "DELETE FROM `playerdata` WHERE `playername`=? AND `costid`=? AND `costbal`<=0")) {
                delete.setString(1, playerName);
                delete.setString(2, costId);
                delete.executeUpdate();
            }
            return true;
        } catch (SQLException e) {
            logError("MySQL atomic take cost error", e);
            return false;
        }
    }
}
