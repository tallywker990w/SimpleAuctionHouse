package com.lifesteal.auction.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * Tags an Inventory as belonging to the auction house browse GUI,
 * and carries the current page/search/filter state so it survives
 * across click events without needing a separate session map.
 */
public class AuctionGuiHolder implements InventoryHolder {

    private final int page;
    private final String searchQuery;
    private final boolean mineOnly;
    private Inventory inventory;

    public AuctionGuiHolder(int page, String searchQuery, boolean mineOnly) {
        this.page = page;
        this.searchQuery = searchQuery;
        this.mineOnly = mineOnly;
    }

    public int getPage() {
        return page;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public boolean isMineOnly() {
        return mineOnly;
    }

    @Override
    @NotNull
    public Inventory getInventory() {
        return inventory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }
}
