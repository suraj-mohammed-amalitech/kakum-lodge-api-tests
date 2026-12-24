package com.kakum.lodge.apitests.bookings;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Front-desk bookings")
@DisplayName("Front-desk bookings: /api/bookings")
class FrontDeskBookingsApiTest {

  @Nested
  @Story("GET /api/bookings")
  @DisplayName("GET /api/bookings")
  class ListBookings {

    @Test
    @DisplayName("lists all bookings")
    void listsAllBookings() {
      // given a booking of this test's own
      long cabinId = TestData.newCabin();
      long bookingId = TestData.newFrontDeskBooking(cabinId, day(8), day(11));

      // when
      Response response = given().when().get("/api/bookings");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "GET", "/api/bookings");
      List<Long> ids = response.jsonPath().getList("id", Long.class);
      assertThat(ids).contains(bookingId);
    }

    @Test
    @DisplayName("lists only one cabin's bookings when given its cabinId")
    void listsOneCabinsBookings() {
      // given two bookings on a cabin of this test's own, and one on another cabin
      long cabinId = TestData.newCabin();
      long first = TestData.newFrontDeskBooking(cabinId, day(8), day(11));
      long second = TestData.newFrontDeskBooking(cabinId, day(15), day(17));
      TestData.newFrontDeskBooking(TestData.newCabin(), day(8), day(11));

      // when
      Response response = given().queryParam("cabinId", cabinId).when().get("/api/bookings");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "GET", "/api/bookings");
      assertThat(response.jsonPath().getList("id", Long.class)).containsExactlyInAnyOrder(first, second);
      assertThat(response.jsonPath().getList("cabinId", Long.class)).containsOnly(cabinId);
    }
  }

  @Nested
  @Story("GET /api/bookings/{id}")
  @DisplayName("GET /api/bookings/{id}")
  class GetBooking {

    @Test
    @DisplayName("returns the booking's seven fields and no price")
    void returnsTheBooking() {
      // given a booking of this test's own
      long cabinId = TestData.newCabin();
      long id = TestData.newFrontDeskBooking(cabinId, day(8), day(11));

      // when
      Response response = given().pathParam("id", id).when().get("/api/bookings/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "GET", "/api/bookings/{id}");
      JsonPath booking = response.jsonPath();
      assertThat(booking.getLong("id")).isEqualTo(id);
      assertThat(booking.getLong("cabinId")).isEqualTo(cabinId);
      assertThat(booking.getString("checkIn")).isEqualTo(day(8));
      assertThat(booking.getString("checkOut")).isEqualTo(day(11));
      assertThat(booking.getInt("guests")).isEqualTo(2);
      assertThat(booking.getString("guestName")).isEqualTo("Ama Mensah");
      assertThat(booking.getString("phone")).isEqualTo("0244123456");
      assertThat(booking.getMap("")).doesNotContainKey("price");
    }

    @Test
    @DisplayName("answers 404 for an unknown booking")
    void unknownBookingIsNotFound() {
      // given an id no booking has

      // when
      Response response =
          given().pathParam("id", TestData.UNKNOWN_ID).when().get("/api/bookings/{id}");

      // then
      assertMatches(response, "GET", "/api/bookings/{id}");
      assertErrorShape(response, 404);
    }
  }

  @Nested
  @Story("POST /api/bookings")
  @DisplayName("POST /api/bookings")
  class MakeBooking {

    @Test
    @DisplayName("makes a booking, with a Location that returns it")
    void makesABooking() {
      // given a cabin of this test's own
      long cabinId = TestData.newCabin();
      Map<String, Object> request = TestData.frontDeskBooking(cabinId, day(8), day(11));

      // when
      Response response = given().body(request).when().post("/api/bookings");

      // then
      assertThat(response.statusCode()).isEqualTo(201);
      assertMatches(response, "POST", "/api/bookings");
      long id = response.jsonPath().getLong("id");
      assertThat(response.header("Location")).endsWith("/api/bookings/" + id);
      assertThat(response.jsonPath().getLong("cabinId")).isEqualTo(cabinId);

      Response fetched = given().when().get(response.header("Location"));
      assertThat(fetched.statusCode()).isEqualTo(200);
      assertThat(fetched.jsonPath().getLong("id")).isEqualTo(id);
    }

    @Test
    @DisplayName("answers 404 for an unknown cabin")
    void unknownCabinIsNotFound() {
      // given
      Map<String, Object> request =
          TestData.frontDeskBooking(TestData.UNKNOWN_ID, day(8), day(11));

      // when
      Response response = given().body(request).when().post("/api/bookings");

      // then
      assertMatches(response, "POST", "/api/bookings");
      assertThat(assertErrorShape(response, 404).getString("message"))
          .isEqualTo("Cabin " + TestData.UNKNOWN_ID + " not found");
    }

    @Test
    @DisplayName("answers 400 when check-out is not after check-in")
    void rejectsCheckOutNotAfterCheckIn() {
      // given check-out on the check-in day
      long cabinId = TestData.newCabin();
      Map<String, Object> request = TestData.frontDeskBooking(cabinId, day(8), day(8));

      // when
      Response response = given().body(request).when().post("/api/bookings");

      // then
      assertMatches(response, "POST", "/api/bookings");
      assertThat(assertErrorShape(response, 400).getString("message"))
          .isEqualTo("Check-out must be after check-in");
    }

    @Test
    @DisplayName("answers 400 naming each missing or invalid field")
    void rejectsMissingFields() {
      // given a cabin, guests 0 and nothing else
      Map<String, Object> request = Map.of("cabinId", TestData.newCabin(), "guests", 0);

      // when
      Response response = given().body(request).when().post("/api/bookings");

      // then
      assertMatches(response, "POST", "/api/bookings");
      assertInvalidFields(response, "checkIn", "checkOut", "guests", "guestName", "phone");
    }

    @Test
    @DisplayName("still accepts overlapping dates: the front desk's contract did not change")
    void stillAcceptsAnOverlap() {
      // given a booking on a cabin of this test's own
      long cabinId = TestData.newCabin();
      TestData.newFrontDeskBooking(cabinId, day(8), day(11));
      Map<String, Object> overlapping =
          TestData.frontDeskBooking(cabinId, day(9), day(12));

      // when
      Response response = given().body(overlapping).when().post("/api/bookings");

      // then
      assertThat(response.statusCode()).isEqualTo(201);
      assertMatches(response, "POST", "/api/bookings");
      Response bookings = given().queryParam("cabinId", cabinId).when().get("/api/bookings");
      assertThat(bookings.jsonPath().getList("id")).hasSize(2);
    }
  }

  @Nested
  @Story("PUT /api/bookings/{id}")
  @DisplayName("PUT /api/bookings/{id}")
  class ChangeBooking {

    @Test
    @DisplayName("changes a booking, and a later GET shows the change")
    void changesABooking() {
      // given a booking of this test's own
      long cabinId = TestData.newCabin();
      long id = TestData.newFrontDeskBooking(cabinId, day(8), day(11));
      Map<String, Object> change = TestData.frontDeskBooking(cabinId, day(9), day(13));
      change.put("guests", 3);

      // when
      Response response = given().pathParam("id", id).body(change).when().put("/api/bookings/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(200);
      assertMatches(response, "PUT", "/api/bookings/{id}");
      assertThat(response.jsonPath().getLong("id")).isEqualTo(id);
      assertThat(response.jsonPath().getString("checkIn")).isEqualTo(day(9));
      assertThat(response.jsonPath().getString("checkOut")).isEqualTo(day(13));
      assertThat(response.jsonPath().getInt("guests")).isEqualTo(3);

      Response fetched = given().pathParam("id", id).when().get("/api/bookings/{id}");
      assertThat(fetched.jsonPath().getString("checkOut")).isEqualTo(day(13));
    }

    @Test
    @DisplayName("answers 404 for an unknown booking")
    void unknownBookingIsNotFound() {
      // given
      Map<String, Object> change =
          TestData.frontDeskBooking(TestData.newCabin(), day(8), day(11));

      // when
      Response response =
          given().pathParam("id", TestData.UNKNOWN_ID).body(change).when().put("/api/bookings/{id}");

      // then
      assertMatches(response, "PUT", "/api/bookings/{id}");
      assertErrorShape(response, 404);
    }

    @Test
    @DisplayName("answers 400 for invalid values, and leaves the booking as it was")
    void rejectsInvalidValues() {
      // given a booking of this test's own
      long cabinId = TestData.newCabin();
      long id = TestData.newFrontDeskBooking(cabinId, day(8), day(11));
      Map<String, Object> change = TestData.frontDeskBooking(cabinId, day(8), day(11));
      change.put("guests", 0);
      change.put("guestName", "");

      // when
      Response response = given().pathParam("id", id).body(change).when().put("/api/bookings/{id}");

      // then
      assertMatches(response, "PUT", "/api/bookings/{id}");
      assertInvalidFields(response, "guests", "guestName");
      Response fetched = given().pathParam("id", id).when().get("/api/bookings/{id}");
      assertThat(fetched.jsonPath().getInt("guests")).isEqualTo(2);
    }
  }

  @Nested
  @Story("DELETE /api/bookings/{id}")
  @DisplayName("DELETE /api/bookings/{id}")
  class CancelBooking {

    @Test
    @DisplayName("cancels a booking: 204 with no body, then GET answers 404")
    void cancelsABooking() {
      // given a booking of this test's own
      long id = TestData.newFrontDeskBooking(TestData.newCabin(), day(8), day(11));

      // when
      Response response = given().pathParam("id", id).when().delete("/api/bookings/{id}");

      // then
      assertThat(response.statusCode()).isEqualTo(204);
      assertMatches(response, "DELETE", "/api/bookings/{id}");
      assertErrorShape(given().pathParam("id", id).when().get("/api/bookings/{id}"), 404);
    }

    @Test
    @DisplayName("answers 404 for an unknown booking")
    void unknownBookingIsNotFound() {
      // given an id no booking has

      // when
      Response response =
          given().pathParam("id", TestData.UNKNOWN_ID).when().delete("/api/bookings/{id}");

      // then
      assertMatches(response, "DELETE", "/api/bookings/{id}");
      assertErrorShape(response, 404);
    }
  }
}
