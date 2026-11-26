package com.foodie.admin.security;

import com.foodie.admin.model.PortalAccount;
import com.foodie.admin.model.Rider;
import com.foodie.admin.model.RiderPrivateDetails;
import com.foodie.admin.repository.PortalAccountRepository;
import com.foodie.admin.repository.RiderPrivateDetailsRepository;
import com.foodie.admin.repository.RiderRepository;
import com.foodie.admin.dto.RiderRegisterRequest;
import com.foodie.admin.util.ServicePinCodes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PortalAuthService {

    public record Identity(String profileId, String name, String email, String phone) {
    }

    private record Session(Identity identity, Instant expiresAt) {
    }

    private static final String RIDER_ROLE = "RIDER";
    private final PortalAccountRepository accounts;
    private final RiderRepository riders;
    private final RiderPrivateDetailsRepository privateDetails;
    private final PasswordEncoder encoder;
    private final RiderRegistrationFileValidator fileValidator;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final RestTemplate rest = new RestTemplate();

    @Autowired(required = false)
    private JdbcTemplate jdbc;

    @Value("${foodie.integration.admin-url:http://localhost:8084}")
    private String adminUrl;

    @Value("${foodie.integration.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    public PortalAuthService(PortalAccountRepository accounts, RiderRepository riders,
                            RiderPrivateDetailsRepository privateDetails,
                            RiderRegistrationFileValidator fileValidator,
                            PasswordEncoder encoder,
                            @Value("${foodie.auth.token-hours:12}") long lifetimeHours) {
        this.accounts = accounts;
        this.riders = riders;
        this.privateDetails = privateDetails;
        this.fileValidator = fileValidator;
        this.encoder = encoder;
        this.lifetime = Duration.ofHours(lifetimeHours);
    }

    @Transactional
    public synchronized Map<String, String> registerRider(RiderRegisterRequest request,
                                                           MultipartFile vehiclePhoto,
                                                           MultipartFile licenseDocument) {
        RiderRegistrationFileValidator.Upload vehicleUpload = fileValidator.validateVehiclePhoto(vehiclePhoto);
        RiderRegistrationFileValidator.Upload licenseUpload = fileValidator.validateLicenseDocument(licenseDocument);
        String normalizedEmail = normalizeEmail(request.email());
        ensureEmailAvailable(normalizedEmail);
        if (riders.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A rider profile already uses this email");
        }

        String profileId = "R" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String displayName = request.name().trim();
        String normalizedPhone = request.phone().trim();
        Rider rider = riders.save(new Rider(profileId, displayName, null, normalizedPhone, normalizedEmail,
                request.vehicle().trim(), request.vehicleNumber().trim().toUpperCase(Locale.ROOT),
                request.licenseNumber().trim().toUpperCase(Locale.ROOT), request.city().trim(),
                ServicePinCodes.normalizePair(request.servicePinCodes()), "PENDING", Rider.DEFAULT_RATING,
                0, 0.0, today()));
        privateDetails.save(new RiderPrivateDetails(profileId, request.bankName().trim(),
                request.accountHolderName().trim(), request.bankAccountNumber(),
                request.bankIfsc().trim().toUpperCase(Locale.ROOT), vehicleUpload.content(),
                vehicleUpload.contentType(), licenseUpload.content(), licenseUpload.contentType()));
        String hashed = encoder.encode(request.password());
        PortalAccount account = new PortalAccount(normalizedEmail, hashed,
                RIDER_ROLE, displayName, rider.getId(), normalizedPhone);
        account.setStatus("PENDING");
        accounts.save(account);

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Internal-Key", internalKey);
            Map<String, Object> appPayload = Map.of(
                    "email", normalizedEmail,
                    "passwordHash", hashed,
                    "name", displayName,
                    "phone", normalizedPhone,
                    "vehicle", request.vehicle().trim(),
                    "vehicleNumber", request.vehicleNumber().trim().toUpperCase(Locale.ROOT),
                    "licenseNumber", request.licenseNumber().trim().toUpperCase(Locale.ROOT),
                    "city", request.city().trim(),
                    "riderId", rider.getId());
            rest.postForEntity(
                    adminUrl + "/api/internal/sync/rider-application",
                    new HttpEntity<>(appPayload, headers),
                    String.class);
        } catch (Exception ignored) {
        }

        return Map.of(
                "status", "PENDING",
                "userId", rider.getId(),
                "message", "Application submitted! Your rider profile is awaiting Admin approval before you can log in.");
    }

    public Map<String, String> login(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        PortalAccount account = accounts.findByEmailIgnoreCase(normalizedEmail).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!RIDER_ROLE.equals(account.getRole()) || !encoder.matches(password, account.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        if ("PENDING".equalsIgnoreCase(account.getStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your rider application is pending Admin approval. Please wait until an admin approves it.");
        }
        Rider riderProfile = riders.findById(account.getProfileId()).orElse(null);
        if ("SUSPENDED".equalsIgnoreCase(account.getStatus())
                || (riderProfile != null && "SUSPENDED".equalsIgnoreCase(riderProfile.getStatus()))) {
            String reason = fetchSuspensionReason(account.getProfileId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your rider account is suspended by Admin. Reason: " + reason);
        }
        if ("REJECTED".equalsIgnoreCase(account.getStatus())) {
            String reason = fetchRejectionReason(normalizedEmail, account.getProfileId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your rider application was rejected by Admin. Reason: " + reason);
        }
        if (!"ACTIVE".equals(account.getStatus()) || !riders.existsById(account.getProfileId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rider account is not active");
        }
        return issue(account);
    }

    public Identity identity(String token) {
        if (token == null) return null;
        Session session = sessions.get(token);
        if (session == null) return null;
        if (session.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            return null;
        }
        PortalAccount account = accounts.findByEmailIgnoreCase(session.identity().email()).orElse(null);
        Rider activeRider = account == null ? null : riders.findById(account.getProfileId()).orElse(null);
        if (account == null || !RIDER_ROLE.equals(account.getRole())
                || !"ACTIVE".equals(account.getStatus()) || activeRider == null
                || "SUSPENDED".equalsIgnoreCase(activeRider.getStatus())) {
            sessions.remove(token);
            return null;
        }
        return session.identity();
    }

    public void logout(String token) {
        if (token != null) sessions.remove(token);
    }

    private Map<String, String> issue(PortalAccount account) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Identity identity = new Identity(account.getProfileId(), account.getDisplayName(),
                account.getEmail(), account.getPhone());
        sessions.put(token, new Session(identity, Instant.now().plus(lifetime)));
        return Map.of("token", token, "username", identity.name(), "role", RIDER_ROLE,
                "userId", identity.profileId(), "email", identity.email(),
                "phone", identity.phone() == null ? "" : identity.phone());
    }

    private void ensureEmailAvailable(String email) {
        if (accounts.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
    }

    private String fetchSuspensionReason(String riderId) {
        if (jdbc != null && riderId != null) {
            try {
                List<String> notes = jdbc.queryForList(
                        "SELECT status_note FROM riders WHERE id = ? AND status_note IS NOT NULL LIMIT 1",
                        String.class, riderId);
                if (!notes.isEmpty() && notes.get(0) != null && !notes.get(0).isBlank()) {
                    return notes.get(0);
                }
            } catch (Exception ignored) {}
        }
        return "Please contact Foodie support for details.";
    }

    private String fetchRejectionReason(String email, String riderId) {
        if (jdbc != null) {
            try {
                List<String> notes = jdbc.queryForList(
                        "SELECT review_note FROM rider_applications WHERE LOWER(email) = LOWER(?) AND review_note IS NOT NULL ORDER BY submitted_at DESC LIMIT 1",
                        String.class, email);
                if (!notes.isEmpty() && notes.get(0) != null && !notes.get(0).isBlank()) {
                    return notes.get(0);
                }
            } catch (Exception ignored) {}
            try {
                List<String> notes = jdbc.queryForList(
                        "SELECT status_note FROM riders WHERE id = ? AND status_note IS NOT NULL LIMIT 1",
                        String.class, riderId);
                if (!notes.isEmpty() && notes.get(0) != null && !notes.get(0).isBlank()) {
                    return notes.get(0);
                }
            } catch (Exception ignored) {}
        }
        return "Please contact Foodie support for details.";
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String today() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
    }
}
