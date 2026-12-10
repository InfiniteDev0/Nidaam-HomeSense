package com.nidaam.homesense.ml;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class HmacSigningInterceptorTest {

    @Test
    void producesTheSameSignatureAsThePythonService() {
        // The same vector is asserted in ml-service/tests/test_api_security.py.
        HmacSigningInterceptor interceptor = new HmacSigningInterceptor("shared-secret", Clock.systemUTC());
        String signature = interceptor.sign("1700000000", "POST", "/predict-churn", "{\"customer_ids\":[1,2]}".getBytes(StandardCharsets.UTF_8));
        assertThat(signature).isEqualTo("7cff3e405a41e8dc385f2864c87c626f47504da424a28cf0ce2faad7daa562bb");
    }

    @Test
    void anyChangeToTheRequestChangesTheSignature() {
        HmacSigningInterceptor interceptor = new HmacSigningInterceptor("shared-secret", Clock.systemUTC());
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        String original = interceptor.sign("1700000000", "POST", "/a", body);
        assertThat(interceptor.sign("1700000001", "POST", "/a", body)).isNotEqualTo(original);
        assertThat(interceptor.sign("1700000000", "GET", "/a", body)).isNotEqualTo(original);
        assertThat(interceptor.sign("1700000000", "POST", "/b", body)).isNotEqualTo(original);
        assertThat(interceptor.sign("1700000000", "POST", "/a", "[]".getBytes(StandardCharsets.UTF_8))).isNotEqualTo(original);
    }
}
