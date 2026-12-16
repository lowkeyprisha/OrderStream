package com.orderstream.controller;

import com.orderstream.domain.InventoryBucket;
import com.orderstream.domain.ProductDocument;
import com.orderstream.dto.InventorySummaryDto;
import com.orderstream.repository.InventoryBucketRepository;
import com.orderstream.repository.ProductCatalogueRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/catalogue")
public class CatalogueController {

    private final ProductCatalogueRepository productRepo;
    private final InventoryBucketRepository inventoryRepo;
    private final int defaultBuckets;

    public CatalogueController(ProductCatalogueRepository productRepo,
                               InventoryBucketRepository inventoryRepo,
                               @Value("${orderstream.inventory.default-buckets:16}") int defaultBuckets) {
        this.productRepo = productRepo;
        this.inventoryRepo = inventoryRepo;
        this.defaultBuckets = defaultBuckets;
    }

    @GetMapping("/products")
    public List<ProductDocument> listProducts() {
        return productRepo.findAll();
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDocument createProduct(@RequestBody ProductDocument doc,
                                         @RequestParam(defaultValue = "200") int initialStock) {
        ProductDocument saved = productRepo.save(doc);
        if (inventoryRepo.findBySkuOrderByBucketIndexAsc(doc.getSku()).isEmpty()) {
            int base = initialStock / defaultBuckets;
            int rem = initialStock % defaultBuckets;
            List<InventoryBucket> buckets = new ArrayList<>();
            for (int i = 0; i < defaultBuckets; i++) {
                buckets.add(new InventoryBucket(doc.getSku(), i, base + (i < rem ? 1 : 0)));
            }
            inventoryRepo.saveAll(buckets);
        }
        return saved;
    }

    @GetMapping("/inventory")
    public List<InventorySummaryDto> listInventory() {
        return productRepo.findAll().stream().map(p -> new InventorySummaryDto(
                p.getSku(),
                p.getName(),
                inventoryRepo.sumAvailableBySku(p.getSku()),
                inventoryRepo.sumReservedBySku(p.getSku()),
                inventoryRepo.findBySkuOrderByBucketIndexAsc(p.getSku()).size()
        )).toList();
    }
}
