package com.nidaam.homesense.config;

import com.nidaam.homesense.ml.HmacSigningInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Duration;

/** Two signed REST clients: a fast one for page loads and a patient one for batch work. */
@Configuration
public class MlClientConfig {

    @Value("${homesense.ml.base-url}")
    private String baseUrl;

    @Value("${homesense.ml.secret}")
    private String secret;

    @Value("${homesense.ml.connect-timeout}")
    private Duration connectTimeout;

    @Bean
    public RestTemplate mlFastRestTemplate(RestTemplateBuilder builder, @Value("${homesense.ml.read-timeout}") Duration readTimeout) {
        return build(builder, readTimeout);
    }

    @Bean
    public RestTemplate mlBatchRestTemplate(RestTemplateBuilder builder, @Value("${homesense.ml.batch-read-timeout}") Duration readTimeout) {
        return build(builder, readTimeout);
    }

    private RestTemplate build(RestTemplateBuilder builder, Duration readTimeout) {
        // Plain HTTP/1.1: the default JDK client asks to upgrade to HTTP/2, which uvicorn does not offer.
        SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(connectTimeout);
        http.setReadTimeout(readTimeout);
        return builder.rootUri(baseUrl)
                .requestFactory(() -> http)
                .additionalInterceptors(new HmacSigningInterceptor(secret, Clock.systemUTC()))
                .build();
    }
}
