package com.orderstream.service;

import com.orderstream.domain.InventoryBucket;
import com.orderstream.domain.ProductDocument;
import com.orderstream.repository.InventoryBucketRepository;
import com.orderstream.repository.ProductCatalogueRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class DataSeeder implements CommandLineRunner {

    private final ProductCatalogueRepository productRepo;
    private final InventoryBucketRepository inventoryRepo;
    private final int defaultBuckets;

    public DataSeeder(ProductCatalogueRepository productRepo,
                      InventoryBucketRepository inventoryRepo,
                      @Value("${orderstream.inventory.default-buckets:16}") int defaultBuckets) {
        this.productRepo = productRepo;
        this.inventoryRepo = inventoryRepo;
        this.defaultBuckets = defaultBuckets;
    }

    @Override
    public void run(String... args) {
        seedProduct("GPU-RTX-5090", "RTX 5090 Founders Edition", "Electronics",
                "Flagship 32GB GDDR7 GPU for AI and 4K rendering", new BigDecimal("1999.00"),
                List.of("flash-sale", "hardware", "gpu"),
                Map.of("vram", "32GB GDDR7", "tdpWatts", 575, "pcieGen", "5.0", "warrantyYears", 3),
                500);

        seedProduct("WATCH-AUTO-40", "ChronoMaster Automatic 40mm", "Watches",
                "Brushed 316L stainless steel bracelet automatic timepiece", new BigDecimal("849.00"),
                List.of("luxury", "steel-bracelet", "automatic"),
                Map.of("caseDiameterMm", 40, "movement", "Swiss Automatic", "waterResistance", "100m", "strap", "Steel Bracelet"),
                240);

        seedProduct("SNEAKER-APEX-01", "Apex Carbon Runner", "Apparel",
                "Carbon-plated marathon trainer with supercritical foam", new BigDecimal("220.00"),
                List.of("running", "limited-drop"),
                Map.of("sizesAvailable", List.of("US 8", "US 9", "US 10", "US 11"), "weightGrams", 198, "dropMm", 8),
                1000);
    }

    private void seedProduct(String sku, String name, String category, String desc,
                             BigDecimal price, List<String> tags, Map<String, Object> attrs, int totalStock) {
        if (productRepo.findBySku(sku).isEmpty()) {
            productRepo.save(new ProductDocument(sku, name, category, desc, price, tags, attrs));
        }
        if (inventoryRepo.findBySkuOrderByBucketIndexAsc(sku).isEmpty()) {
            int base = totalStock / defaultBuckets;
            int remainder = totalStock % defaultBuckets;
            List<InventoryBucket> buckets = new ArrayList<>();
            for (int i = 0; i < defaultBuckets; i++) {
                int qty = base + (i < remainder ? 1 : 0);
                buckets.add(new InventoryBucket(sku, i, qty));
            }
            inventoryRepo.saveAll(buckets);
        }
    }
}
