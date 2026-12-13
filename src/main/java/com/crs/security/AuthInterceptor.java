package com.crs.security;

import com.crs.util.Db;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokens;
    private final Db db;
    // userId -> until when we trust that the account is still active
    private final Map<Long, Long> checkedAccounts = new ConcurrentHashMap<>();

    public AuthInterceptor(TokenService tokens, Db db) {
        this.tokens = tokens;
        this.db = db;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if ("OPTIONS".equals(request.getMethod())) return true;

        String header = request.getHeader("Authorization");
        TokenService.Claims claims = header != null && header.startsWith("Bearer ")
                ? tokens.verify(header.substring(7)) : null;

        if (claims == null || !accountStillActive(claims.userId())) {
            response.setStatus(401);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Please sign in again.\"}");
            return false;
        }

        request.setAttribute("userId", claims.userId());
        request.setAttribute("role", claims.role());
        return true;
    }

    private boolean accountStillActive(long userId) {
        long now = System.currentTimeMillis();
        Long until = checkedAccounts.get(userId);
        if (until != null && now < until) return true;

        if (db.rows("SELECT id FROM users WHERE id = ? AND account_status = 'active'", userId).isEmpty()) {
            checkedAccounts.remove(userId);
            return false;
        }
        checkedAccounts.put(userId, now + 60_000L);
        return true;
    }
}