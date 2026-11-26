package com.foodie.seller.controller;

import com.foodie.seller.config.SellerTokenService;
import com.foodie.seller.dto.Dtos.*;
import com.foodie.seller.exception.ApiException;
import com.foodie.seller.service.SellerPanelService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

/**
 * Pure Spring Boot replacement for the former Node.js seller gateway.
 * Preserves every exact endpoint and response shape used by the Seller React UI and Unified Login.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SellerAuthAndUploadController {

    private static final Map<String, String> IMAGE_EXT = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private static final Map<String, String> CERT_EXT = Map.of(
            "application/pdf", ".pdf",
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final SellerPanelService service;
    private final SellerTokenService tokens;

    @Value("${foodie.upload.dir:uploads}")
    private String uploadDir;

    @Value("${foodie.public-url:http://localhost:8082}")
    private String publicUrl;

    public record AuthSessionResponse(String token, Long sellerId, String restaurantName,
                                      String storeId, boolean online) {}

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("gateway", "up", "core", "up");
    }

    @PostMapping("/auth/login")
    public AuthSessionResponse login(@Valid @RequestBody LoginRequest req) {
        SessionResponse s = service.login(req);
        return issue(s);
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestBody RegisterRequest req) {
        SessionResponse s = service.register(req);
        return Map.of(
                "status", "PENDING",
                "sellerId", s.sellerId(),
                "restaurantName", s.restaurantName(),
                "message", "Application submitted! Your restaurant is awaiting Admin approval before you can log in.");
    }

    @PostMapping("/auth/forgot-password/request")
    public ForgotPasswordResponse requestPasswordOtp(@Valid @RequestBody ForgotPasswordRequest req) {
        return service.requestPasswordOtp(req);
    }

    @PostMapping("/auth/forgot-password/verify")
    public Map<String, String> verifyPasswordOtp(@Valid @RequestBody VerifyOtpRequest req) {
        service.verifyPasswordOtp(req);
        return Map.of("message", "OTP verified successfully");
    }

    @PostMapping("/auth/forgot-password/reset")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        service.resetPassword(req);
        return Map.of("message", "Password reset successfully");
    }

    @PostMapping("/auth/logout")
    public Map<String, String> logout(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
            tokens.revoke(h.substring(7).trim());
        }
        return Map.of("message", "Logged out");
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> uploadDishImage(@RequestPart("image") MultipartFile file) {
        return saveFile(file, IMAGE_EXT, "Attach a valid JPEG, PNG, or WEBP image");
    }

    @PostMapping(value = "/auth/upload-certificate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> uploadCertificate(@RequestPart("certificate") MultipartFile file) {
        return saveFile(file, CERT_EXT, "Attach a valid PDF, JPEG, PNG, or WEBP certificate");
    }

    private AuthSessionResponse issue(SessionResponse s) {
        String token = tokens.create(s.sellerId());
        return new AuthSessionResponse(token, s.sellerId(), s.restaurantName(), s.storeId(), s.online());
    }

    private Map<String, String> saveFile(MultipartFile file, Map<String, String> allowed, String errorMsg) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, errorMsg);
        }
        String ext = allowed.get(file.getContentType());
        if (ext == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, errorMsg);
        }
        try {
            Path dir = Path.of(uploadDir).toAbsolutePath();
            Files.createDirectories(dir);
            String filename = UUID.randomUUID() + ext;
            file.transferTo(dir.resolve(filename));
            String base = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
            return Map.of("url", base + "/uploads/" + filename);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save uploaded file");
        }
    }
}
