package com.fulfilment.application.monolith.fulfilment;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Associates a warehouse as fulfilment unit of a product for a store, enforcing:
 *
 * <ol>
 *   <li>each product can be fulfilled by at most 2 different warehouses per store;
 *   <li>each store can be fulfilled by at most 3 different warehouses;
 *   <li>each warehouse can store at most 5 types of products.
 * </ol>
 *
 * Existence of the product, store and warehouse is checked by the caller.
 */
@ApplicationScoped
public class AssignFulfilmentUnitUseCase {

  static final int MAX_WAREHOUSES_PER_PRODUCT_PER_STORE = 2;
  static final int MAX_WAREHOUSES_PER_STORE = 3;
  static final int MAX_PRODUCTS_PER_WAREHOUSE = 5;

  private final FulfilmentAssignmentStore assignments;

  public AssignFulfilmentUnitUseCase(FulfilmentAssignmentStore assignments) {
    this.assignments = assignments;
  }

  public FulfilmentAssignment assign(Long productId, Long storeId, String warehouseCode) {
    if (productId == null) {
      throw new IllegalArgumentException("Product id must be provided");
    }
    if (storeId == null) {
      throw new IllegalArgumentException("Store id must be provided");
    }
    if (warehouseCode == null || warehouseCode.isBlank()) {
      throw new IllegalArgumentException("Warehouse business unit code must be provided");
    }

    List<FulfilmentAssignment> storeAssignments = assignments.findByStore(storeId);

    boolean alreadyAssigned =
        storeAssignments.stream()
            .anyMatch(
                a ->
                    productId.equals(a.productId)
                        && warehouseCode.equals(a.warehouseBusinessUnitCode));
    if (alreadyAssigned) {
      throw new IllegalStateException(
          "Warehouse "
              + warehouseCode
              + " already fulfils product "
              + productId
              + " for store "
              + storeId);
    }

    // Constraint 1: max 2 warehouses per product per store
    long warehousesForProduct =
        storeAssignments.stream()
            .filter(a -> productId.equals(a.productId))
            .map(a -> a.warehouseBusinessUnitCode)
            .distinct()
            .count();
    if (warehousesForProduct >= MAX_WAREHOUSES_PER_PRODUCT_PER_STORE) {
      throw new IllegalStateException(
          "Product "
              + productId
              + " can be fulfilled by at most "
              + MAX_WAREHOUSES_PER_PRODUCT_PER_STORE
              + " warehouses per store");
    }

    // Constraint 2: max 3 warehouses per store
    Set<String> warehousesForStore =
        storeAssignments.stream().map(a -> a.warehouseBusinessUnitCode).collect(Collectors.toSet());
    if (!warehousesForStore.contains(warehouseCode)
        && warehousesForStore.size() >= MAX_WAREHOUSES_PER_STORE) {
      throw new IllegalStateException(
          "Store "
              + storeId
              + " can be fulfilled by at most "
              + MAX_WAREHOUSES_PER_STORE
              + " warehouses");
    }

    // Constraint 3: max 5 product types per warehouse
    Set<Long> productsInWarehouse =
        assignments.findByWarehouse(warehouseCode).stream()
            .map(a -> a.productId)
            .collect(Collectors.toSet());
    if (!productsInWarehouse.contains(productId)
        && productsInWarehouse.size() >= MAX_PRODUCTS_PER_WAREHOUSE) {
      throw new IllegalStateException(
          "Warehouse "
              + warehouseCode
              + " can store at most "
              + MAX_PRODUCTS_PER_WAREHOUSE
              + " types of products");
    }

    FulfilmentAssignment assignment = new FulfilmentAssignment(productId, storeId, warehouseCode);
    assignments.create(assignment);
    return assignment;
  }
}
