package com.zora.zora.auth.cookie;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Arrays;

@Service 
public class CookieService implements ICookieService {
    
    private static final String PATH = "/";
    private static final String SAME_SITE = "Lax";

    private static class Holder {
        private static final CookieService INSTANCE = new CookieService();
    }

    private CookieService() {}

    public static CookieService getInstance() {
        return Holder.INSTANCE;
    }

    @Override 
    public void writeCookie(
        HttpServletResponse response,
        String name,
        String value,
        Duration maxAge,
        boolean httpOnly
    ) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
            .httpOnly(httpOnly)
            .secure(true)
            .path(PATH)
            .sameSite(SAME_SITE)
            .maxAge(maxAge)
            .build();

        response.addHeader("Set-Cookie", cookie.toString());
    }

    @Override 
    public String readCookie(
            HttpServletRequest request,
            String name
    ) {
        if (request.getCookies() == null) {
            return null;
        }

        return Arrays.stream(request.getCookies())
                .filter(cookie -> cookie.getName().equals(name))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    @Override 
    public void deleteCookie(
        HttpServletResponse response,
        String name,
        boolean httpOnly
    ) {
        ResponseCookie cookie = ResponseCookie.from(name, "")
            .httpOnly(httpOnly)
            .secure(true)
            .path(PATH)
            .sameSite(SAME_SITE)
            .maxAge(Duration.ZERO)
            .build();

        response.addHeader(
                "Set-Cookie",
                cookie.toString()
        );
    }
}
