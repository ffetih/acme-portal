package io.tech.siose.acme.portal;

import java.net.http.HttpClient;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

/**
 * HTTP/1.1 {@link RestClient} helpers for plain-HTTP local Ingress setups (such as k3d/Traefik),
 * where JDK {@link HttpClient}'s default {@code Upgrade: h2c} header on {@code POST} requests stalls.
 */
final class Http11RestClients {

    private Http11RestClients() {}

    static ClientHttpRequestFactory requestFactory() {
        HttpClient httpClient =
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        return new JdkClientHttpRequestFactory(httpClient);
    }

    static RestClient oauth2TokenRestClient() {
        return RestClient.builder()
                .requestFactory(requestFactory())
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build();
    }
}
