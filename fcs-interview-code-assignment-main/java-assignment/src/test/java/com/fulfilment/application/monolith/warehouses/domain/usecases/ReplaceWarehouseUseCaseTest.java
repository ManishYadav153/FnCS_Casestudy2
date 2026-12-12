package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

public class ReplaceWarehouseUseCaseTest {

  /** ZWOLLE-001 and TILBURG-001: 1 warehouse, 40 capacity. AMSTERDAM-001: 2 warehouses, 100. */
  private static final Map<String, Location> LOCATIONS =
      Map.of(
          "ZWOLLE-001", new Location("ZWOLLE-001", 1, 40),
          "AMSTERDAM-001", new Location("AMSTERDAM-001", 2, 100),
          "TILBURG-001", new Location("TILBURG-001", 1, 40));

  private InMemoryWarehouseStore store;
  private ReplaceWarehouseUseCase useCase;
  private int resolverCalls;

  private Warehouse existing;

  @BeforeEach
  void setUp() {
    resolverCalls = 0;
    LocationResolver resolver =
        identifier -> {
          resolverCalls++;
          return LOCATIONS.get(identifier);
        };

    existing = warehouse("MWH.001", "ZWOLLE-001", 30, 10);
    store = new InMemoryWarehouseStore().with(existing);
    useCase = new ReplaceWarehouseUseCase(store, resolver);
  }

  // ---------- happy paths ----------

  @Test
  void replacesWarehouseAtSameLocation() {
    Warehouse replacement = warehouse("MWH.001", "ZWOLLE-001", 40, 10);

    useCase.replace(replacement);

    assertNotNull(existing.archivedAt, "the old warehouse must be archived");
    assertNotNull(replacement.createdAt);
    assertNull(replacement.archivedAt);
    assertEquals(2, store.updated.size());
    assertSame(existing, store.updated.get(0));
    assertSame(replacement, store.updated.get(1));
    assertEquals(0, resolverCalls, "location rules are not re-checked when location is unchanged");
  }

  @Test
  void replacementClearsArchivedAtOnNewWarehouse() {
    Warehouse replacement = warehouse("MWH.001", "ZWOLLE-001", 40, 10);
    replacement.archivedAt = LocalDateTime.of(2020, 1, 1, 0, 0);

    useCase.replace(replacement);

    assertNull(replacement.archivedAt);
  }

  @Test
  void replacesWarehouseAtNewLocation() {
    store.with(warehouse("MWH.002", "AMSTERDAM-001", 50, 0));
    Warehouse replacement = warehouse("MWH.001", "AMSTERDAM-001", 50, 10);

    useCase.replace(replacement);

    assertNotNull(existing.archivedAt);
    assertEquals(2, store.updated.size());
    assertEquals(1, resolverCalls);
  }

  @Test
  void ignoresArchivedWarehousesAtNewLocation() {
    Warehouse archived = warehouse("MWH.002", "TILBURG-001", 40, 0);
    archived.archivedAt = LocalDateTime.now().minusDays(1);
    store.with(archived);

    useCase.replace(warehouse("MWH.001", "TILBURG-001", 40, 10));

    assertEquals(2, store.updated.size());
  }

  @Test
  void allowsCapacityExactlyEqualToExistingStock() {
    useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 10, 10));

    assertEquals(2, store.updated.size());
  }

  // ---------- input validation ----------

  @Test
  void rejectsNullWarehouse() {
    assertRejected(
        IllegalArgumentException.class, "New warehouse must be provided", () -> useCase.replace(null));
  }

  @Test
  void rejectsMissingBusinessUnitCode() {
    assertRejected(
        IllegalArgumentException.class,
        "Business unit code must be provided",
        () -> useCase.replace(warehouse(null, "ZWOLLE-001", 30, 10)));
  }

  @Test
  void rejectsBlankBusinessUnitCode() {
    assertRejected(
        IllegalArgumentException.class,
        "Business unit code must be provided",
        () -> useCase.replace(warehouse(" ", "ZWOLLE-001", 30, 10)));
  }

  @Test
  void rejectsMissingLocation() {
    assertRejected(
        IllegalArgumentException.class,
        "Location must be provided",
        () -> useCase.replace(warehouse("MWH.001", null, 30, 10)));
  }

  @Test
  void rejectsMissingCapacity() {
    assertRejected(
        IllegalArgumentException.class,
        "Capacity must be a positive number",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", null, 10)));
  }

  @Test
  void rejectsZeroCapacity() {
    assertRejected(
        IllegalArgumentException.class,
        "Capacity must be a positive number",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 0, 0)));
  }

  @Test
  void rejectsMissingStock() {
    assertRejected(
        IllegalArgumentException.class,
        "Stock must be zero or a positive number",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 30, null)));
  }

  @Test
  void rejectsNegativeStock() {
    assertRejected(
        IllegalArgumentException.class,
        "Stock must be zero or a positive number",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 30, -1)));
  }

  // ---------- business rules ----------

  @Test
  void rejectsWhenNoWarehouseExistsForBusinessUnitCode() {
    assertRejected(
        IllegalArgumentException.class,
        "No active warehouse found for business unit code 'MWH.999'",
        () -> useCase.replace(warehouse("MWH.999", "ZWOLLE-001", 30, 10)));
  }

  @Test
  void rejectsWhenExistingWarehouseIsArchived() {
    existing.archivedAt = LocalDateTime.now().minusDays(1);

    assertRejected(
        IllegalArgumentException.class,
        "No active warehouse found for business unit code 'MWH.001'",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 30, 10)));
  }

  @Test
  void rejectsWhenMaximumNumberOfWarehousesAtNewLocationIsReached() {
    store.with(warehouse("MWH.002", "TILBURG-001", 20, 0));

    assertRejected(
        IllegalStateException.class,
        "Maximum number of warehouses reached for location TILBURG-001",
        () -> useCase.replace(warehouse("MWH.001", "TILBURG-001", 20, 10)));
  }

  @Test
  void rejectsWhenTotalCapacityAtNewLocationWouldBeExceeded() {
    store.with(warehouse("MWH.002", "AMSTERDAM-001", 70, 0));

    assertRejected(
        IllegalStateException.class,
        "Total capacity for location AMSTERDAM-001 would exceed maximum of 100",
        () -> useCase.replace(warehouse("MWH.001", "AMSTERDAM-001", 31, 10)));
  }

  @Test
  void rejectsCapacitySmallerThanExistingStock() {
    assertRejected(
        IllegalStateException.class,
        "New warehouse capacity must accommodate the stock of the warehouse being replaced",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 9, 9)));
  }

  @Test
  void rejectsStockDifferentFromExistingStock() {
    assertRejected(
        IllegalStateException.class,
        "New warehouse stock must match the stock of the warehouse being replaced",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 30, 11)));
  }

  private void assertRejected(
      Class<? extends RuntimeException> type, String message, Executable call) {
    LocalDateTime archivedAtBefore = existing.archivedAt;
    RuntimeException ex = assertThrows(type, call);
    assertEquals(message, ex.getMessage());
    assertTrue(store.updated.isEmpty(), "nothing must be updated when validation fails");
    assertEquals(
        archivedAtBefore, existing.archivedAt, "old warehouse must not change when rejected");
  }
}
