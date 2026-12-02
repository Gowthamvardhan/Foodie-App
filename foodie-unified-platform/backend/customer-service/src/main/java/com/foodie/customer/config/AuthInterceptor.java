package com.foodie.customer.config;

import com.foodie.customer.model.User;
import com.foodie.customer.repo.Repos.UserRepo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokens;
    private final UserRepo users;

    public AuthInterceptor(TokenService tokens, UserRepo users) {
        this.tokens = tokens;
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if ("OPTIONS".equals(req.getMethod())) return true;
        String path = req.getRequestURI();
        boolean isPublic = path.startsWith("/api/auth/")
                || ("GET".equals(req.getMethod()) && path.startsWith("/api/restaurants"));
        String header = req.getHeader("Authorization");
        Long uid = (header != null && header.startsWith("Bearer ")) ? tokens.verify(header.substring(7)) : null;
        if (uid != null) {
            User u = users.findById(uid).orElse(null);
            if (u != null && "BLOCKED".equalsIgnoreCase(u.getStatus())) {
                if (isPublic) return true;
                res.setStatus(403);
                res.setContentType("application/json");
                res.getWriter().write("{\"message\":\"Your account has been blocked by the administrator. Please contact support.\"}");
                return false;
            }
            req.setAttribute("uid", uid);
        }
        if (isPublic || uid != null) return true;
        res.setStatus(401);
        res.setContentType("application/json");
        res.getWriter().write("{\"message\":\"Please log in to continue\"}");
        return false;
    }
}
