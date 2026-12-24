package com.kakum.lodge.apitests.cabins;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import com.kakum.lodge.apitests.support.Money;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import com.kakum.lodge.apitests.support.TestData;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;

@Epic("Kakum Lodge API")
@Feature("Cabins")
@DisplayName("Cabins: /api/cabins")
class CabinsApiTest {

  @Nested
  @Story("GET /api/cabins")
  @DisplayName("GET /api/cabins")
  class ListCabins {

    @Test
    @DisplayName("lists the cabins, one just created among them")
    void listsTheCabins() {
      // given a cabin of this test's own
      long id = TestData.newCabin();

      // when
      Response response = given().when().get("/api/cabins");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "GET", "/api/cabins");
      assertThat(response.jsonPath().getList("id", Long.class)).contains(id);
    }
  }

  @Nested
  @Story("GET /api/cabins/{id}")
  @DisplayName("GET /api/cabins/{id}")
  class GetCabin {

    @Test
    @DisplayName("returns a cabin's id, name, sleeps and nightly rate")
    void returnsTheCabin() {
      // given a cabin of this test's own
      Map<String, Object> request = TestData.cabin();
      long id = given().body(request).when().post("/api/cabins").jsonPath().getLong("id");

      // when
      Response response = given().pathParam("id", id).when().get("/api/cabins/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "GET", "/api/cabins/{id}");
      JsonPath cabin = response.jsonPath();
      assertThat(cabin.getLong("id")).isEqualTo(id);
      assertThat(cabin.getString("name")).isEqualTo(request.get("name"));
      assertThat(cabin.getInt("sleeps")).isEqualTo(TestData.SLEEPS);
      assertThat(Money.at(response, "nightlyRate")).isEqualByComparingTo(TestData.NIGHTLY_RATE);
    }

    @Test
    @DisplayName("answers 404 for an unknown cabin")
    void unknownCabinIsNotFound() {
      // given an id no cabin has
      long id = TestData.UNKNOWN_ID;

      // when
      Response response = given().pathParam("id", id).when().get("/api/cabins/{id}");

      // then
      assertMatches(response, "GET", "/api/cabins/{id}");
      assertThat(assertErrorShape(response, 404).getString("message"))
          .isEqualTo("Cabin " + id + " not found");
    }
  }

  @Nested
  @Story("POST /api/cabins")
  @DisplayName("POST /api/cabins")
  class CreateCabin {

    @Test
    @DisplayName("creates a cabin, with a Location that returns it")
    void createsACabin() {
      // given
      Map<String, Object> request = TestData.cabin();

      // when
      Response response = given().body(request).when().post("/api/cabins");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "POST", "/api/cabins");
      long id = response.jsonPath().getLong("id");
      assertThat(response.header("Location")).endsWith("/api/cabins/" + id);
      assertThat(response.jsonPath().getString("name")).isEqualTo(request.get("name"));
      assertThat(response.jsonPath().getInt("sleeps")).isEqualTo(TestData.SLEEPS);
      assertThat(Money.at(response, "nightlyRate")).isEqualByComparingTo(TestData.NIGHTLY_RATE);

      Response fetched = given().when().get(response.header("Location"));
      assertThat(fetched.statusCode()).isEqualTo(200);
      assertThat(fetched.jsonPath().getString("name")).isEqualTo(request.get("name"));
    }

    @Test
    @DisplayName("answers 400 naming each invalid field")
    void rejectsInvalidInput() {
      // given a blank name, sleeps 0 and no rate
      Map<String, Object> request = Map.of("name", " ", "sleeps", 0);

      // when
      Response response = given().body(request).when().post("/api/cabins");

      // then
      assertMatches(response, "POST", "/api/cabins");
      assertInvalidFields(response, "name", "sleeps", "nightlyRate");
    }
  }

  @Nested
  @Story("PUT /api/cabins/{id}")
  @DisplayName("PUT /api/cabins/{id}")
  class ChangeCabin {

    @Test
    @DisplayName("changes a cabin, and a later GET shows the change")
    void changesACabin() {
      // given a cabin of this test's own
      long id = TestData.newCabin();
      Map<String, Object> change =
          Map.of("name", "Renamed cabin", "sleeps", 3, "nightlyRate", new BigDecimal("1100.00"));

      // when
      Response response = given().pathParam("id", id).body(change).when().put("/api/cabins/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "PUT", "/api/cabins/{id}");
      assertThat(response.jsonPath().getLong("id")).isEqualTo(id);
      assertThat(response.jsonPath().getString("name")).isEqualTo("Renamed cabin");
      assertThat(response.jsonPath().getInt("sleeps")).isEqualTo(3);

      Response fetched = given().pathParam("id", id).when().get("/api/cabins/{id}");
      assertThat(fetched.jsonPath().getString("name")).isEqualTo("Renamed cabin");
      assertThat(Money.at(fetched, "nightlyRate")).isEqualByComparingTo("1100.00");
    }

    @Test
    @DisplayName("answers 404 for an unknown cabin")
    void unknownCabinIsNotFound() {
      // given
      Map<String, Object> change = TestData.cabin();

      // when
      Response response =
          given().pathParam("id", TestData.UNKNOWN_ID).body(change).when().put("/api/cabins/{id}");

      // then
      assertMatches(response, "PUT", "/api/cabins/{id}");
      assertErrorShape(response, 404);
    }

    @Test
    @DisplayName("answers 400 for invalid values, and leaves the cabin as it was")
    void rejectsInvalidValues() {
      // given a cabin of this test's own
      long id = TestData.newCabin();
      Map<String, Object> change = Map.of("name", "", "sleeps", 0, "nightlyRate", -1);

      // when
      Response response = given().pathParam("id", id).body(change).when().put("/api/cabins/{id}");

      // then
      assertMatches(response, "PUT", "/api/cabins/{id}");
      assertInvalidFields(response, "name", "sleeps", "nightlyRate");
      Response fetched = given().pathParam("id", id).when().get("/api/cabins/{id}");
      assertThat(fetched.jsonPath().getInt("sleeps")).isEqualTo(TestData.SLEEPS);
    }
  }

  @Nested
  @Story("DELETE /api/cabins/{id}")
  @DisplayName("DELETE /api/cabins/{id}")
  class DeleteCabin {

    @Test
    @DisplayName("removes a cabin: 204 with no body, then GET answers 404")
    void deletesACabin() {
      // given a cabin of this test's own
      long id = TestData.newCabin();

      // when
      Response response = given().pathParam("id", id).when().delete("/api/cabins/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(204);
      assertMatches(response, "DELETE", "/api/cabins/{id}");
      Response fetched = given().pathParam("id", id).when().get("/api/cabins/{id}");
      assertErrorShape(fetched, 404);
    }

    @Test
    @DisplayName("answers 404 for an unknown cabin")
    void unknownCabinIsNotFound() {
      // given an id no cabin has

      // when
      Response response =
          given().pathParam("id", TestData.UNKNOWN_ID).when().delete("/api/cabins/{id}");

      // then
      assertMatches(response, "DELETE", "/api/cabins/{id}");
      assertErrorShape(response, 404);
    }
  }
}
