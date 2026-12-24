package com.kakum.lodge.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.common.config.NumberReturnType;
import io.restassured.config.JsonConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/**
 * Where the API under test runs, and the request settings every test shares. Every request and
 * response is attached to the Allure report.
 */
public final class Api {

  /** Used when neither {@code api.baseUrl} nor {@code API_BASE_URL} is set. */
  static final String DEFAULT_BASE_URL = "http://localhost:8080";

  private static final RequestSpecification SPEC =
      new RequestSpecBuilder()
          .setBaseUri(baseUrl())
          .setContentType(ContentType.JSON)
          .setAccept(ContentType.JSON)
          .setConfig(
              RestAssuredConfig.config()
                  .jsonConfig(
                      JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL)))
          .addFilter(new AllureRestAssured())
          .log(LogDetail.METHOD)
          .log(LogDetail.URI)
          .build();

  static {
    RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
  }

  private Api() {}

  /**
   * The base URL: the {@code api.baseUrl} system property, else the {@code API_BASE_URL}
   * environment variable, else {@value #DEFAULT_BASE_URL}.
   */
  public static String baseUrl() {
    String fromProperty = System.getProperty("api.baseUrl");
    if (fromProperty != null && !fromProperty.isBlank()) {
      return fromProperty;
    }
    String fromEnvironment = System.getenv("API_BASE_URL");
    if (fromEnvironment != null && !fromEnvironment.isBlank()) {
      return fromEnvironment;
    }
    return DEFAULT_BASE_URL;
  }

  /** Starts a request against the API: JSON in, JSON out, decimals read as BigDecimal. */
  public static RequestSpecification given() {
    return RestAssured.given().spec(SPEC);
  }
}
