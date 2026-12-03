package com.zora.zora.util;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;

/**
 * Extracts a client IP from the transport peer address.
 *
 * <p>{@code X-Forwarded-For} is deliberately ignored: it is attacker-controlled
 * unless a trusted reverse proxy strips and rewrites it. The address supplied by
 * the servlet container is the only value we can trust here.</p>
 */
public final class ClientIpResolver {

    public static final int MAX_IP_LENGTH = 45;

    private static final String IPV4 =
            "((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}"
                    + "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";

    private ClientIpResolver() {
    }

    public static String resolve(InetSocketAddress remoteAddress) {
        if (remoteAddress == null) {
            return null;
        }
        InetAddress address = remoteAddress.getAddress();
        if (address != null) {
            return normalize(address.getHostAddress());
        }
        return normalize(remoteAddress.getHostString());
    }

    static String normalize(String candidate) {
        if (candidate == null) {
            return null;
        }
        String value = candidate.trim();
        if (value.isEmpty()) {
            return null;
        }

        int zone = value.indexOf('%');
        if (zone >= 0) {
            value = value.substring(0, zone);
        }

        if (!isIpLiteral(value)) {
            return null;
        }
        return value.length() > MAX_IP_LENGTH
                ? value.substring(0, MAX_IP_LENGTH)
                : value;
    }

    private static boolean isIpLiteral(String value) {
        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9a-fA-F:.]+")) {
                return false;
            }
            try {
                return InetAddress.getByName(value) instanceof Inet6Address;
            } catch (UnknownHostException exception) {
                return false;
            }
        }
        return value.matches(IPV4);
    }
}
