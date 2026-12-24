package com.kakum.lodge.apitests.guest;

import static com.kakum.lodge.apitests.support.Api.given;
import static com.kakum.lodge.apitests.support.ApiErrors.assertErrorShape;
import static com.kakum.lodge.apitests.support.ApiErrors.assertInvalidFields;
import static com.kakum.lodge.apitests.support.GuestBookings.PATH;
import static com.kakum.lodge.apitests.support.GuestBookings.book;
import static com.kakum.lodge.apitests.support.GuestBookings.bookingIdsOf;
import static com.kakum.lodge.apitests.support.OpenApiContract.assertMatches;
import static com.kakum.lodge.apitests.support.TestData.day;
import static org.assertj.core.api.Assertions.assertThat;

import com.kakum.lodge.apitests.support.TestData;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@Epic("Kakum Lodge API")
@Feature("Book a cabin")
@Story("Retry safety")
@DisplayName("Retry safety: the same Idempotency-Key books at most once")
class RetrySafetyApiTest {

  private static final int COPIES = 10;

  private long cabinId;

  @BeforeEach
  void aCabinOfThisTestsOwn() {
    cabinId = TestData.newCabin();
  }

  /** The proof that a create is safe under retry. */
  @Test
  @DisplayName("a repeated create returns the same booking and creates no duplicate")
  void aRepeatedCreateReturnsTheSameBookingAndCreatesNoDuplicate() {
    // given one booking request and one key
    String key = TestData.newKey();
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));

    // when the client sends it, then retries it
    Response first = book(cabinId, key, request);
    Response retry = book(cabinId, key, request);

    // then both answers are the same 201, and only the retry says it is a replay
    assertThat(first.statusCode()).isEqualTo(201);
    assertThat(retry.statusCode()).isEqualTo(201);
    assertMatches(first, "POST", PATH);
    assertMatches(retry, "POST", PATH);
    assertThat(first.header("Idempotent-Replayed")).isNull();
    assertThat(retry.header("Idempotent-Replayed")).isEqualTo("true");
    assertThat(retry.header("Location")).isEqualTo(first.header("Location"));
    assertThat(retry.jsonPath().getMap("")).isEqualTo(first.jsonPath().getMap(""));

    // and the cabin has exactly one booking, with one CREATED event
    long bookingId = first.jsonPath().getLong("id");
    assertThat(bookingIdsOf(cabinId)).containsExactly(bookingId);
    Response history =
        given().pathParam("id", bookingId).when().get("/api/bookings/{id}/history");
    assertThat(history.jsonPath().getList("event")).containsExactly("CREATED");
  }

  @Test
  @DisplayName("ten copies of one request sent at the same moment make one booking")
  void concurrentCopiesMakeOneBooking() throws Exception {
    // given ten threads holding the same request and key
    String key = TestData.newKey();
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));
    CountDownLatch start = new CountDownLatch(1);
    List<Callable<Response>> copies = new ArrayList<>();
    for (int i = 0; i < COPIES; i++) {
      copies.add(
          () -> {
            start.await();
            return book(cabinId, key, request);
          });
    }

    // when they all send at once
    List<Response> responses = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(COPIES)) {
      List<Future<Response>> futures = copies.stream().map(pool::submit).toList();
      start.countDown();
      for (Future<Response> future : futures) {
        responses.add(future.get());
      }
    }

    // then every answer is 201 for the same booking, and only one booking exists
    assertThat(responses).extracting(Response::statusCode).containsOnly(201);
    List<Long> ids = responses.stream().map(r -> r.jsonPath().getLong("id")).toList();
    assertThat(ids).containsOnly(ids.getFirst());
    assertThat(responses)
        .filteredOn(r -> r.header("Idempotent-Replayed") == null)
        .as("answers that are not replays")
        .hasSize(1);
    assertThat(bookingIdsOf(cabinId)).containsExactly(ids.getFirst());
  }

  @Test
  @DisplayName("the same key with a different body answers 422 and books nothing more")
  void theSameKeyWithADifferentBodyIsRefused() {
    // given a booking made with a key
    String key = TestData.newKey();
    Response first = book(cabinId, key, TestData.guestBooking(day(8), day(11)));
    assertThat(first.statusCode()).isEqualTo(201);

    // when the key is sent again with other dates
    Response reused = book(cabinId, key, TestData.guestBooking(day(20), day(22)));

    // then
    assertMatches(reused, "POST", PATH);
    assertThat(assertErrorShape(reused, 422).getString("message")).contains("Idempotency-Key");
    assertThat(bookingIdsOf(cabinId)).containsExactly(first.jsonPath().getLong("id"));
  }

  @Test
  @DisplayName("a refused attempt does not use up the key: the corrected request is booked")
  void aRefusalDoesNotUseUpTheKey() {
    // given an attempt refused for too many guests
    String key = TestData.newKey();
    Map<String, Object> request = TestData.guestBooking(day(8), day(11));
    request.put("guests", TestData.SLEEPS + 1);
    assertInvalidFields(book(cabinId, key, request), "guests");

    // when the client corrects it and sends it with the same key
    request.put("guests", 2);
    Response corrected = book(cabinId, key, request);

    // then it is booked, as a first answer and not a replay
    assertThat(corrected.statusCode()).isEqualTo(201);
    assertMatches(corrected, "POST", PATH);
    assertThat(corrected.header("Idempotent-Replayed")).isNull();
    assertThat(bookingIdsOf(cabinId)).containsExactly(corrected.jsonPath().getLong("id"));
  }
}
