package com.kakum.lodge.apitests.support;

import io.restassured.response.Response;
import java.util.List;

/** Requests to the guest's book-a-cabin endpoint, and a count of what they booked. */
public final class GuestBookings {

  /** The endpoint, as the contract writes it. */
  public static final String PATH = "/api/cabins/{cabinId}/bookings";

  private GuestBookings() {}

  /**
   * Sends a guest booking.
   *
   * @param cabinId the cabin, or any value for the path, such as a string that is not a number
   * @param key the {@code Idempotency-Key}, or {@code null} to send none
   * @param body the request body: a map, or a string sent as it is
   */
  public static Response book(Object cabinId, String key, Object body) {
    var request = Api.given().pathParam("cabinId", cabinId).body(body);
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return request.when().post(PATH);
  }

  /** The ids of the bookings this cabin has, from the front desk's list. */
  public static List<Long> bookingIdsOf(long cabinId) {
    return Api.given()
        .queryParam("cabinId", cabinId)
        .when()
        .get("/api/bookings")
        .jsonPath()
        .getList("id", Long.class);
  }
}
