package com.eventflow.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class WebhookTransportTests {
    @Test
    void acceptsAnExplicitHttpsHostnameAndRejectsOtherDestinations() {
        assertEquals("hooks.example.com", WebhookTransport.validateDestination("https://hooks.example.com/path").getHost());
        for (String blocked : new String[]{"http://hooks.example.com", "https://127.0.0.1", "https://[::1]",
                "https://hooks.internal", "https://name@hooks.example.com", "https://hooks.example.com:8443/path"}) {
            assertThrows(IllegalArgumentException.class, () -> WebhookTransport.validateDestination(blocked), blocked);
        }
    }

    @Test
    void rejectsPrivateLinkLocalAndOtherNonPublicAddresses() throws Exception {
        for (String blocked : new String[]{"0.0.0.0", "127.0.0.1", "169.254.169.254", "192.168.1.1",
                "10.0.0.1", "172.16.3.2", "100.64.10.1", "224.0.0.1", "::1", "fd00::1", "fe80::1"}) {
            assertFalse(WebhookTransport.publicAddress(InetAddress.getByName(blocked)), blocked);
        }
        assertTrue(WebhookTransport.publicAddress(InetAddress.getByName("8.8.8.8")));
    }

    @Test
    void signatureCoversBothTimestampAndBody() {
        byte[] key = new byte[32];
        var payload = "message".getBytes(StandardCharsets.UTF_8);
        var signature = WebhookTransport.signature(key, "1000", payload);
        assertEquals(64, signature.length());
        assertEquals(signature, WebhookTransport.signature(key, "1000", payload));
        assertNotEquals(signature, WebhookTransport.signature(key, "1001", payload));
        assertNotEquals(signature, WebhookTransport.signature(key, "1000", new byte[0]));
    }
}
