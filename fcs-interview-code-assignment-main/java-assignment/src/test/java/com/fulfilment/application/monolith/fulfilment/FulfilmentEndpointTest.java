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
 * Exercises the fulfilment endpoint against the seeded data (products 1-3, stores 1-3, warehouses
 * MWH.001, MWH.012, MWH.023). Uses product 2 and store 2 only, which no other test changes.
 */
@QuarkusTest
public class FulfilmentEndpointTest {

  private static final String PATH = "fulfilment";

  @Test
  void assignAndRemoveFulfilmentUnits() {
    Number firstId =
        given()
            .contentType(ContentType.JSON)
            .body(assignment(2L, 2L, "MWH.001"))
            .when()
            .post(PATH)
            .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("warehouseBusinessUnitCode", equalTo("MWH.001"))
            .extract()
            .path("id");

    post(assignment(2L, 2L, "MWH.012"), 201);

    // Product 2 already has 2 warehouses for store 2
    post(assignment(2L, 2L, "MWH.023"), 400);

    // Duplicate
    post(assignment(2L, 2L, "MWH.001"), 400);

    // Unknown product / store / warehouse
    post(assignment(999L, 2L, "MWH.001"), 404);
    post(assignment(2L, 999L, "MWH.001"), 404);
    post(assignment(2L, 2L, "MWH.999"), 404);

    // Missing field
    post(assignment(2L, 2L, null), 400);

    given()
        .when()
        .get(PATH + "?storeId=2")
        .then()
        .statusCode(200)
        .body("$", hasSize(2));

    given().when().delete(PATH + "/" + firstId).then().statusCode(204);
    given().when().delete(PATH + "/" + firstId).then().statusCode(404);

    // A slot was freed, so a different warehouse can now be assigned.
    post(assignment(2L, 2L, "MWH.023"), 201);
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
