package com.killercraft.jimy.MySQL;

import com.killercraft.jimy.CustomShop;
import com.killercraft.jimy.Manager.GuiShop;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static com.killercraft.jimy.MySQL.CSUnicodeUtil.toUnicode;
import static com.killercraft.jimy.MySQL.CSUnicodeUtil.toWord;

/**
 * MySQL storage backend.
 *
 * <p>All queries use try-with-resources and prepared statements, and connections are
 * borrowed from a small pool instead of opening a brand new TCP connection per query.
 * Callers keep using {@code try (Connection conn = getConnection())}: the returned
 * connection is a proxy whose {@code close()} returns the real connection to the pool.</p>
 */
public class CustomShopDatabase {
    public static boolean enableMySQL = false;
    /** True when config.yml enables MySQL, even if the initial connection attempt failed. */
    public static boolean mysqlConfigured = false;

    private static final int POOL_SIZE = 8;
    private static final String DRIVER_URL_PARAMS =
            "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&useUnicode=true"
                    + "&connectTimeout=5000&socketTimeout=15000";

    private final String type = "MySQL";
    private final BlockingQueue<Connection> pool = new ArrayBlockingQueue<>(POOL_SIZE);
    /** Caps the number of concurrently borrowed connections, including ones created on demand. */
    private final Semaphore permits = new Semaphore(POOL_SIZE * 2, true);

    public String host;
    public String port;
    public String databaseName;
    public String username;
    public String password;

    /**
     * Creates a raw (unpooled) connection. Used internally and by the startup connectivity check.
     */
    private Connection createConnection() throws SQLException {
        String encodedDb = URLEncoder.encode(databaseName == null ? "" : databaseName, StandardCharsets.UTF_8)
                .replace("+", "%20");
        String jdbcURL = "jdbc:" + type.toLowerCase() + "://" + host + ":" + port + "/" + encodedDb
                + DRIVER_URL_PARAMS;
        return DriverManager.getConnection(jdbcURL, username, password);
    }

    /**
     * Borrows a pooled connection. The returned proxy returns the underlying connection
     * to the pool when closed, so existing try-with-resources call sites keep working.
     */
    public Connection getConnection() throws SQLException {
        Connection real = borrow();
        return (Connection) Proxy.newProxyInstance(
                CustomShopDatabase.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                new PooledConnectionHandler(real));
    }

    private Connection borrow() throws SQLException {
        boolean acquired;
        try {
            acquired = permits.tryAcquire(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for a MySQL connection");
        }
        if (!acquired) {
            throw new SQLException("MySQL connection pool exhausted");
        }
        boolean handedOut = false;
        try {
            Connection candidate;
            while ((candidate = pool.poll()) != null) {
                if (isUsable(candidate)) {
                    handedOut = true;
                    return candidate;
                }
                closeQuietly(candidate);
            }
            Connection created = createConnection();
            handedOut = true;
            return created;
        } finally {
            if (!handedOut) permits.release();
        }
    }

    private void release(Connection real) {
        if (real == null) return;
        try {
            if (real.isClosed()) return;
            if (!real.getAutoCommit()) {
                try {
                    real.rollback();
                } catch (SQLException ignored) {
                }
                try {
                    real.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
            if (!pool.offer(real)) {
                closeQuietly(real);
            }
        } catch (SQLException e) {
            closeQuietly(real);
        } finally {
            permits.release();
        }
    }

    private boolean isUsable(Connection connection) {
        try {
            return !connection.isClosed() && connection.isValid(1);
        } catch (SQLException e) {
            return false;
        }
    }

    private void closeQuietly(Connection connection) {
        try {
            if (connection != null) connection.close();
        } catch (SQLException ignored) {
        }
    }

    /**
     * Closes all idle connections in the pool (used when reloading the database configuration).
     */
    public void closePool() {
        Connection connection;
        while ((connection = pool.poll()) != null) {
            closeQuietly(connection);
        }
    }

    private final class PooledConnectionHandler implements InvocationHandler {
        private final Connection real;
        private boolean released;

        private PooledConnectionHandler(Connection real) {
            this.real = real;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if (name.equals("close")) {
                if (!released) {
                    released = true;
                    release(real);
                }
                return null;
            }
            if (name.equals("isClosed")) {
                return released || real.isClosed();
            }
            if (name.equals("equals")) {
                return proxy == args[0];
            }
            if (name.equals("hashCode")) {
                return System.identityHashCode(proxy);
            }
            if (name.equals("toString")) {
                return "CustomShopPooledConnection[" + real + "]";
            }
            if (released) {
                throw new SQLException("Connection is already closed");
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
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
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("DELETE FROM `costs` WHERE `costid`=?")) {
            statement.setString(1, costId);
            int deleted = statement.executeUpdate();
            // Player balances are cleared by the caller only when it explicitly asked to.
            return deleted > 0;
        } catch (SQLException e) {
            logError("MySQL delete cost error", e);
            return false;
        }
    }

    /** Single-row existence check instead of loading the whole costs table. */
    public boolean costExists(String costId) {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("SELECT 1 FROM `costs` WHERE `costid`=? LIMIT 1")) {
            statement.setString(1, costId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        } catch (SQLException e) {
            logError("MySQL check cost exists error", e);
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

    /**
     * Returns the stored refresh day, -1 when the shop has no row yet, or null when the query
     * failed. Callers must not treat a database error as "first open today" and reset limits.
     */
    public Integer selectRefresh(String shopName) {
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
            return null;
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
        HashMap<String, Integer> data = loadPlayerData(playerName);
        return data == null ? new HashMap<>() : data;
    }

    /**
     * Loads a player's balances, or returns null when the query failed so callers can
     * distinguish "no rows" from "database error" and keep their cached values.
     */
    public HashMap<String, Integer> loadPlayerData(String playerName) {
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
            return costs;
        } catch (SQLException e) {
            logError("MySQL select playerdata error", e);
            return null;
        }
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
        if (costExists(costId)) return false;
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
        if (!costExists(costId)) return false;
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
     * Atomically deducts cost balance. Returns the new balance (0 when fully spent) or null
     * when the player has insufficient balance / the query failed.
     */
    public Integer takeCostAtomic(String playerName, String costId, int amount) {
        if (amount <= 0) return null;
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                int updated;
                try (PreparedStatement update = conn.prepareStatement(
                        "UPDATE `playerdata` SET `costbal`=`costbal`-? WHERE `playername`=? AND `costid`=? AND `costbal`>=?")) {
                    update.setInt(1, amount);
                    update.setString(2, playerName);
                    update.setString(3, costId);
                    update.setInt(4, amount);
                    updated = update.executeUpdate();
                }
                if (updated <= 0) {
                    conn.rollback();
                    return null;
                }
                try (PreparedStatement delete = conn.prepareStatement(
                        "DELETE FROM `playerdata` WHERE `playername`=? AND `costid`=? AND `costbal`<=0")) {
                    delete.setString(1, playerName);
                    delete.setString(2, costId);
                    delete.executeUpdate();
                }
                int left = 0;
                try (PreparedStatement select = conn.prepareStatement(
                        "SELECT `costbal` FROM `playerdata` WHERE `playername`=? AND `costid`=?")) {
                    select.setString(1, playerName);
                    select.setString(2, costId);
                    try (ResultSet result = select.executeQuery()) {
                        if (result.next()) left = result.getInt(1);
                    }
                }
                conn.commit();
                return left;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL atomic take cost error", e);
            return null;
        }
    }

    /**
     * Atomically deducts several currencies in one transaction: either every currency is
     * charged or none is, so a failed multi-cost purchase can no longer partially charge.
     */
    public boolean takeCostsAtomic(String playerName, Map<String, Integer> costs) {
        if (costs == null || costs.isEmpty()) return true;
        TreeMap<String, Integer> sorted = new TreeMap<>(costs);
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (Map.Entry<String, Integer> entry : sorted.entrySet()) {
                    Integer amount = entry.getValue();
                    if (amount == null || amount <= 0) {
                        conn.rollback();
                        return false;
                    }
                    int updated;
                    try (PreparedStatement update = conn.prepareStatement(
                            "UPDATE `playerdata` SET `costbal`=`costbal`-? WHERE `playername`=? AND `costid`=? AND `costbal`>=?")) {
                        update.setInt(1, amount);
                        update.setString(2, playerName);
                        update.setString(3, entry.getKey());
                        update.setInt(4, amount);
                        updated = update.executeUpdate();
                    }
                    if (updated <= 0) {
                        conn.rollback();
                        return false;
                    }
                    try (PreparedStatement delete = conn.prepareStatement(
                            "DELETE FROM `playerdata` WHERE `playername`=? AND `costid`=? AND `costbal`<=0")) {
                        delete.setString(1, playerName);
                        delete.setString(2, entry.getKey());
                        delete.executeUpdate();
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL atomic take costs error", e);
            return false;
        }
    }

    /**
     * Atomically adds (or, with a negative delta, subtracts) one currency balance and returns
     * the new balance, or null on database error. Avoids the lost-update race of read-then-write.
     */
    public Integer addCostAtomic(String playerName, String costId, int delta) {
        if (delta == 0) return null;
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement upsert = conn.prepareStatement(
                        "INSERT INTO `playerdata` (`playername`, `costid`, `costbal`) VALUES (?,?,?) "
                                + "ON DUPLICATE KEY UPDATE `costbal`=GREATEST(0, `costbal` + ?)")) {
                    upsert.setString(1, playerName);
                    upsert.setString(2, costId);
                    upsert.setInt(3, Math.max(0, delta));
                    upsert.setInt(4, delta);
                    upsert.executeUpdate();
                }
                Integer newBalance = null;
                try (PreparedStatement select = conn.prepareStatement(
                        "SELECT `costbal` FROM `playerdata` WHERE `playername`=? AND `costid`=?")) {
                    select.setString(1, playerName);
                    select.setString(2, costId);
                    try (ResultSet result = select.executeQuery()) {
                        if (result.next()) newBalance = result.getInt(1);
                    }
                }
                if (newBalance != null && newBalance <= 0) {
                    try (PreparedStatement delete = conn.prepareStatement(
                            "DELETE FROM `playerdata` WHERE `playername`=? AND `costid`=? AND `costbal`<=0")) {
                        delete.setString(1, playerName);
                        delete.setString(2, costId);
                        delete.executeUpdate();
                    }
                    newBalance = 0;
                }
                conn.commit();
                return newBalance;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL atomic add cost error", e);
            return null;
        }
    }

    /**
     * Atomically adds several currencies in one transaction (used to refund a failed
     * multi-cost purchase). Returns the new balances, or null on database error.
     */
    public HashMap<String, Integer> addCostsAtomic(String playerName, Map<String, Integer> costs) {
        HashMap<String, Integer> result = new HashMap<>();
        if (costs == null || costs.isEmpty()) return result;
        TreeMap<String, Integer> sorted = new TreeMap<>(costs);
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (Map.Entry<String, Integer> entry : sorted.entrySet()) {
                    int delta = entry.getValue() == null ? 0 : entry.getValue();
                    if (delta == 0) continue;
                    try (PreparedStatement upsert = conn.prepareStatement(
                            "INSERT INTO `playerdata` (`playername`, `costid`, `costbal`) VALUES (?,?,?) "
                                    + "ON DUPLICATE KEY UPDATE `costbal`=GREATEST(0, `costbal` + ?)")) {
                        upsert.setString(1, playerName);
                        upsert.setString(2, entry.getKey());
                        upsert.setInt(3, Math.max(0, delta));
                        upsert.setInt(4, delta);
                        upsert.executeUpdate();
                    }
                    try (PreparedStatement select = conn.prepareStatement(
                            "SELECT `costbal` FROM `playerdata` WHERE `playername`=? AND `costid`=?")) {
                        select.setString(1, playerName);
                        select.setString(2, entry.getKey());
                        try (ResultSet rs = select.executeQuery()) {
                            if (rs.next()) result.put(entry.getKey(), rs.getInt(1));
                        }
                    }
                }
                conn.commit();
                return result;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL atomic add costs error", e);
            return null;
        }
    }

    /**
     * Replaces all shop/refresh/cost rows in a single transaction, so a failure midway
     * no longer leaves the database half-empty after the old TRUNCATE-based upload.
     */
    public boolean replaceShopData(Map<String, GuiShop> shops, Map<String, Integer> refresh,
                                   Map<String, String> costs) {
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (Statement statement = conn.createStatement()) {
                    statement.executeUpdate("DELETE FROM `shops`");
                    statement.executeUpdate("DELETE FROM `refreshshops`");
                }
                if (shops != null && !shops.isEmpty()) {
                    try (PreparedStatement insert = conn.prepareStatement(
                            "INSERT INTO `shops` (`shopname`, `shopline`, `shopitems`) VALUES (?,?,?)")) {
                        for (GuiShop gs : shops.values()) {
                            insert.setString(1, toUnicode(gs.getShopName()));
                            insert.setInt(2, gs.getLine());
                            insert.setString(3, gs.getItemsString());
                            insert.addBatch();
                        }
                        insert.executeBatch();
                    }
                }
                if (refresh != null && !refresh.isEmpty()) {
                    try (PreparedStatement insert = conn.prepareStatement(
                            "INSERT INTO `refreshshops` (`shopname`, `day`) VALUES (?,?)")) {
                        for (Map.Entry<String, Integer> entry : refresh.entrySet()) {
                            insert.setString(1, toUnicode(entry.getKey()));
                            insert.setInt(2, entry.getValue() == null ? 0 : entry.getValue());
                            insert.addBatch();
                        }
                        insert.executeBatch();
                    }
                }
                if (costs != null && !costs.isEmpty()) {
                    try (PreparedStatement upsert = conn.prepareStatement(
                            "INSERT INTO `costs` (`costid`, `costname`) VALUES (?,?) "
                                    + "ON DUPLICATE KEY UPDATE `costname`=VALUES(`costname`)")) {
                        for (Map.Entry<String, String> entry : costs.entrySet()) {
                            upsert.setString(1, entry.getKey());
                            upsert.setString(2, toUnicode(entry.getValue()));
                            upsert.addBatch();
                        }
                        upsert.executeBatch();
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL upload shop data error", e);
            return false;
        }
    }

    /**
     * Replaces all player balances in a single transaction.
     */
    public boolean replacePlayerData(Map<String, ? extends Map<String, Integer>> data) {
        try (Connection conn = getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (Statement statement = conn.createStatement()) {
                    statement.executeUpdate("DELETE FROM `playerdata`");
                }
                if (data != null && !data.isEmpty()) {
                    try (PreparedStatement insert = conn.prepareStatement(
                            "INSERT INTO `playerdata` (`playername`, `costid`, `costbal`) VALUES (?,?,?)")) {
                        int batched = 0;
                        for (Map.Entry<String, ? extends Map<String, Integer>> playerEntry : data.entrySet()) {
                            Map<String, Integer> costs = playerEntry.getValue();
                            if (costs == null) continue;
                            for (Map.Entry<String, Integer> costEntry : costs.entrySet()) {
                                Integer bal = costEntry.getValue();
                                if (bal == null || bal <= 0) continue;
                                insert.setString(1, playerEntry.getKey());
                                insert.setString(2, costEntry.getKey());
                                insert.setInt(3, bal);
                                insert.addBatch();
                                batched++;
                                if (batched % 500 == 0) insert.executeBatch();
                            }
                        }
                        insert.executeBatch();
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(oldAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            logError("MySQL upload playerdata error", e);
            return false;
        }
    }
}
