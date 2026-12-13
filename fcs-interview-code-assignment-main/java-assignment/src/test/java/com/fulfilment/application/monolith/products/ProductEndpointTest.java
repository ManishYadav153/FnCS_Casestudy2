package com.fulfilment.application.monolith.products;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.core.IsNot.not;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class ProductEndpointTest {

  @Test
  public void testCrudProduct() {
    final String path = "product";

    // List all, should have all 3 products the database has initially:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(containsString("TONSTAD"), containsString("KALLAX"), containsString("BESTÅ"));

    // Delete the TONSTAD:
    given().when().delete(path + "/1").then().statusCode(204);

    // List all, TONSTAD should be missing now:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(not(containsString("TONSTAD")), containsString("KALLAX"), containsString("BESTÅ"));
  }

  @Test
  public void testCreateGetUpdateAndDeleteProduct() {
    final String path = "product";

    Number id =
        given()
            .contentType(ContentType.JSON)
            .body(Map.of("name", "PRODUCT-CRUD", "description", "test", "price", 9.99, "stock", 4))
            .when()
            .post(path)
            .then()
            .statusCode(201)
            .body("name", equalTo("PRODUCT-CRUD"))
            .extract()
            .path("id");

    given()
        .when()
        .get(path + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("PRODUCT-CRUD"))
        .body("stock", equalTo(4));

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "PRODUCT-CRUD-2", "stock", 7))
        .when()
        .put(path + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("PRODUCT-CRUD-2"))
        .body("stock", equalTo(7));

    given().when().delete(path + "/" + id).then().statusCode(204);
    given().when().get(path + "/" + id).then().statusCode(404);
  }

  @Test
  public void testProductErrors() {
    final String path = "product";

    // id must not be set on create
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("id", 50, "name", "PRODUCT-WITH-ID"))
        .when()
        .post(path)
        .then()
        .statusCode(422);

    // name is required on update
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("stock", 1))
        .when()
        .put(path + "/2")
        .then()
        .statusCode(422);

    // unknown product
    given().when().get(path + "/999").then().statusCode(404);
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "NOPE"))
        .when()
        .put(path + "/999")
        .then()
        .statusCode(404);
    given().when().delete(path + "/999").then().statusCode(404);
  }
}
