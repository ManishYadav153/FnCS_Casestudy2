package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

public class CreateWarehouseUseCaseTest {

  /** AMSTERDAM-001: up to 2 warehouses, 100 total capacity. ZWOLLE-001: 1 warehouse, 40. */
  private static final Map<String, Location> LOCATIONS =
      Map.of(
          "AMSTERDAM-001", new Location("AMSTERDAM-001", 2, 100),
          "ZWOLLE-001", new Location("ZWOLLE-001", 1, 40));

  private static final LocationResolver RESOLVER =
      identifier -> {
        Location location = LOCATIONS.get(identifier);
        if (location == null) {
          throw new NoSuchElementException("No location found for identifier: " + identifier);
        }
        return location;
      };

  private InMemoryWarehouseStore store;
  private CreateWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryWarehouseStore();
    useCase = new CreateWarehouseUseCase(store, RESOLVER);
  }

  // ---------- happy path ----------

  @Test
  void createsValidWarehouse() {
    Warehouse warehouse = warehouse("MWH.100", "AMSTERDAM-001", 50, 10);
    warehouse.archivedAt = LocalDateTime.of(2020, 1, 1, 0, 0);
    LocalDateTime before = LocalDateTime.now();

    useCase.create(warehouse);

    assertEquals(1, store.created.size());
    assertSame(warehouse, store.created.get(0));
    assertNotNull(warehouse.createdAt);
    assertFalse(warehouse.createdAt.isBefore(before));
    assertNull(warehouse.archivedAt, "a newly created warehouse must not be archived");
  }

  @Test
  void allowsStockEqualToCapacity() {
    useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 30, 30));

    assertEquals(1, store.created.size());
  }

  @Test
  void allowsZeroStock() {
    useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 30, 0));

    assertEquals(1, store.created.size());
  }

  @Test
  void allowsTotalCapacityExactlyAtLocationMaximum() {
    store.with(warehouse("MWH.001", "AMSTERDAM-001", 60, 0));

    useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 40, 0));

    assertEquals(1, store.created.size());
  }

  @Test
  void ignoresArchivedWarehousesWhenCountingWarehousesAtLocation() {
    Warehouse archived = warehouse("MWH.001", "ZWOLLE-001", 40, 0);
    archived.archivedAt = LocalDateTime.now().minusDays(1);
    store.with(archived);

    useCase.create(warehouse("MWH.100", "ZWOLLE-001", 40, 0));

    assertEquals(1, store.created.size());
  }

  @Test
  void ignoresWarehousesAtOtherLocations() {
    store.with(warehouse("MWH.001", "ZWOLLE-001", 40, 0));

    useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 100, 0));

    assertEquals(1, store.created.size());
  }

  // ---------- input validation ----------

  @Test
  void rejectsNullWarehouse() {
    assertRejected(IllegalArgumentException.class, "Warehouse must be provided", () -> useCase.create(null));
  }

  @Test
  void rejectsMissingBusinessUnitCode() {
    assertRejected(
        IllegalArgumentException.class,
        "Business unit code must be provided",
        () -> useCase.create(warehouse(null, "AMSTERDAM-001", 50, 10)));
  }

  @Test
  void rejectsBlankBusinessUnitCode() {
    assertRejected(
        IllegalArgumentException.class,
        "Business unit code must be provided",
        () -> useCase.create(warehouse("  ", "AMSTERDAM-001", 50, 10)));
  }

  @Test
  void rejectsMissingLocation() {
    assertRejected(
        IllegalArgumentException.class,
        "Location must be provided",
        () -> useCase.create(warehouse("MWH.100", null, 50, 10)));
  }

  @Test
  void rejectsBlankLocation() {
    assertRejected(
        IllegalArgumentException.class,
        "Location must be provided",
        () -> useCase.create(warehouse("MWH.100", "", 50, 10)));
  }

  @Test
  void rejectsMissingCapacity() {
    assertRejected(
        IllegalArgumentException.class,
        "Capacity must be a positive number",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", null, 10)));
  }

  @Test
  void rejectsZeroCapacity() {
    assertRejected(
        IllegalArgumentException.class,
        "Capacity must be a positive number",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 0, 0)));
  }

  @Test
  void rejectsNegativeCapacity() {
    assertRejected(
        IllegalArgumentException.class,
        "Capacity must be a positive number",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", -5, 0)));
  }

  @Test
  void rejectsMissingStock() {
    assertRejected(
        IllegalArgumentException.class,
        "Stock must be zero or a positive number",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 50, null)));
  }

  @Test
  void rejectsNegativeStock() {
    assertRejected(
        IllegalArgumentException.class,
        "Stock must be zero or a positive number",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 50, -1)));
  }

  @Test
  void rejectsStockGreaterThanCapacity() {
    assertRejected(
        IllegalStateException.class,
        "Warehouse capacity can not be less than current stock",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 10, 11)));
  }

  // ---------- business rules ----------

  @Test
  void rejectsDuplicateBusinessUnitCode() {
    store.with(warehouse("MWH.100", "ZWOLLE-001", 20, 0));

    assertRejected(
        IllegalStateException.class,
        "Warehouse with business unit code 'MWH.100' already exists",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 50, 10)));
  }

  @Test
  void rejectsUnknownLocation() {
    assertRejected(
        IllegalArgumentException.class,
        "Location 'UNKNOWN-001' is not a valid location",
        () -> useCase.create(warehouse("MWH.100", "UNKNOWN-001", 50, 10)));
  }

  @Test
  void rejectsWhenMaximumNumberOfWarehousesAtLocationIsReached() {
    store.with(warehouse("MWH.001", "ZWOLLE-001", 10, 0));

    assertRejected(
        IllegalStateException.class,
        "Maximum number of warehouses reached for location ZWOLLE-001",
        () -> useCase.create(warehouse("MWH.100", "ZWOLLE-001", 10, 0)));
  }

  @Test
  void rejectsWhenTotalCapacityAtLocationWouldBeExceeded() {
    store.with(warehouse("MWH.001", "AMSTERDAM-001", 60, 0));

    assertRejected(
        IllegalStateException.class,
        "Total capacity for location AMSTERDAM-001 would exceed maximum of 100",
        () -> useCase.create(warehouse("MWH.100", "AMSTERDAM-001", 41, 0)));
  }

  @Test
  void rejectsSingleWarehouseLargerThanLocationMaximum() {
    assertRejected(
        IllegalStateException.class,
        "Total capacity for location ZWOLLE-001 would exceed maximum of 40",
        () -> useCase.create(warehouse("MWH.100", "ZWOLLE-001", 41, 0)));
  }

  private void assertRejected(
      Class<? extends RuntimeException> type, String message, Executable call) {
    RuntimeException ex = assertThrows(type, call);
    assertEquals(message, ex.getMessage());
    assertTrue(store.created.isEmpty(), "nothing must be created when validation fails");
  }
}
