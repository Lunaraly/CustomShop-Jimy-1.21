package com.killercraft.jimy.Manager;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Identifies CustomShop inventories without relying on (removed) inventory title APIs.
 */
public class CSShopHolder implements InventoryHolder {

    public enum Type {
        SHOP,
        EDIT
    }

    private final String shopName;
    private final Type type;
    private Inventory inventory;

    public CSShopHolder(String shopName, Type type) {
        this.shopName = shopName;
        this.type = type;
    }

    public String getShopName() {
        return shopName;
    }

    public Type getType() {
        return type;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
