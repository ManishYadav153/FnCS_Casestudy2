package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * API tests for the warehouse endpoints. They run in-process here (so they count towards code
 * coverage) and again against the packaged application through {@link WarehouseEndpointIT}.
 *
 * <p>All tests share one database seeded by import.sql, so they run in a fixed order and the
 * destructive archive test runs last. They only use the seeded warehouses and the AMSTERDAM-001,
 * AMSTERDAM-002, TILBURG-001, HELMOND-001 and ZWOLLE-001 locations.
 */
@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class WarehouseEndpointTest {

  private static final String PATH = "warehouse";

  @Test
  @Order(1)
  public void testSimpleListWarehouses() {
    // List all, should have all 3 warehouses the database has initially:
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body(containsString("MWH.001"), containsString("MWH.012"), containsString("MWH.023"));
  }

  @Test
  @Order(2)
  public void testGetWarehouseById() {
    given()
        .when()
        .get(PATH + "/3")
        .then()
        .statusCode(200)
        .body("id", equalTo("3"))
        .body("businessUnitCode", equalTo("MWH.023"))
        .body("location", equalTo("TILBURG-001"));

    given().when().get(PATH + "/999").then().statusCode(404);
    given().when().get(PATH + "/abc").then().statusCode(400);
  }

  // ---------- create ----------

  @Test
  @Order(10)
  public void testCreateWarehouse() {
    String id =
        given()
            .contentType(ContentType.JSON)
            .body(warehouse("MWH.100", "AMSTERDAM-002", 20, 5))
            .when()
            .post(PATH)
            .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("businessUnitCode", equalTo("MWH.100"))
            .body("location", equalTo("AMSTERDAM-002"))
            .body("capacity", equalTo(20))
            .body("stock", equalTo(5))
            .extract()
            .path("id");

    given()
        .when()
        .get(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("businessUnitCode", equalTo("MWH.100"));

    given().when().get(PATH).then().statusCode(200).body(containsString("MWH.100"));
  }

  @Test
  @Order(11)
  public void testCreateRejectsDuplicateBusinessUnitCode() {
    createExpecting(warehouse("MWH.012", "AMSTERDAM-002", 10, 0), 400);
  }

  @Test
  @Order(12)
  public void testCreateRejectsUnknownLocation() {
    createExpecting(warehouse("MWH.101", "NOWHERE-001", 10, 0), 400);
  }

  @Test
  @Order(13)
  public void testCreateRejectsWhenLocationIsFull() {
    // TILBURG-001 allows a single warehouse and already has MWH.023
    createExpecting(warehouse("MWH.102", "TILBURG-001", 5, 0), 400);
  }

  @Test
  @Order(14)
  public void testCreateRejectsCapacityAboveLocationMaximum() {
    // HELMOND-001 has a maximum capacity of 45
    createExpecting(warehouse("MWH.103", "HELMOND-001", 46, 0), 400);
  }

  @Test
  @Order(15)
  public void testCreateRejectsStockAboveCapacity() {
    createExpecting(warehouse("MWH.104", "HELMOND-001", 10, 11), 400);
  }

  @Test
  @Order(16)
  public void testCreateRejectsMissingFields() {
    createExpecting(warehouse("MWH.105", "HELMOND-001", null, 0), 400);
  }

  // ---------- replace ----------

  @Test
  @Order(20)
  public void testReplaceWarehouse() {
    // MWH.012 at AMSTERDAM-001: capacity 50, stock 5
    given()
        .contentType(ContentType.JSON)
        .body(warehouse(null, "AMSTERDAM-001", 60, 5))
        .when()
        .post(PATH + "/MWH.012/replacement")
        .then()
        .statusCode(200)
        .body("id", notNullValue())
        .body("businessUnitCode", equalTo("MWH.012"))
        .body("capacity", equalTo(60));

    // Exactly one active MWH.012 remains, and it is the new one.
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("findAll { it.businessUnitCode == 'MWH.012' }.size()", equalTo(1))
        .body("find { it.businessUnitCode == 'MWH.012' }.capacity", equalTo(60));

    // The old warehouse (id 2) is archived.
    given().when().get(PATH + "/2").then().statusCode(404);
  }

  @Test
  @Order(21)
  public void testReplaceUnknownWarehouseReturns404() {
    given()
        .contentType(ContentType.JSON)
        .body(warehouse(null, "AMSTERDAM-001", 10, 0))
        .when()
        .post(PATH + "/MWH.999/replacement")
        .then()
        .statusCode(404);
  }

  @Test
  @Order(22)
  public void testReplaceRejectsStockMismatch() {
    // MWH.023 holds 27 units of stock
    replaceExpecting("MWH.023", warehouse(null, "TILBURG-001", 30, 10), 400);
  }

  @Test
  @Order(23)
  public void testReplaceRejectsCapacityBelowExistingStock() {
    replaceExpecting("MWH.023", warehouse(null, "TILBURG-001", 20, 27), 400);
  }

  @Test
  @Order(24)
  public void testReplaceRejectsInvalidInputWith400() {
    replaceExpecting("MWH.023", warehouse(null, "TILBURG-001", null, 27), 400);
    replaceExpecting("MWH.023", warehouse(null, "NOWHERE-001", 30, 27), 400);
  }

  // ---------- archive (runs last: changes seed data) ----------

  @Test
  @Order(100)
  public void testSimpleCheckingArchivingWarehouses() {
    // List all, should have all initial locations:
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body(
            containsString("MWH.001"),
            containsString("MWH.012"),
            containsString("MWH.023"),
            containsString("ZWOLLE-001"),
            containsString("AMSTERDAM-001"),
            containsString("TILBURG-001"));

    // Archive the ZWOLLE-001:
    given().when().delete(PATH + "/1").then().statusCode(204);

    // List all, ZWOLLE-001 should be missing now:
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body(
            not(containsString("ZWOLLE-001")),
            containsString("AMSTERDAM-001"),
            containsString("TILBURG-001"));

    // Archiving again is a 404: the warehouse is no longer active.
    given().when().delete(PATH + "/1").then().statusCode(404);
  }

  private static Map<String, Object> warehouse(
      String businessUnitCode, String location, Integer capacity, Integer stock) {
    Map<String, Object> body = new HashMap<>();
    body.put("businessUnitCode", businessUnitCode);
    body.put("location", location);
    body.put("capacity", capacity);
    body.put("stock", stock);
    return body;
  }

  private static void createExpecting(Map<String, Object> body, int status) {
    given().contentType(ContentType.JSON).body(body).when().post(PATH).then().statusCode(status);
  }

  private static void replaceExpecting(String buCode, Map<String, Object> body, int status) {
    given()
        .contentType(ContentType.JSON)
        .body(body)
        .when()
        .post(PATH + "/" + buCode + "/replacement")
        .then()
        .statusCode(status);
  }
}
