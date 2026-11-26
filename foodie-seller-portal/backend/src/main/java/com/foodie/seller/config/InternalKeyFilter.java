package com.foodie.seller.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Spring Boot authentication filter replacing the former Node.js gateway:
 * - /api/health, /api/auth/**, /uploads/**, OPTIONS -> public
 * - /api/seller/internal/** -> requires X-Internal-Key (cross-portal sync)
 * - /api/seller/{sellerId}/** -> requires valid Bearer token matching {sellerId}
 * - /api/upload -> requires valid Bearer token
 */
@Component
public class InternalKeyFilter extends OncePerRequestFilter {

    private static final Pattern SELLER_PATH = Pattern.compile("^/api/seller/(\\d+)(/|$)");

    private final byte[] expectedInternalKey;
    private final SellerTokenService tokenService;

    public InternalKeyFilter(
            @Value("${foodie.internal-key:foodie-internal-dev-key}") String key,
            SellerTokenService tokenService) {
        this.expectedInternalKey = key.getBytes(StandardCharsets.UTF_8);
        this.tokenService = tokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        String uri = req.getRequestURI();

        if (!uri.startsWith("/api/")
                || uri.equals("/api/health")
                || uri.startsWith("/api/auth/")) {
            chain.doFilter(req, res);
            return;
        }

        if (uri.startsWith("/api/seller/internal/")) {
            String provided = req.getHeader("X-Internal-Key");
            boolean ok = provided != null
                    && MessageDigest.isEqual(expectedInternalKey, provided.getBytes(StandardCharsets.UTF_8));
            if (!ok) {
                writeJson(res, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized internal request");
                return;
            }
            chain.doFilter(req, res);
            return;
        }

        String authHeader = req.getHeader("Authorization");
        String token = (authHeader != null && authHeader.startsWith("Bearer "))
                ? authHeader.substring(7).trim()
                : null;
        SellerTokenService.TokenPayload payload = tokenService.verify(token);
        if (payload == null) {
            writeJson(res, HttpServletResponse.SC_UNAUTHORIZED, "Session expired. Please log in again.");
            return;
        }

        Matcher m = SELLER_PATH.matcher(uri);
        if (m.find()) {
            long pathSellerId = Long.parseLong(m.group(1));
            if (pathSellerId != payload.sellerId()) {
                writeJson(res, HttpServletResponse.SC_FORBIDDEN, "You can only access your own restaurant");
                return;
            }
        }

        req.setAttribute("sellerId", payload.sellerId());
        chain.doFilter(req, res);
    }

    private static void writeJson(HttpServletResponse res, int status, String msg) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"message\":\"" + msg + "\"}");
    }
}
