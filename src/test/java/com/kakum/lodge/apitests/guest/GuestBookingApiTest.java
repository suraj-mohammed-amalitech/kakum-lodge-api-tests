package com.kakum.lodge.apitests.guest;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import static com.kakum.lodge.apitests.support.GuestBookings.PATH;
import static com.kakum.lodge.apitests.support.GuestBookings.book;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static com.kakum.lodge.apitests.support.TestData.pastDay;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.Money;
import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Book a cabin")
@Story("Validation and the happy path")
@DisplayName("Book a cabin (guest): POST /api/cabins/{cabinId}/bookings")
class GuestBookingApiTest {

  private long cabinId;

  @BeforeEach
  void aCabinOfThisTestsOwn() {
    cabinId = TestData.newCabin();
  }

  @Test
  @DisplayName("books a free cabin: 201, Location, the booking and its price")
  void booksAFreeCabin() {
    // given three nights on a cabin at 1000.00 a night
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertThat(response.statusCode()).isEqualTo(201);
    assertMatches(response, "POST", PATH);
    JsonPath booking = response.jsonPath();
    long id = booking.getLong("id");
    assertThat(response.header("Location")).endsWith("/api/bookings/" + id);
    assertThat(response.header("Idempotent-Replayed")).isNull();
    assertThat(booking.getLong("cabinId")).isEqualTo(cabinId);
    assertThat(booking.getString("checkIn")).isEqualTo(day(8));
    assertThat(booking.getString("checkOut")).isEqualTo(day(11));
    assertThat(booking.getInt("guests")).isEqualTo(2);
    assertThat(booking.getString("guestName")).isEqualTo("Kofi Boateng");
    assertThat(booking.getString("phone")).isEqualTo("+233 24 412 3456");
    assertThat(Money.at(response, "price.total")).isEqualByComparingTo("3000.00");
    assertThat(booking.getList("price.lines")).hasSize(1);
    assertThat(booking.getInt("price.lines[0].nights")).isEqualTo(3);
    assertThat(Money.at(response, "price.lines[0].nightlyRate"))
        .isEqualByComparingTo(TestData.NIGHTLY_RATE);
    assertThat(Money.at(response, "price.lines[0].subtotal")).isEqualByComparingTo("3000.00");
  }

  @Test
  @DisplayName("the Location returns the same booking, with its price")
  void theLocationReturnsTheBooking() {
    // given a booking just made
    Response created =
        book(cabinId, TestData.newKey(), TestData.guestBooking(day(8), day(11)));

    // when
    Response fetched = given().when().get(created.header("Location"));

    // then
    assertThat(fetched.statusCode()).isEqualTo(200);
    assertMatches(fetched, "GET", "/api/bookings/{id}");
    assertThat(fetched.jsonPath().getLong("id")).isEqualTo(created.jsonPath().getLong("id"));
    assertThat(Money.at(fetched, "price.total")).isEqualByComparingTo("3000.00");
  }

  @Test
  @DisplayName("answers 404 for an unknown cabin")
  void unknownCabinIsNotFound() {
    // given a cabin id no cabin has
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when
    Response response = book(TestData.UNKNOWN_ID, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertThat(assertErrorShape(response, 404).getString("message"))
        .isEqualTo("Cabin " + TestData.UNKNOWN_ID + " not found");
  }

  @Test
  @DisplayName("answers 400 without an Idempotency-Key")
  void requiresAKey() {
    // given no key
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when
    Response response = book(cabinId, null, request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "Idempotency-Key");
  }

  @Test
  @DisplayName("answers 400 for a key shorter than 16 characters")
  void rejectsAShortKey() {
    // given a 15-character key
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when
    Response response = book(cabinId, "fifteen-chars-x", request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "Idempotency-Key");
  }

  @Test
  @DisplayName("answers 400 when check-out is not after check-in")
  void rejectsCheckOutNotAfterCheckIn() {
    // given check-out on the check-in day
    Map<String, Object> request = TestData.guestBooking(day(8), day(8));

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "checkOut");
  }

  @Test
  @DisplayName("answers 400 for a check-in in the past")
  void rejectsAPastCheckIn() {
    // given dates in 2020
    Map<String, Object> request = TestData.guestBooking(pastDay(8), pastDay(11));

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertThat(assertInvalidFields(response, "checkIn").getString("fields.checkIn"))
        .isEqualTo("must not be in the past");
  }

  @Test
  @DisplayName("answers 400 for more guests than the cabin sleeps")
  void rejectsTooManyGuests() {
    // given one more guest than the cabin sleeps
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));
    request.put("guests", TestData.SLEEPS + 1);

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertThat(assertInvalidFields(response, "guests").getString("fields.guests"))
        .startsWith("must be at most " + TestData.SLEEPS);
  }

  @Test
  @DisplayName("answers 400 naming each missing field")
  void rejectsMissingFields() {
    // given an empty body

    // when
    Response response = book(cabinId, TestData.newKey(), Map.of());

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "checkIn", "checkOut", "guests", "guestName", "phone");
  }

  @Test
  @DisplayName("answers 400 for a body that is not JSON")
  void rejectsABodyThatIsNotJson() {
    // given a body that does not parse

    // when
    Response response = book(cabinId, TestData.newKey(), "not json");

    // then
    assertMatches(response, "POST", PATH);
    assertThat(assertErrorShape(response, 400).getString("message"))
        .isEqualTo("Request body is missing or is not valid JSON");
  }

  @Test
  @DisplayName("answers 400 for a cabin id that is not a number")
  void rejectsACabinIdThatIsNotANumber() {
    // given
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when
    Response response = book("abc", TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "cabinId");
  }

  @Test
  @DisplayName("answers 400 for a phone with letters in it")
  void rejectsAPhoneWithLetters() {
    // given
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));
    request.put("phone", "024412abc");

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "phone");
  }

  @Test
  @DisplayName("answers 400 for a guest name over 100 characters")
  void rejectsALongGuestName() {
    // given a 101-character name
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));
    request.put("guestName", "A".repeat(101));

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then
    assertMatches(response, "POST", PATH);
    assertInvalidFields(response, "guestName");
  }
}
