package com.kakum.lodge.apitests.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Test data that keeps tests independent: each booking test makes its own cabin, and each guest
 * booking its own key, so no test depends on another or on the order they run in.
 */
public final class TestData {

  /** The nightly rate of every cabin a test creates; three nights cost {@code 3000.00}. */
  public static final BigDecimal NIGHTLY_RATE = new BigDecimal("1000.00");

  /** How many guests a test cabin sleeps. */
  public static final int SLEEPS = 4;

  /** A cabin id the API never hands out. */
  public static final long UNKNOWN_ID = 999_999_999L;

  /** Where the stays tests book start: a year from today, so they are never in the past. */
  private static final LocalDate STAYS_START = LocalDate.now().plusYears(1);

  /** Where the past stays tests use start: a year ago, so the API must refuse them. */
  private static final LocalDate PAST_START = LocalDate.now().minusYears(1);

  private TestData() {}

  /**
   * The date {@code n} days after {@link #STAYS_START}. Dates are relative to the day the tests
   * run, so they never go stale; {@code day(8)} to {@code day(11)} is a three-night stay.
   */
  public static String day(int n) {
    return STAYS_START.plusDays(n).toString();
  }

  /** The date {@code n} days after {@link #PAST_START}, for stays that are already over. */
  public static String pastDay(int n) {
    return PAST_START.plusDays(n).toString();
  }

  /** A cabin request with a unique name. */
  public static Map<String, Object> cabin() {
    Map<String, Object> cabin = new LinkedHashMap<>();
    cabin.put("name", "Test cabin " + UUID.randomUUID());
    cabin.put("sleeps", SLEEPS);
    cabin.put("nightlyRate", NIGHTLY_RATE);
    return cabin;
  }

  /** Creates a new cabin for this test alone and returns its id. */
  public static long newCabin() {
    var response = Api.given().body(cabin()).when().post("/api/cabins");
    assertThat(response.statusCode()).as("creating a test cabin").isEqualTo(201);
    return response.jsonPath().getLong("id");
  }

  /** A front-desk booking request, two guests, for this cabin and these dates. */
  public static Map<String, Object> frontDeskBooking(
      long cabinId, String checkIn, String checkOut) {
    Map<String, Object> booking = new LinkedHashMap<>();
    booking.put("cabinId", cabinId);
    booking.put("checkIn", checkIn);
    booking.put("checkOut", checkOut);
    booking.put("guests", 2);
    booking.put("guestName", "Ama Mensah");
    booking.put("phone", "0244123456");
    return booking;
  }

  /** Makes a front-desk booking for this cabin and dates and returns its id. */
  public static long newFrontDeskBooking(long cabinId, String checkIn, String checkOut) {
    var response =
        Api.given().body(frontDeskBooking(cabinId, checkIn, checkOut)).when().post("/api/bookings");
    assertThat(response.statusCode()).as("making a front-desk booking").isEqualTo(201);
    return response.jsonPath().getLong("id");
  }

  /** A guest's booking request, two guests, for these dates; the cabin goes in the URI. */
  public static Map<String, Object> guestBooking(String checkIn, String checkOut) {
    Map<String, Object> booking = new LinkedHashMap<>();
    booking.put("checkIn", checkIn);
    booking.put("checkOut", checkOut);
    booking.put("guests", 2);
    booking.put("guestName", "Kofi Boateng");
    booking.put("phone", "+233 24 412 3456");
    return booking;
  }

  /** A new idempotency key: a random UUID, which the key pattern accepts. */
  public static String newKey() {
    return UUID.randomUUID().toString();
  }
}
