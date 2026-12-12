package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.util.ArrayList;
import java.util.List;

/**
 * Simple in-memory {@link WarehouseStore} for use case unit tests. Records every call to
 * {@link #create} and {@link #update} so tests can assert on what the use case asked the store to
 * do.
 *
 * <p>{@link #findByBusinessUnitCode} returns any matching warehouse, archived or not, so that the
 * use cases' own "archived" checks can be exercised.
 */
class InMemoryWarehouseStore implements WarehouseStore {

  final List<Warehouse> warehouses = new ArrayList<>();
  final List<Warehouse> created = new ArrayList<>();
  final List<Warehouse> updated = new ArrayList<>();

  InMemoryWarehouseStore with(Warehouse... existing) {
    warehouses.addAll(List.of(existing));
    return this;
  }

  @Override
  public List<Warehouse> getAll() {
    return new ArrayList<>(warehouses);
  }

  @Override
  public void create(Warehouse warehouse) {
    created.add(warehouse);
    warehouses.add(warehouse);
  }

  @Override
  public void update(Warehouse warehouse) {
    updated.add(warehouse);
  }

  @Override
  public void remove(Warehouse warehouse) {
    warehouses.remove(warehouse);
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    return warehouses.stream()
        .filter(w -> buCode.equals(w.businessUnitCode))
        .findFirst()
        .orElse(null);
  }

  static Warehouse warehouse(String buCode, String location, Integer capacity, Integer stock) {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = buCode;
    warehouse.location = location;
    warehouse.capacity = capacity;
    warehouse.stock = stock;
    return warehouse;
  }
}
