package com.kakum.lodge.apitests.guest;

import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.GuestBookings.PATH;
import static com.kakum.lodge.apitests.support.GuestBookings.book;
import static com.kakum.lodge.apitests.support.GuestBookings.bookingIdsOf;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Book a cabin")
@Story("Overlapping dates")
@DisplayName("Overlapping dates: a guest cannot book nights already taken")
class OverlapApiTest {

  private long cabinId;
  private long existing;

  @BeforeEach
  void aCabinBookedFrom8To11January() {
    cabinId = TestData.newCabin();
    Response booked =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(8), day(11)));
    assertThat(booked.statusCode()).as("the existing booking").isEqualTo(201);
    existing = booked.jsonPath().getLong("id");
  }

  /** The proof that an overlapping booking is rejected. */
  @Test
  @DisplayName("an overlapping stay is rejected with 409, whichever way it overlaps")
  void anOverlappingStayIsRejectedWith409() {
    // given the cabin booked from 8 to 11 January, and four stays that overlap it
    String[][] overlaps = {
      {day(8), day(11)}, // the same dates
      {day(10), day(13)}, // starting inside
      {day(6), day(9)}, // ending inside
      {day(7), day(12)}, // covering the whole stay
    };

    SoftAssertions softly = new SoftAssertions();
    for (String[] stay : overlaps) {
      // when each is booked with a new key
      Response response = book(cabinId, TestData.newKey(), TestData.guestBooking(stay[0], stay[1]));

      // then each is refused, naming the cabin
      softly
          .assertThat(response.statusCode())
          .as("%s to %s", stay[0], stay[1])
          .isEqualTo(409);
      if (response.statusCode() == 409) {
        assertMatches(response, "POST", PATH);
        softly
            .assertThat(assertErrorShape(response, 409).getString("message"))
            .as("%s to %s: message", stay[0], stay[1])
            .contains("Cabin " + cabinId);
      }
    }
    softly.assertAll();

    // and the cabin still has only the first booking
    assertThat(bookingIdsOf(cabinId)).containsExactly(existing);
  }

  @Test
  @DisplayName("a stay starting on the day the other leaves is booked")
  void aStayStartingOnTheCheckOutDayIsBooked() {
    // given the cabin booked from 8 to 11 January

    // when a stay from the 11th is booked
    Response response =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(11), day(13)));

    // then
    assertThat(response.statusCode()).isEqualTo(201);
    assertMatches(response, "POST", PATH);
    assertThat(bookingIdsOf(cabinId)).hasSize(2);
  }

  @Test
  @DisplayName("a stay ending on the day the other arrives is booked")
  void aStayEndingOnTheCheckInDayIsBooked() {
    // given the cabin booked from 8 to 11 January

    // when a stay ending on the 8th is booked
    Response response =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(5), day(8)));

    // then
    assertThat(response.statusCode()).isEqualTo(201);
    assertMatches(response, "POST", PATH);
    assertThat(bookingIdsOf(cabinId)).hasSize(2);
  }
}
