package com.zora.zora.auth.cookie;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;

public interface ICookieService {

    void writeCookie(
        HttpServletResponse response,
        String name,
        String value,
        Duration maxAge,
        boolean httpOnly
    );

    String readCookie(
        HttpServletRequest request,
        String name
    );

    void deleteCookie(
        HttpServletResponse response,
        String name,
        boolean httpOnly
    );
    
}
