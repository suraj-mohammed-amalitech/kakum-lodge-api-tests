package com.kakum.lodge.apitests.bookings;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import static com.kakum.lodge.apitests.support.GuestBookings.book;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Booking history")
@Story("GET /api/bookings/{id}/history")
@DisplayName("Booking history: GET /api/bookings/{id}/history")
class BookingHistoryApiTest {

  private static final String PATH = "/api/bookings/{id}/history";

  @Test
  @DisplayName("records created, changed and cancelled, in order, readable after the cancellation")
  void recordsEachChangeInOrder() {
    // given a guest booking, changed at the front desk, then cancelled
    long cabinId = TestData.newCabin();
    Response created =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(8), day(11)));
    long id = created.jsonPath().getLong("id");
    Map<String, Object> change = TestData.frontDeskBooking(cabinId, day(8), day(12));
    assertThat(given().pathParam("id", id).body(change)
            .when().put("/api/bookings/{id}").statusCode())
        .as("the change")
        .isEqualTo(200);
    assertThat(given().pathParam("id", id).when().delete("/api/bookings/{id}").statusCode())
        .as("the cancellation")
        .isEqualTo(204);

    // when
    Response response = given().pathParam("id", id).when().get(PATH);

    // then
    assertThat(response.statusCode()).isEqualTo(200);
    assertMatches(response, "GET", PATH);
    assertThat(response.jsonPath().getList("event"))
        .containsExactly("CREATED", "CHANGED", "CANCELLED");
    assertThat(response.jsonPath().getList("booking.id", Long.class)).containsOnly(id);
    assertThat(response.jsonPath().getString("[0].booking.checkOut")).isEqualTo(day(11));
    assertThat(response.jsonPath().getString("[1].booking.checkOut")).isEqualTo(day(12));
    assertThat(response.jsonPath().getList("at")).doesNotContainNull();
  }

  @Test
  @DisplayName("answers 404 for an unknown booking")
  void unknownBookingIsNotFound() {
    // given an id no booking has

    // when
    Response response = given().pathParam("id", TestData.UNKNOWN_ID).when().get(PATH);

    // then
    assertMatches(response, "GET", PATH);
    assertThat(assertErrorShape(response, 404).getString("message"))
        .isEqualTo("Booking " + TestData.UNKNOWN_ID + " not found");
  }

  @Test
  @DisplayName("answers 400 for an id that is not a number")
  void rejectsAnIdThatIsNotANumber() {
    // given

    // when
    Response response = given().pathParam("id", "abc").when().get(PATH);

    // then
    assertMatches(response, "GET", PATH);
    assertInvalidFields(response, "id");
  }
}
