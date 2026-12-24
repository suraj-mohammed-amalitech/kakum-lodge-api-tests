package com.kakum.lodge.apitests.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;

/** Checks for the error shape every failure shares. */
public final class ApiErrors {

  private ApiErrors() {}

  /**
   * Fails unless the body is the shared error shape for this status: {@code timestamp}, {@code
   * status}, {@code error}, {@code message} and {@code fields}.
   *
   * @return the body, for checks on its message and fields
   */
  public static JsonPath assertErrorShape(Response response, int status) {
    assertThat(response.statusCode()).as("status").isEqualTo(status);
    JsonPath body = response.jsonPath();
    assertThat(body.getMap("")).containsKeys("timestamp", "status", "error", "message", "fields");
    assertThat(body.getString("timestamp")).as("timestamp").isNotBlank();
    assertThat(body.getInt("status")).as("status in the body").isEqualTo(status);
    assertThat(body.getString("error")).as("error").isNotBlank();
    assertThat(body.getString("message")).as("message").isNotBlank();
    return body;
  }

  /** Fails unless the error is a {@code 400} whose {@code fields} names each of these inputs. */
  public static JsonPath assertInvalidFields(Response response, String... fields) {
    JsonPath body = assertErrorShape(response, 400);
    assertThat(body.getMap("fields")).as("fields").containsKeys((Object[]) fields);
    return body;
  }
}
