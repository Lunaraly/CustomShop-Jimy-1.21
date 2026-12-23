package com.killercraft.jimy.Runnables;

import java.util.Calendar;

import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShop.day;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CSSaveDataRunnable implements Runnable {
    @Override
    public void run() {
        day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        if (!enableMySQL) {
            saveData();
            saveShops();
            saveRefresh();
        }
    }
}
