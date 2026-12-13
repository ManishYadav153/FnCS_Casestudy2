package com.fulfilment.application.monolith.stores;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * API tests for the store endpoints. The legacy store manager is replaced by a recording stub to
 * verify that it is only notified about changes that were committed to the database.
 *
 * <p>Only stores created by these tests are changed; the seeded stores are left as they are.
 */
@QuarkusTest
public class StoreEndpointTest {

  /** Records calls instead of talking to the (simulated) legacy system. */
  static class RecordingLegacyGateway extends LegacyStoreManagerGateway {
    final List<String> calls = new CopyOnWriteArrayList<>();

    @Override
    public void createStoreOnLegacySystem(Store store) {
      calls.add("create:" + store.name + ":" + store.quantityProductsInStock);
    }

    @Override
    public void updateStoreOnLegacySystem(Store store) {
      calls.add("update:" + store.name + ":" + store.quantityProductsInStock);
    }
  }

  private RecordingLegacyGateway legacyGateway;

  @BeforeEach
  void installRecordingGateway() {
    legacyGateway = new RecordingLegacyGateway();
    QuarkusMock.installMockForType(legacyGateway, LegacyStoreManagerGateway.class);
  }

  // ---------- read ----------

  @Test
  void listsAndGetsStores() {
    given().when().get("store").then().statusCode(200).body(containsString("KALLAX"));

    given().when().get("store/2").then().statusCode(200).body("name", equalTo("KALLAX"));

    given().when().get("store/999").then().statusCode(404);
  }

  // ---------- create ----------

  @Test
  void createNotifiesLegacySystemAfterCommit() {
    createStore("STORE-CREATE", 7);

    assertEquals(List.of("create:STORE-CREATE:7"), legacyGateway.calls);
  }

  @Test
  void createThatFailsToCommitDoesNotNotifyLegacySystem() {
    // "KALLAX" already exists and store names are unique: the INSERT fails when the transaction
    // commits, so the legacy system must not hear about it.
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "KALLAX", "quantityProductsInStock", 1))
        .when()
        .post("store")
        .then()
        .statusCode(greaterThanOrEqualTo(400));

    assertTrue(legacyGateway.calls.isEmpty(), "unexpected legacy calls: " + legacyGateway.calls);
  }

  @Test
  void createWithIdIsRejectedAndNotSentToLegacySystem() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("id", 99, "name", "STORE-WITH-ID"))
        .when()
        .post("store")
        .then()
        .statusCode(422)
        .body("code", equalTo(422))
        .body("error", equalTo("Id was invalidly set on request."));

    assertTrue(legacyGateway.calls.isEmpty());
  }

  // ---------- update (PUT) ----------

  @Test
  void updateNotifiesLegacySystemWithPersistedState() {
    long id = createStore("STORE-UPDATE", 1);
    legacyGateway.calls.clear();

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "STORE-UPDATED", "quantityProductsInStock", 3))
        .when()
        .put("store/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("STORE-UPDATED"))
        .body("quantityProductsInStock", equalTo(3));

    assertEquals(List.of("update:STORE-UPDATED:3"), legacyGateway.calls);
  }

  @Test
  void updateRejectsMissingNameAndUnknownStore() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("quantityProductsInStock", 3))
        .when()
        .put("store/2")
        .then()
        .statusCode(422);

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "NOPE"))
        .when()
        .put("store/999")
        .then()
        .statusCode(404);

    assertTrue(legacyGateway.calls.isEmpty());
  }

  // ---------- patch ----------

  @Test
  void patchNotifiesLegacySystemAfterCommit() {
    long id = createStore("STORE-PATCH", 9);
    legacyGateway.calls.clear();

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "STORE-PATCHED", "quantityProductsInStock", 4))
        .when()
        .patch("store/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("STORE-PATCHED"))
        .body("quantityProductsInStock", equalTo(4));

    assertEquals(List.of("update:STORE-PATCHED:4"), legacyGateway.calls);
  }

  @Test
  void patchKeepsZeroStockUntouched() {
    long id = createStore("STORE-PATCH-ZERO", 0);
    legacyGateway.calls.clear();

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "STORE-PATCH-ZERO-2", "quantityProductsInStock", 4))
        .when()
        .patch("store/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("STORE-PATCH-ZERO-2"))
        .body("quantityProductsInStock", equalTo(0));
  }

  @Test
  void patchRejectsMissingNameAndUnknownStore() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("quantityProductsInStock", 3))
        .when()
        .patch("store/2")
        .then()
        .statusCode(422);

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "NOPE"))
        .when()
        .patch("store/999")
        .then()
        .statusCode(404);

    assertTrue(legacyGateway.calls.isEmpty());
  }

  // ---------- delete ----------

  @Test
  void deletesStore() {
    long id = createStore("STORE-DELETE", 1);

    given().when().delete("store/" + id).then().statusCode(204);
    given().when().get("store/" + id).then().statusCode(404);
    given().when().delete("store/" + id).then().statusCode(404);
  }

  private long createStore(String name, int quantity) {
    Number id =
        given()
            .contentType(ContentType.JSON)
            .body(Map.of("name", name, "quantityProductsInStock", quantity))
            .when()
            .post("store")
            .then()
            .statusCode(201)
            .body("name", equalTo(name))
            .extract()
            .path("id");
    return id.longValue();
  }
}
