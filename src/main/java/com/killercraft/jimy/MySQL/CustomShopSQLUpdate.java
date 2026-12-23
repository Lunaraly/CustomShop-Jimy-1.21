package com.killercraft.jimy.MySQL;

import com.killercraft.jimy.Utils.CSCostUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CustomShopSQLUpdate implements Runnable {
    private int tick;

    @Override
    public void run() {
        if (!enableMySQL || csb == null) return;
        HashMap<String, String> costs = csb.loadCosts();
        // Only replace the cache on a successful query; a transient error must not wipe cost names.
        if (costs != null) {
            costMap = costs;
        }
        // Every 15 seconds refresh cached balances of online players so placeholder output stays
        // close to the database without querying it on every placeholder request.
        if (++tick % 10 == 0) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            if (!names.isEmpty()) {
                CSCostUtil.refreshCache(names);
            }
        }
    }
}
