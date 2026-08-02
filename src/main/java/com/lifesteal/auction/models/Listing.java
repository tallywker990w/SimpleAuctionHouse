package com.lifesteal.auction.models;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Represents a single item listed on the auction house.
 */
public class Listing {

    private final UUID id;
    private final UUID sellerId;
    private final String sellerName;
    private final ItemStack item;
    private final double price;
    private final long listedAt;

    public Listing(UUID id, UUID sellerId, String sellerName, ItemStack item, double price, long listedAt) {
        this.id = id;
        this.sellerId = sellerId;
        this.sellerName = sellerName;
        this.item = item;
        this.price = price;
        this.listedAt = listedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public String getSellerName() {
        return sellerName;
    }

    public ItemStack getItem() {
        return item;
    }

    public double getPrice() {
        return price;
    }

    public long getListedAt() {
        return listedAt;
    }
}
