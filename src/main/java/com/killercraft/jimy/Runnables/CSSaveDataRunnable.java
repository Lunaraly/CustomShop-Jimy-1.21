package com.killercraft.jimy.Runnables;

import static com.killercraft.jimy.ConfigManager.CSConfig.currentDay;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShop.day;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CSSaveDataRunnable implements Runnable {
    @Override
    public void run() {
        day = currentDay();
        if (!enableMySQL) {
            // Only write files that actually changed since the last save.
            saveDataIfDirty();
            saveShopsIfDirty();
            saveRefreshIfDirty();
        }
    }
}
