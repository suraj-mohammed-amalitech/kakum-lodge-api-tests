package com.kakum.lodge.apitests.search;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import static com.kakum.lodge.apitests.support.GuestBookings.book;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.Money;
import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Availability")
@Story("GET /api/availability")
@DisplayName("Availability: GET /api/availability")
class AvailabilityApiTest {

  private static final String PATH = "/api/availability";

  private long cabinId;

  @BeforeEach
  void aCabinOfThisTestsOwn() {
    cabinId = TestData.newCabin();
  }

  private Response search(String checkIn, String checkOut, int guests) {
    return given()
        .queryParam("checkIn", checkIn)
        .queryParam("checkOut", checkOut)
        .queryParam("guests", guests)
        .when()
        .get(PATH);
  }

  @Test
  @DisplayName("lists a free cabin, with the price of the stay")
  void listsAFreeCabinWithItsPrice() {
    // given a free cabin at 1000.00 a night

    // when three nights are searched
    Response response = search(day(8), day(11), 2);

    // then
    assertThat(response.statusCode()).isEqualTo(200);
    assertMatches(response, "GET", PATH);
    String mine = "find { it.cabinId == " + cabinId + " }";
    assertThat(response.jsonPath().getMap(mine)).as("this test's cabin").isNotNull();
    assertThat(response.jsonPath().getInt(mine + ".sleeps")).isEqualTo(TestData.SLEEPS);
    assertThat(Money.at(response, mine + ".price.total")).isEqualByComparingTo("3000.00");
  }

  @Test
  @DisplayName("leaves out a cabin booked for some of those nights")
  void leavesOutABookedCabin() {
    // given the cabin booked from 9 to 10 January
    Response booked =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(9), day(10)));
    assertThat(booked.statusCode()).as("the booking").isEqualTo(201);

    // when 8 to 11 January is searched
    Response response = search(day(8), day(11), 2);

    // then
    assertThat(response.statusCode()).isEqualTo(200);
    assertMatches(response, "GET", PATH);
    assertThat(response.jsonPath().getList("cabinId", Long.class)).doesNotContain(cabinId);
  }

  @Test
  @DisplayName("leaves out a cabin too small for the party")
  void leavesOutACabinTooSmall() {
    // given a free cabin that sleeps four

    // when a party of five searches
    Response response = search(day(8), day(11), TestData.SLEEPS + 1);

    // then
    assertThat(response.statusCode()).isEqualTo(200);
    assertMatches(response, "GET", PATH);
    assertThat(response.jsonPath().getList("cabinId", Long.class)).doesNotContain(cabinId);
    assertThat(response.jsonPath().getList("sleeps", Integer.class))
        .allSatisfy(sleeps -> assertThat(sleeps).isGreaterThanOrEqualTo(TestData.SLEEPS + 1));
  }

  @Test
  @DisplayName("answers 400 without dates")
  void requiresDates() {
    // given no query

    // when
    Response response = given().when().get(PATH);

    // then
    assertMatches(response, "GET", PATH);
    assertInvalidFields(response, "checkIn", "checkOut");
  }

  @Test
  @DisplayName("answers 400 when check-out is before check-in")
  void rejectsCheckOutBeforeCheckIn() {
    // given dates the wrong way round

    // when
    Response response = search(day(11), day(8), 2);

    // then
    assertMatches(response, "GET", PATH);
    assertInvalidFields(response, "checkOut");
  }
}
