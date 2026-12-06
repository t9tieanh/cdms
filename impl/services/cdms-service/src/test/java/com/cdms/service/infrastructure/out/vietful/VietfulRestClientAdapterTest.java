package com.cdms.service.infrastructure.out.vietful;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import com.cdms.service.infrastructure.config.PollProperties;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class VietfulRestClientAdapterTest {

  private static final String PRODUCTS = "http://vietful.test/api/v1/Products";

  private MockRestServiceServer server;
  private VietfulRestClientAdapter adapter;

  @BeforeEach
  void createAdapter() {
    PollProperties properties =
        new PollProperties(
            true,
            URI.create("http://vietful.test"),
            2,
            100,
            Duration.ofSeconds(1),
            Duration.ofSeconds(1),
            new PollProperties.Retry(3, Duration.ofMillis(1), 2, Duration.ofMillis(5)),
            new PollProperties.CircuitBreaker(50, 4, Duration.ofMinutes(1)));

    RestClient.Builder builder = RestClient.builder().baseUrl(properties.baseUrl());
    server = MockRestServiceServer.bindTo(builder).build();

    adapter = new VietfulRestClientAdapter(builder.build(), properties);
  }

  @Test
  void returnsTheItemsOfThePage() {
    server
        .expect(requestTo(PRODUCTS + "?PageIndex=1&PageSize=2"))
        .andRespond(
            withSuccess("[{\"productId\":1},{\"productId\":2}]", MediaType.APPLICATION_JSON));

    assertThat(adapter.fetchPage(1, 2)).hasSize(2);
    server.verify();
  }

  @Test
  void retriesServerErrorAndTooManyRequests() {
    server.expect(requestTo(startsWith(PRODUCTS))).andRespond(withServerError());
    server
        .expect(requestTo(startsWith(PRODUCTS)))
        .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
    server
        .expect(requestTo(startsWith(PRODUCTS)))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

    assertThat(adapter.fetchPage(0, 2)).isEmpty();
    server.verify();
  }

  @Test
  void retriesTimeout() {
    server
        .expect(requestTo(startsWith(PRODUCTS)))
        .andRespond(withException(new SocketTimeoutException("read timed out")));
    server
        .expect(requestTo(startsWith(PRODUCTS)))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

    assertThat(adapter.fetchPage(0, 2)).isEmpty();
    server.verify();
  }

  @Test
  void givesUpAfterMaxAttempts() {
    server
        .expect(ExpectedCount.times(3), requestTo(startsWith(PRODUCTS)))
        .andRespond(withServerError());

    assertThatThrownBy(() -> adapter.fetchPage(0, 2)).isInstanceOf(HttpServerErrorException.class);
    server.verify();
  }

  @Test
  void doesNotRetryClientError() {
    server
        .expect(ExpectedCount.once(), requestTo(startsWith(PRODUCTS)))
        .andRespond(withStatus(HttpStatus.NOT_FOUND));

    assertThatThrownBy(() -> adapter.fetchPage(0, 2))
        .isInstanceOf(HttpClientErrorException.NotFound.class);
    server.verify();
  }

  @Test
  void openCircuitFailsWithoutCallingVietful() {
    server
        .expect(ExpectedCount.times(4), requestTo(startsWith(PRODUCTS)))
        .andRespond(withServerError());

    assertThatThrownBy(() -> adapter.fetchPage(0, 2)).isInstanceOf(HttpServerErrorException.class);
    assertThatThrownBy(() -> adapter.fetchPage(0, 2)).isInstanceOf(CallNotPermittedException.class);
    assertThatThrownBy(() -> adapter.fetchPage(0, 2)).isInstanceOf(CallNotPermittedException.class);
    server.verify();
  }
}
