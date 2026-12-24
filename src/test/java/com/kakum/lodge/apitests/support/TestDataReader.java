package com.kakum.lodge.apitests.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Reads test inputs kept as JSON under {@code src/test/resources/testdata}. */
public final class TestDataReader {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private TestDataReader() {}

  /**
   * Reads a JSON array of test cases.
   *
   * @param resource the file on the test classpath, such as {@code /testdata/cases.json}
   * @param type the class each array element is read into
   */
  public static <T> List<T> fromJson(String resource, Class<T> type) {
    try (InputStream in = TestDataReader.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException(resource + " is not on the test classpath");
      }
      return JSON.readValue(in, JSON.getTypeFactory().constructCollectionType(List.class, type));
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read " + resource, e);
    }
  }
}
