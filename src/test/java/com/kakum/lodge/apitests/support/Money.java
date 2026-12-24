package com.kakum.lodge.apitests.support;

import io.restassured.response.Response;
import java.math.BigDecimal;

/** Reads amounts of money from a response exactly, whatever JSON number form they take. */
public final class Money {

  private Money() {}

  /** The amount at this JSON path, such as {@code nightlyRate} or {@code price.total}. */
  public static BigDecimal at(Response response, String path) {
    String text = response.jsonPath().getString(path);
    if (text == null) {
      throw new AssertionError("No amount at " + path + " in " + response.asString());
    }
    return new BigDecimal(text);
  }
}
