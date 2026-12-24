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
import com.kakum.lodge.apitests.support.TestDataReader;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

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

  /**
   * One guest booking case, read from {@code testdata/invalid-guest-bookings.json} or {@code
   * testdata/valid-guest-bookings.json}: a valid booking with its dates and at most one field
   * changed.
   */
  record BookingCase(
      String tcId,
      String name,
      Boolean past,
      int checkInDay,
      int checkOutDay,
      String field,
      Object value,
      Integer length,
      String expectedField,
      String messageStartsWith) {

    /** The request: a valid guest booking with this case's dates and one field changed. */
    Map<String, Object> request() {
      Map<String, Object> request =
          Boolean.TRUE.equals(past)
              ? TestData.guestBooking(pastDay(checkInDay), pastDay(checkOutDay))
              : TestData.guestBooking(day(checkInDay), day(checkOutDay));
      if (field != null) {
        request.put(field, length != null ? "A".repeat(length) : value);
      }
      return request;
    }

    @Override
    public String toString() {
      return tcId + ": " + name;
    }
  }

  static Stream<BookingCase> invalidBookings() {
    return TestDataReader.fromJson("/testdata/invalid-guest-bookings.json", BookingCase.class)
        .stream();
  }

  static Stream<BookingCase> validBookings() {
    return TestDataReader.fromJson("/testdata/valid-guest-bookings.json", BookingCase.class)
        .stream();
  }

  @ParameterizedTest(name = "answers 400 for {0}")
  @MethodSource("invalidBookings")
  void rejectsAnInvalidBooking(BookingCase invalid) {
    // given a guest booking with one value the API must refuse
    Map<String, Object> request = invalid.request();

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then it is refused, naming the field at fault
    assertMatches(response, "POST", PATH);
    JsonPath error = assertInvalidFields(response, invalid.expectedField());
    if (invalid.messageStartsWith() != null) {
      assertThat(error.getString("fields." + invalid.expectedField()))
          .startsWith(invalid.messageStartsWith());
    }
  }

  @ParameterizedTest(name = "books {0}")
  @MethodSource("validBookings")
  void acceptsAValueAtTheLimit(BookingCase valid) {
    // given a guest booking with a value exactly at a limit the API allows
    Map<String, Object> request = valid.request();

    // when
    Response response = book(cabinId, TestData.newKey(), request);

    // then it is booked, with the value as sent
    assertThat(response.statusCode()).isEqualTo(201);
    assertMatches(response, "POST", PATH);
    assertThat(response.header("Location"))
        .endsWith("/api/bookings/" + response.jsonPath().getLong("id"));
    assertThat(response.jsonPath().getString(valid.field()))
        .isEqualTo(String.valueOf(request.get(valid.field())));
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
}
