package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Replaces the active warehouse of a business unit: the current warehouse is archived and a new
 * warehouse is created re-using the same business unit code.
 */
@ApplicationScoped
public class ReplaceWarehouseUseCase implements ReplaceWarehouseOperation {

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public ReplaceWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  @Override
  public void replace(Warehouse newWarehouse) {
    if (newWarehouse == null) {
      throw new IllegalArgumentException("New warehouse must be provided");
    }

    if (newWarehouse.businessUnitCode == null || newWarehouse.businessUnitCode.isBlank()) {
      throw new IllegalArgumentException("Business unit code must be provided");
    }

    if (newWarehouse.location == null || newWarehouse.location.isBlank()) {
      throw new IllegalArgumentException("Location must be provided");
    }

    if (newWarehouse.capacity == null || newWarehouse.capacity <= 0) {
      throw new IllegalArgumentException("Capacity must be a positive number");
    }

    if (newWarehouse.stock == null || newWarehouse.stock < 0) {
      throw new IllegalArgumentException("Stock must be zero or a positive number");
    }

    Warehouse existing = warehouseStore.findByBusinessUnitCode(newWarehouse.businessUnitCode);

    if (existing == null || existing.archivedAt != null) {
      throw new WarehouseNotFoundException(
              "No active warehouse found for business unit code '"
                      + newWarehouse.businessUnitCode
                      + "'");
    }

    // Additional validations for replacing a warehouse
    if (newWarehouse.capacity < existing.stock) {
      throw new IllegalStateException(
              "New warehouse capacity must accommodate the stock of the warehouse being replaced");
    }

    if (!existing.stock.equals(newWarehouse.stock)) {
      throw new IllegalStateException(
              "New warehouse stock must match the stock of the warehouse being replaced");
    }

    // Location rules: the warehouse being replaced frees its slot and its capacity, so it is
    // excluded from the counts. This applies whether or not the location changes.
    Location location = resolveLocation(newWarehouse.location);

    List<Warehouse> otherActiveAtLocation =
            warehouseStore.getAll().stream()
                    .filter(
                            w ->
                                    newWarehouse.location.equals(w.location)
                                            && w.archivedAt == null
                                            && !existing.businessUnitCode.equals(w.businessUnitCode))
                    .toList();

    if (otherActiveAtLocation.size() >= location.maxNumberOfWarehouses) {
      throw new IllegalStateException(
              "Maximum number of warehouses reached for location " + newWarehouse.location);
    }

    int otherCapacity =
            otherActiveAtLocation.stream().mapToInt(w -> w.capacity != null ? w.capacity : 0).sum();

    if (otherCapacity + newWarehouse.capacity > location.maxCapacity) {
      throw new IllegalStateException(
              "Total capacity for location "
                      + newWarehouse.location
                      + " would exceed maximum of "
                      + location.maxCapacity);
    }

    LocalDateTime now = LocalDateTime.now();

    existing.archivedAt = now;
    warehouseStore.update(existing);

    newWarehouse.createdAt = now;
    newWarehouse.archivedAt = null;
    warehouseStore.create(newWarehouse);
  }

  private Location resolveLocation(String identifier) {
    Location location;
    try {
      location = locationResolver.resolveByIdentifier(identifier);
    } catch (NoSuchElementException e) {
      location = null;
    }
    if (location == null) {
      throw new IllegalArgumentException("Location '" + identifier + "' is not a valid location");
    }
    return location;
  }
}
