package com.killercraft.jimy.MySQL;

import java.util.HashMap;

import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CustomShopSQLUpdate implements Runnable {
    @Override
    public void run() {
        if (enableMySQL && csb != null) {
            HashMap<String, String> costs = csb.loadCosts();
            // Only replace the cache on a successful query; a transient error must not wipe cost names.
            if (costs != null) {
                costMap = costs;
            }
        }
    }
}
