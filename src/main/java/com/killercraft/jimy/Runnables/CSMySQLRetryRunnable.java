package com.killercraft.jimy.Runnables;

import com.killercraft.jimy.ConfigManager.CSConfig;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import static com.killercraft.jimy.CustomShop.plugin;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

/**
 * When MySQL is enabled in config.yml but unreachable at startup, the plugin falls back to
 * local YAML data. This task retries the connection every minute and switches to MySQL
 * automatically once the database comes back, instead of staying silently on local data.
 */
public class CSMySQLRetryRunnable extends BukkitRunnable {
    @Override
    public void run() {
        if (enableMySQL) {
            cancel();
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!CSConfig.tryReconnect()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (enableMySQL) return;
                plugin.getLogger().info("MySQL connection restored, switching to database storage.");
                CSConfig.update();
                cancel();
            });
        });
    }
}
