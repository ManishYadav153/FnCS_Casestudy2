package com.fulfilment.application.monolith.stores;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

/**
 * The gateway only simulates the legacy system by writing (and deleting) a temporary file, so the
 * best we can check is that both operations complete without failing.
 */
public class LegacyStoreManagerGatewayTest {

  private final LegacyStoreManagerGateway gateway = new LegacyStoreManagerGateway();

  @Test
  void createAndUpdateCompleteWithoutErrors() {
    Store store = new Store("LEGACY-STORE");
    store.quantityProductsInStock = 3;

    assertDoesNotThrow(() -> gateway.createStoreOnLegacySystem(store));
    assertDoesNotThrow(() -> gateway.updateStoreOnLegacySystem(store));
  }

  @Test
  void swallowsErrorsFromTheSimulatedSystem() {
    // A name containing a path separator is not a valid temp-file prefix, so the simulated write
    // fails; the gateway logs and swallows it, like a fire-and-forget integration.
    assertDoesNotThrow(() -> gateway.createStoreOnLegacySystem(new Store("bad/name")));
  }
}
