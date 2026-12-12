package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ArchiveWarehouseUseCaseTest {

  private InMemoryWarehouseStore store;
  private ArchiveWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryWarehouseStore();
    useCase = new ArchiveWarehouseUseCase(store);
  }

  @Test
  void archivesActiveWarehouse() {
    Warehouse warehouse = warehouse("MWH.001", "ZWOLLE-001", 100, 10);
    store.with(warehouse);
    LocalDateTime before = LocalDateTime.now();

    useCase.archive(warehouse);

    assertNotNull(warehouse.archivedAt);
    assertFalse(warehouse.archivedAt.isBefore(before));
    assertEquals(1, store.updated.size());
    assertSame(warehouse, store.updated.get(0));
  }

  @Test
  void doesNothingWhenWarehouseIsAlreadyArchived() {
    LocalDateTime archivedAt = LocalDateTime.of(2024, 1, 1, 12, 0);
    Warehouse warehouse = warehouse("MWH.001", "ZWOLLE-001", 100, 10);
    warehouse.archivedAt = archivedAt;

    useCase.archive(warehouse);

    assertEquals(archivedAt, warehouse.archivedAt);
    assertTrue(store.updated.isEmpty());
  }

  @Test
  void rejectsNullWarehouse() {
    IllegalArgumentException ex =
        assertThrows(IllegalArgumentException.class, () -> useCase.archive(null));

    assertEquals("Warehouse must be provided", ex.getMessage());
    assertTrue(store.updated.isEmpty());
  }
}
