package com.orderstream.repository;

import com.orderstream.domain.InventoryBucket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface InventoryBucketRepository extends JpaRepository<InventoryBucket, Long> {

    /**
     * Core high-concurrency reservation primitive:
     * Locks available striped buckets for a SKU using PostgreSQL FOR UPDATE SKIP LOCKED
     * so concurrent transactions never block each other and never oversell.
     */
    @Query(value = """
            SELECT * FROM inventory_buckets
            WHERE sku = :sku AND available_qty > 0
            ORDER BY id ASC
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<InventoryBucket> findAvailableBucketsForUpdateSkipLocked(@Param("sku") String sku);

    @Query(value = "SELECT COALESCE(SUM(available_qty), 0) FROM inventory_buckets WHERE sku = :sku", nativeQuery = true)
    int sumAvailableBySku(@Param("sku") String sku);

    @Query(value = "SELECT COALESCE(SUM(reserved_qty), 0) FROM inventory_buckets WHERE sku = :sku", nativeQuery = true)
    int sumReservedBySku(@Param("sku") String sku);

    @Query(value = "SELECT COUNT(*) FROM inventory_buckets WHERE available_qty < 0", nativeQuery = true)
    long countNegativeStockRows();

    List<InventoryBucket> findBySkuOrderByBucketIndexAsc(String sku);
}
