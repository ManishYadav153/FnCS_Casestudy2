package com.fulfilment.application.monolith.fulfilment;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Exercises the fulfilment endpoint. Uses product 2 and store 2, and creates its own warehouses
 * (at EINDHOVEN-001 and VETSBY-001) so it does not depend on, or interfere with, the warehouse
 * tests that share the same database.
 */
@QuarkusTest
public class FulfilmentEndpointTest {

  private static final String PATH = "fulfilment";

  @Test
  void assignAndRemoveFulfilmentUnits() {
    createWarehouse("MWH.F01", "EINDHOVEN-001");
    createWarehouse("MWH.F02", "EINDHOVEN-001");
    createWarehouse("MWH.F03", "VETSBY-001");

    Number firstId =
        given()
            .contentType(ContentType.JSON)
            .body(assignment(2L, 2L, "MWH.F01"))
            .when()
            .post(PATH)
            .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("productId", equalTo(2))
            .body("storeId", equalTo(2))
            .body("warehouseBusinessUnitCode", equalTo("MWH.F01"))
            .extract()
            .path("id");

    post(assignment(2L, 2L, "MWH.F02"), 201);

    // Product 2 already has 2 warehouses for store 2
    post(assignment(2L, 2L, "MWH.F03"), 400);

    // Duplicate
    post(assignment(2L, 2L, "MWH.F01"), 400);

    // Unknown product / store / warehouse
    post(assignment(999L, 2L, "MWH.F01"), 404);
    post(assignment(2L, 999L, "MWH.F01"), 404);
    post(assignment(2L, 2L, "MWH.999"), 404);

    // Missing fields, id set by the client
    post(assignment(null, 2L, "MWH.F01"), 400);
    post(assignment(2L, null, "MWH.F01"), 400);
    post(assignment(2L, 2L, null), 400);
    post(assignment(2L, 2L, " "), 400);
    Map<String, Object> withId = assignment(2L, 2L, "MWH.F01");
    withId.put("id", 5);
    post(withId, 422);

    given().when().get(PATH + "?storeId=2").then().statusCode(200).body("$", hasSize(2));
    given().when().get(PATH).then().statusCode(200);

    given().when().delete(PATH + "/" + firstId).then().statusCode(204);
    given().when().delete(PATH + "/" + firstId).then().statusCode(404);

    // A slot was freed, so a different warehouse can now be assigned.
    post(assignment(2L, 2L, "MWH.F03"), 201);
  }

  private static void createWarehouse(String businessUnitCode, String location) {
    Map<String, Object> body = new HashMap<>();
    body.put("businessUnitCode", businessUnitCode);
    body.put("location", location);
    body.put("capacity", 10);
    body.put("stock", 0);
    given().contentType(ContentType.JSON).body(body).when().post("warehouse").then().statusCode(201);
  }

  private static Map<String, Object> assignment(Long productId, Long storeId, String warehouse) {
    Map<String, Object> body = new HashMap<>();
    body.put("productId", productId);
    body.put("storeId", storeId);
    body.put("warehouseBusinessUnitCode", warehouse);
    return body;
  }

  private static void post(Map<String, Object> body, int status) {
    given().contentType(ContentType.JSON).body(body).when().post(PATH).then().statusCode(status);
  }
}
