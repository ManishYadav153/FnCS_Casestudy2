package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.NoSuchElementException;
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

  private static final LocationResolver RESOLVER =
      identifier -> {
        Location location = LOCATIONS.get(identifier);
        if (location == null) {
          throw new NoSuchElementException("No location found for identifier: " + identifier);
        }
        return location;
      };

  private InMemoryWarehouseStore store;
  private ReplaceWarehouseUseCase useCase;
  private Warehouse existing;

  @BeforeEach
  void setUp() {
    existing = warehouse("MWH.001", "ZWOLLE-001", 30, 10);
    store = new InMemoryWarehouseStore().with(existing);
    useCase = new ReplaceWarehouseUseCase(store, RESOLVER);
  }

  // ---------- happy paths ----------

  @Test
  void archivesOldWarehouseAndCreatesNewOneWithSameBusinessUnitCode() {
    Warehouse replacement = warehouse("MWH.001", "ZWOLLE-001", 40, 10);

    useCase.replace(replacement);

    assertNotNull(existing.archivedAt, "the old warehouse must be archived");
    assertEquals(1, store.updated.size());
    assertSame(existing, store.updated.get(0));

    assertEquals(1, store.created.size(), "the new warehouse must be created, not updated");
    assertSame(replacement, store.created.get(0));
    assertNotNull(replacement.createdAt);
    assertNull(replacement.archivedAt);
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
    assertSame(replacement, store.created.get(0));
  }

  @Test
  void replacedWarehouseDoesNotCountTowardsLimitsAtItsOwnLocation() {
    // ZWOLLE-001 allows only one warehouse; the one being replaced frees its slot.
    useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 40, 10));

    assertEquals(1, store.created.size());
  }

  @Test
  void ignoresArchivedWarehousesAtNewLocation() {
    Warehouse archived = warehouse("MWH.002", "TILBURG-001", 40, 0);
    archived.archivedAt = LocalDateTime.now().minusDays(1);
    store.with(archived);

    useCase.replace(warehouse("MWH.001", "TILBURG-001", 40, 10));

    assertEquals(1, store.created.size());
  }

  @Test
  void allowsCapacityExactlyEqualToExistingStock() {
    useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 10, 10));

    assertEquals(1, store.created.size());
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

  @Test
  void rejectsUnknownLocation() {
    assertRejected(
        IllegalArgumentException.class,
        "Location 'NOWHERE-001' is not a valid location",
        () -> useCase.replace(warehouse("MWH.001", "NOWHERE-001", 30, 10)));
  }

  // ---------- business rules ----------

  @Test
  void rejectsWhenNoWarehouseExistsForBusinessUnitCode() {
    assertRejected(
        WarehouseNotFoundException.class,
        "No active warehouse found for business unit code 'MWH.999'",
        () -> useCase.replace(warehouse("MWH.999", "ZWOLLE-001", 30, 10)));
  }

  @Test
  void rejectsWhenExistingWarehouseIsArchived() {
    existing.archivedAt = LocalDateTime.now().minusDays(1);

    assertRejected(
        WarehouseNotFoundException.class,
        "No active warehouse found for business unit code 'MWH.001'",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 30, 10)));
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
  void rejectsCapacityAboveLocationMaximumEvenWhenLocationIsUnchanged() {
    assertRejected(
        IllegalStateException.class,
        "Total capacity for location ZWOLLE-001 would exceed maximum of 40",
        () -> useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 41, 10)));
  }

  private void assertRejected(
      Class<? extends RuntimeException> type, String message, Executable call) {
    LocalDateTime archivedAtBefore = existing.archivedAt;
    RuntimeException ex = assertThrows(type, call);
    assertEquals(message, ex.getMessage());
    assertTrue(store.updated.isEmpty(), "nothing must be updated when validation fails");
    assertTrue(store.created.isEmpty(), "nothing must be created when validation fails");
    assertEquals(
        archivedAtBefore, existing.archivedAt, "old warehouse must not change when rejected");
  }
}
