package com.kakum.lodge.apitests.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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

  private TestData() {}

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

  /** A new idempotency key: a random UUID, which the key pattern accepts. */
  public static String newKey() {
    return UUID.randomUUID().toString();
  }
}
