package com.jack.fraudscreening.config;

import com.jack.fraudscreening.client.FakeFraudProvider;
import com.jack.fraudscreening.client.FraudScreeningClient;
import com.jack.fraudscreening.client.PaymentServiceClient;
import com.jack.fraudscreening.client.ScreeningResponseParser;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class FraudClientConfig {

    @Bean
    public FraudScreeningClient fraudScreeningClient(FraudProviderProperties fraud, FakeFraudProviderProperties fake,
                                                     ScreeningResponseParser parser, JsonMapper jsonMapper) {
        RestClient.Builder builder = restClient(fraud.baseUrl(), fraud.connectTimeout(), fraud.readTimeout());
        if (StringUtils.hasText(fraud.apiKey())) {
            builder.defaultHeader("X-Api-Key", fraud.apiKey());
        }
        if (fake.enabled()) {
            // Local runs: the fake answers instead of the vendor at fraud.base-url.
            builder.requestInterceptor(new FakeFraudProvider(fake.failureRate(), fake.delayRate(),
                    fraud.readTimeout(), jsonMapper));
        }
        return new FraudScreeningClient(builder.build(), parser, jsonMapper);
    }

    @Bean
    public PaymentServiceClient paymentServiceClient(PaymentServiceProperties paymentService, JsonMapper jsonMapper) {
        RestClient.Builder builder = restClient(paymentService.baseUrl(), paymentService.connectTimeout(),
                paymentService.readTimeout());
        return new PaymentServiceClient(builder.build(), jsonMapper);
    }

    /**
     * Both timeouts are explicit. Without a read timeout one slow call would hold up
     * every event waiting behind it in the inbox.
     */
    private static RestClient.Builder restClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory).baseUrl(baseUrl);
    }
}
