package com.kakum.lodge.apitests.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import io.restassured.response.Response;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks a response against the API's OpenAPI contract ({@code src/test/resources/openapi.json},
 * copied from the API at the commit under test).
 *
 * <p>For the operation named, it checks that the status is one the contract lists, that every
 * header the contract marks required is present, and that the body matches the schema for that
 * status, or is empty when the contract gives none. The schemas allow extra properties, so a field
 * added later fails nothing.
 */
public final class OpenApiContract {

  private static final String CONTRACT = "/openapi.json";
  private static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final JsonNode SPEC = load();
  private static final SchemaRegistry SCHEMAS =
      SchemaRegistry.withDefaultDialect(
          SpecificationVersion.DRAFT_2020_12,
          registry ->
              registry.schemaRegistryConfig(
                  SchemaRegistryConfig.builder().formatAssertionsEnabled(true).build()));
  private static final Map<String, Schema> CACHE = new ConcurrentHashMap<>();

  private OpenApiContract() {}

  /**
   * Fails unless the response matches the contract for this operation.
   *
   * @param response the response to check
   * @param method the HTTP method, such as {@code GET}
   * @param path the path as the contract writes it, such as {@code /api/cabins/{id}}
   */
  public static void assertMatches(Response response, String method, String path) {
    int status = response.statusCode();
    JsonNode operation = SPEC.path("paths").path(path).path(method.toLowerCase(Locale.ROOT));
    if (operation.isMissingNode()) {
      fail("The contract has no operation %s %s", method, path);
    }
    JsonNode documented = operation.path("responses").path(String.valueOf(status));
    if (documented.isMissingNode()) {
      fail(
          "%s %s answered %d, a status the contract does not list (it lists %s)",
          method, path, status, operation.path("responses").propertyNames());
    }

    for (Map.Entry<String, JsonNode> header : documented.path("headers").properties()) {
      if (header.getValue().path("required").asBoolean(false)) {
        assertThat(response.header(header.getKey()))
            .as("%s %s %d: required header %s", method, path, status, header.getKey())
            .isNotBlank();
      }
    }

    JsonNode content = documented.path("content");
    if (content.isMissingNode() || content.isEmpty()) {
      assertThat(response.asString())
          .as("%s %s %d: the contract gives no body", method, path, status)
          .isEmpty();
      return;
    }
    String mediaType = content.propertyNames().iterator().next();
    assertThat(response.contentType())
        .as("%s %s %d: Content-Type", method, path, status)
        .startsWith(mediaType);

    Schema schema =
        CACHE.computeIfAbsent(
            method + " " + path + " " + status,
            key -> schemaFor(content.path(mediaType).path("schema")));
    List<Error> errors = schema.validate(JSON.readTree(response.asString()));
    assertThat(errors)
        .as(
            "%s %s %d: body against the contract%nbody: %s",
            method, path, status, response.asString())
        .isEmpty();
  }

  /** The schema for one response, with the contract's component schemas as {@code $defs}. */
  private static Schema schemaFor(JsonNode responseSchema) {
    ObjectNode root = JSON.createObjectNode();
    root.put("$schema", DIALECT);
    root.set("$defs", SPEC.path("components").path("schemas"));
    root.setAll((ObjectNode) responseSchema.deepCopy());
    return SCHEMAS.getSchema(root);
  }

  /** Reads the contract, pointing its references at {@code $defs}. */
  private static JsonNode load() {
    try (InputStream in = OpenApiContract.class.getResourceAsStream(CONTRACT)) {
      if (in == null) {
        throw new IllegalStateException(CONTRACT + " is not on the test classpath");
      }
      String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      return JSON.readTree(text.replace("#/components/schemas/", "#/$defs/"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
