package com.zora.zora.util;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ClientIpResolverTests {

    @Test
    void returnsNullWhenThereIsNoPeerAddress() {
        assertNull(ClientIpResolver.resolve(null));
    }

    @Test
    void returnsNullForBlankAndNonIpValues() {
        assertNull(ClientIpResolver.normalize(null));
        assertNull(ClientIpResolver.normalize(""));
        assertNull(ClientIpResolver.normalize("   "));
        assertNull(ClientIpResolver.normalize("not-an-ip"));
        assertNull(ClientIpResolver.normalize("999.999.999.999"));
        assertNull(ClientIpResolver.normalize("203.0.113.7, 10.0.0.1"));
    }

    @Test
    void keepsIpv4AndCompressedIpv6Literals() {
        assertEquals("203.0.113.7", ClientIpResolver.normalize("203.0.113.7"));
        assertEquals("2001:db8::1", ClientIpResolver.normalize("2001:db8::1"));
    }

    @Test
    void stripsAnIpv6ZoneId() {
        assertEquals("fe80::1", ClientIpResolver.normalize("fe80::1%eth0"));
    }

    @Test
    void readsTheTransportPeer() throws Exception {
        InetSocketAddress address = new InetSocketAddress(
                InetAddress.getByName("198.51.100.9"),
                443
        );
        assertEquals("198.51.100.9", ClientIpResolver.resolve(address));
    }
}
