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
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Where the API under test runs, and the request settings every test shares. Every request and
 * response is attached to the Allure report.
 */
public final class Api {

  /** The config file read when neither {@code api.baseUrl} nor {@code API_BASE_URL} is set. */
  private static final String CONFIG =
      "/config/" + System.getProperty("env", "dev") + ".properties";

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
   * environment variable, else {@code api.baseUrl} in {@code config/<env>.properties} ({@code env}
   * defaults to {@code dev}).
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
    return fromConfigFile();
  }

  private static String fromConfigFile() {
    Properties config = new Properties();
    try (InputStream in = Api.class.getResourceAsStream(CONFIG)) {
      if (in == null) {
        throw new IllegalStateException(CONFIG + " is not on the test classpath");
      }
      config.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read " + CONFIG, e);
    }
    String url = config.getProperty("api.baseUrl");
    if (url == null || url.isBlank()) {
      throw new IllegalStateException("api.baseUrl is not set in " + CONFIG);
    }
    return url;
  }

  /** Starts a request against the API: JSON in, JSON out, decimals read as BigDecimal. */
  public static RequestSpecification given() {
    return RestAssured.given().spec(SPEC);
  }
}
