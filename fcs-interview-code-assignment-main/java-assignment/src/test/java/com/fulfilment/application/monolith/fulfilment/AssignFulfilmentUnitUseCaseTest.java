package com.fulfilment.application.monolith.fulfilment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

public class AssignFulfilmentUnitUseCaseTest {

  /** In-memory {@link FulfilmentAssignmentStore}. */
  static class InMemoryAssignments implements FulfilmentAssignmentStore {
    final List<FulfilmentAssignment> all = new ArrayList<>();

    InMemoryAssignments with(long productId, long storeId, String warehouse) {
      all.add(new FulfilmentAssignment(productId, storeId, warehouse));
      return this;
    }

    @Override
    public List<FulfilmentAssignment> findByStore(Long storeId) {
      return all.stream().filter(a -> a.storeId.equals(storeId)).collect(Collectors.toList());
    }

    @Override
    public List<FulfilmentAssignment> findByWarehouse(String warehouse) {
      return all.stream()
          .filter(a -> a.warehouseBusinessUnitCode.equals(warehouse))
          .collect(Collectors.toList());
    }

    @Override
    public void create(FulfilmentAssignment assignment) {
      all.add(assignment);
    }
  }

  private InMemoryAssignments store;
  private AssignFulfilmentUnitUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryAssignments();
    useCase = new AssignFulfilmentUnitUseCase(store);
  }

  @Test
  void assignsWarehouseToProductForStore() {
    FulfilmentAssignment assignment = useCase.assign(1L, 10L, "MWH.001");

    assertEquals(1L, assignment.productId);
    assertEquals(10L, assignment.storeId);
    assertEquals("MWH.001", assignment.warehouseBusinessUnitCode);
    assertEquals(1, store.all.size());
  }

  @Test
  void rejectsDuplicateAssignment() {
    store.with(1, 10, "MWH.001");

    assertRejected(
        IllegalStateException.class,
        "Warehouse MWH.001 already fulfils product 1 for store 10",
        () -> useCase.assign(1L, 10L, "MWH.001"));
  }

  @Test
  void rejectsMissingInput() {
    assertRejected(
        IllegalArgumentException.class,
        "Product id must be provided",
        () -> useCase.assign(null, 10L, "MWH.001"));
    assertRejected(
        IllegalArgumentException.class,
        "Store id must be provided",
        () -> useCase.assign(1L, null, "MWH.001"));
    assertRejected(
        IllegalArgumentException.class,
        "Warehouse business unit code must be provided",
        () -> useCase.assign(1L, 10L, " "));
  }

  // ---------- constraint 1: max 2 warehouses per product per store ----------

  @Test
  void allowsSecondWarehouseForProductInStore() {
    store.with(1, 10, "MWH.001");

    useCase.assign(1L, 10L, "MWH.002");

    assertEquals(2, store.all.size());
  }

  @Test
  void rejectsThirdWarehouseForProductInStore() {
    store.with(1, 10, "MWH.001").with(1, 10, "MWH.002");

    assertRejected(
        IllegalStateException.class,
        "Product 1 can be fulfilled by at most 2 warehouses per store",
        () -> useCase.assign(1L, 10L, "MWH.003"));
  }

  @Test
  void productLimitIsCountedPerStore() {
    // product 1 already has 2 warehouses, but for a different store
    store.with(1, 20, "MWH.001").with(1, 20, "MWH.002");

    useCase.assign(1L, 10L, "MWH.003");

    assertEquals(3, store.all.size());
  }

  // ---------- constraint 2: max 3 warehouses per store ----------

  @Test
  void rejectsFourthWarehouseForStore() {
    store.with(1, 10, "MWH.001").with(2, 10, "MWH.002").with(3, 10, "MWH.003");

    assertRejected(
        IllegalStateException.class,
        "Store 10 can be fulfilled by at most 3 warehouses",
        () -> useCase.assign(4L, 10L, "MWH.004"));
  }

  @Test
  void allowsNewProductThroughWarehouseAlreadyServingFullStore() {
    store.with(1, 10, "MWH.001").with(2, 10, "MWH.002").with(3, 10, "MWH.003");

    useCase.assign(4L, 10L, "MWH.001");

    assertEquals(4, store.all.size());
  }

  // ---------- constraint 3: max 5 product types per warehouse ----------

  @Test
  void rejectsSixthProductTypeForWarehouse() {
    for (long product = 1; product <= 5; product++) {
      store.with(product, 100 + product, "MWH.001");
    }

    assertRejected(
        IllegalStateException.class,
        "Warehouse MWH.001 can store at most 5 types of products",
        () -> useCase.assign(6L, 10L, "MWH.001"));
  }

  @Test
  void allowsExistingProductOfFullWarehouseForAnotherStore() {
    for (long product = 1; product <= 5; product++) {
      store.with(product, 100 + product, "MWH.001");
    }

    useCase.assign(1L, 10L, "MWH.001");

    assertEquals(6, store.all.size());
  }

  private void assertRejected(
      Class<? extends RuntimeException> type, String message, Executable call) {
    int before = store.all.size();
    RuntimeException ex = assertThrows(type, call);
    assertEquals(message, ex.getMessage());
    assertEquals(before, store.all.size(), "nothing must be stored when the rule is violated");
  }
}
