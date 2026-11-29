package com.jaypay.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.java11.instrument.binder.jdk.MicrometerHttpClient;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.time.Duration;

@Component
public class CommonHttpClient {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final HttpClient httpClient;
    private final Duration requestTimeout;

    public CommonHttpClient(MeterRegistry meterRegistry, ObservationRegistry observationRegistry,
                            @Value("${jaypay.http.connect-timeout}") Duration connectTimeout,
                            @Value("${jaypay.http.request-timeout}") Duration requestTimeout) {
        this.requestTimeout = requestTimeout;
        httpClient = MicrometerHttpClient.instrumentationBuilder(HttpClient.newBuilder().connectTimeout(connectTimeout).build(), meterRegistry)
                .observationRegistry(observationRegistry)
                .build();
    }

    public <T> HttpReply<T> get(String url, Class<T> responseType) {
        return send(request(url).GET(), JSON.constructType(responseType));
    }

    public <T> HttpReply<T> get(String url, TypeReference<T> responseType) {
        return send(request(url).GET(), JSON.constructType(responseType));
    }

    public <T> HttpReply<T> post(String url, Object body, Class<T> responseType) {
        return send(jsonRequest(url, "POST", body), JSON.constructType(responseType));
    }

    public <T> HttpReply<T> post(String url, Object body, TypeReference<T> responseType) {
        return send(jsonRequest(url, "POST", body), JSON.constructType(responseType));
    }

    public <T> HttpReply<T> postForm(String url, Map<String, String> form, Class<T> responseType) {
        String body = form.entrySet().stream()
                .map(field -> URLEncoder.encode(field.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return send(request(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)), JSON.constructType(responseType));
    }

    public HttpReply<String> getWithBearer(String url, String bearerToken) {
        return sendWithBearer(request(url).GET(), bearerToken);
    }

    public HttpReply<String> postWithBearer(String url, String bearerToken, Object body) {
        return sendWithBearer(jsonRequest(url, "POST", body), bearerToken);
    }

    public HttpReply<String> putWithBearer(String url, String bearerToken, Object body) {
        return sendWithBearer(jsonRequest(url, "PUT", body), bearerToken);
    }

    private HttpReply<String> sendWithBearer(HttpRequest.Builder request, String bearerToken) {
        try {
            HttpResponse<String> response = httpClient.send(
                    request.header("Authorization", "Bearer " + bearerToken).build(), HttpResponse.BodyHandlers.ofString());
            return new HttpReply<>(response.statusCode(), response.body());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(requestTimeout);
    }

    private HttpRequest.Builder jsonRequest(String url, String method, Object body) {
        try {
            return request(url)
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private <T> HttpReply<T> send(HttpRequest.Builder request, JavaType responseType) {
        try {
            HttpResponse<String> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            boolean readable = response.statusCode() / 100 == 2 && !response.body().isBlank();
            return new HttpReply<>(response.statusCode(), readable ? JSON.readValue(response.body(), responseType) : null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
