package com.crs.security;

import com.crs.util.Db;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;     // BAGO

@Component
public class AuthInterceptor implements HandlerInterceptor {
        private static final Set<String> ADMIN_ONLY = Set.of(
            "GET /api/users/pending",
            "PUT /api/users/{id}/approve",
            "PUT /api/users/{id}/reject",
            "DELETE /api/users/{id}",
            "POST /api/rooms",
            "DELETE /api/rooms/{id}");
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
                String endpoint = request.getMethod() + " "
                + request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (ADMIN_ONLY.contains(endpoint) && !"admin".equals(claims.role())) {
            response.setStatus(403);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Admin only.\"}");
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