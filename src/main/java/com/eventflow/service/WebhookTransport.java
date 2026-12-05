package com.eventflow.service;

import com.eventflow.domain.Message;
import com.eventflow.domain.MessageDelivery.DeliveryAttempt;
import com.eventflow.dto.response.MessageResponse;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class WebhookTransport {
    private final URI endpoint;
    private final byte[] signingKey;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final CloseableHttpClient client;

    public WebhookTransport(@Value("${eventflow.webhook.url:}") String endpoint,
            @Value("${eventflow.webhook.secret:}") String encodedSecret, ObjectMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
        this.endpoint = endpoint.isBlank() ? null : validateDestination(endpoint);
        this.signingKey = encodedSecret.isBlank() ? new byte[0] : Base64.getDecoder().decode(encodedSecret);
        if (this.endpoint != null && signingKey.length < 32) {
            throw new IllegalArgumentException("Configure at least 32 random bytes for the webhook secret");
        }
        if (this.endpoint == null) {
            client = null;
            return;
        }

        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new PublicDestinationResolver(this.endpoint.getHost()))
                .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(Timeout.ofSeconds(3))
                        .setSocketTimeout(Timeout.ofSeconds(5)).build())
                .build();
        client = HttpClients.custom().setConnectionManager(connections)
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
                .setConnectionReuseStrategy((request, response, context) -> false)
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(5))
                        .setConnectionRequestTimeout(Timeout.ofSeconds(2)).build())
                .build();
    }

    void send(DeliveryAttempt attempt, Message message) {
        if (endpoint == null) {
            throw new TransportFailure("Webhook destination is not configured", true);
        }
        byte[] body = mapper.writeValueAsBytes(MessageResponse.from(message));
        String time = Long.toString(clock.instant().getEpochSecond());
        var request = new HttpPost(endpoint);
        request.setEntity(new ByteArrayEntity(body, ContentType.APPLICATION_JSON));
        request.setHeader("X-EventFlow-Delivery", attempt.deliveryId());
        request.setHeader("X-EventFlow-Timestamp", time);
        request.setHeader("X-EventFlow-Signature", "sha256=" + signature(signingKey, time, body));

        try (var response = client.executeOpen(null, request, null)) {
            int status = response.getCode();
            if (status < 200 || status >= 300) {
                boolean temporary = status == 408 || status == 429 || status >= 500;
                throw new TransportFailure("Webhook response " + status, !temporary);
            }
        } catch (DestinationRejected exception) {
            throw new TransportFailure("Webhook resolution did not match the public destination policy", true);
        } catch (IOException exception) {
            throw new TransportFailure("Webhook transport " + exception.getClass().getSimpleName(), false);
        }
    }

    @PreDestroy
    void close() throws IOException {
        if (client != null) {
            client.close();
        }
    }

    static URI validateDestination(String configured) {
        URI destination = URI.create(configured);
        String host = destination.getHost();
        if (!"https".equalsIgnoreCase(destination.getScheme()) || host == null
                || !host.matches("(?i)[a-z0-9.-]+\\.[a-z][a-z0-9-]*")
                || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")
                || destination.getUserInfo() != null || destination.getFragment() != null
                || (destination.getPort() != -1 && destination.getPort() != 443)) {
            throw new IllegalArgumentException("Webhook destination must be an operator-configured public HTTPS hostname");
        }
        return destination;
    }

    static String signature(byte[] key, String timestamp, byte[] body) {
        try {
            Mac signer = Mac.getInstance("HmacSHA256");
            signer.init(new SecretKeySpec(key, "HmacSHA256"));
            signer.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(signer.doFinal(body));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }

    static boolean publicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] ip = address.getAddress();
        int first = Byte.toUnsignedInt(ip[0]);
        int second = Byte.toUnsignedInt(ip[1]);
        int third = Byte.toUnsignedInt(ip[2]);
        if (ip.length == 4) {
            return first != 0 && first < 224
                    && !(first == 100 && second >= 64 && second <= 127)
                    && !(first == 192 && second == 0)
                    && !(first == 198 && (second == 18 || second == 19 || (second == 51 && third == 100)))
                    && !(first == 203 && second == 0 && third == 113);
        }
        return (first & 0xe0) == 0x20 && !(first == 0x20 && (second == 1 || second == 2))
                && !(first == 0x3f && (second & 0xf0) == 0xf0);
    }

    private static final class PublicDestinationResolver extends SystemDefaultDnsResolver {
        private final String allowed;

        private PublicDestinationResolver(String allowed) {
            this.allowed = allowed;
        }

        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            if (!allowed.equalsIgnoreCase(host)) {
                throw new DestinationRejected();
            }
            InetAddress[] addresses = super.resolve(host);
            for (InetAddress address : addresses) {
                if (!publicAddress(address)) {
                    throw new DestinationRejected();
                }
            }
            return addresses;
        }

        @Override
        public String resolveCanonicalHostname(String host) throws UnknownHostException {
            if (!allowed.equalsIgnoreCase(host)) {
                throw new DestinationRejected();
            }
            return host;
        }
    }

    private static final class DestinationRejected extends UnknownHostException {}
}
