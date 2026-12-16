package com.orderstream.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_buckets")
public class InventoryBucket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "bucket_index", nullable = false)
    private int bucketIndex;

    @Column(name = "available_qty", nullable = false)
    private int availableQty;

    @Column(name = "reserved_qty", nullable = false)
    private int reservedQty;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public InventoryBucket() {}

    public InventoryBucket(String sku, int bucketIndex, int availableQty) {
        this.sku = sku;
        this.bucketIndex = bucketIndex;
        this.availableQty = availableQty;
        this.reservedQty = 0;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public int getBucketIndex() { return bucketIndex; }
    public int getAvailableQty() { return availableQty; }
    public void setAvailableQty(int availableQty) { this.availableQty = availableQty; }
    public int getReservedQty() { return reservedQty; }
    public void setReservedQty(int reservedQty) { this.reservedQty = reservedQty; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
