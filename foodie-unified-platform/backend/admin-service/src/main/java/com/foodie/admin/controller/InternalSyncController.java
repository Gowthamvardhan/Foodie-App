package com.foodie.admin.controller;

import com.foodie.admin.model.PortalAccount;
import com.foodie.admin.model.RiderApplication;
import com.foodie.admin.model.Seller;
import com.foodie.admin.model.SellerApplication;
import com.foodie.admin.repository.PortalAccountRepository;
import com.foodie.admin.repository.RiderApplicationRepository;
import com.foodie.admin.repository.SellerApplicationRepository;
import com.foodie.admin.repository.SellerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/internal/sync")
public class InternalSyncController {

    private final PortalAccountRepository accounts;
    private final SellerRepository sellers;
    private final SellerApplicationRepository sellerApps;
    private final RiderApplicationRepository riderApps;
    private final PasswordEncoder encoder;
    private final String internalKey;

    public InternalSyncController(PortalAccountRepository accounts,
                                  SellerRepository sellers,
                                  SellerApplicationRepository sellerApps,
                                  RiderApplicationRepository riderApps,
                                  PasswordEncoder encoder,
                                  @Value("${foodie.integration.internal-key:foodie-internal-dev-key}") String internalKey) {
        this.accounts = accounts;
        this.sellers = sellers;
        this.sellerApps = sellerApps;
        this.riderApps = riderApps;
        this.encoder = encoder;
        this.internalKey = internalKey;
    }

    public record CustomerSyncReq(String email, String name, String phone, String profileId, String city) {}
    public record SellerSyncReq(String sellerId, String name, String ownerName, String email,
                                String phone, String cuisine, String address) {}
    public record SellerAppSyncReq(String email, String passwordHash, String restaurantName,
                                   String ownerName, String cuisine, String phone,
                                   String address, String city, String fssaiNumber) {}
    public record RiderAppSyncReq(String email, String passwordHash, String name, String phone,
                                  String vehicle, String vehicleNumber, String licenseNumber,
                                  String city, String riderId) {}

    private void checkKey(String key) {
        if (key == null || !key.equals(internalKey)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal key");
        }
    }

    @PostMapping("/customer")
    @Transactional
    public Map<String, Object> syncCustomer(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody CustomerSyncReq req) {
        checkKey(key);
        if (req.email() != null && !req.email().isBlank()) {
            String normalizedEmail = req.email().trim().toLowerCase();
            var existingOpt = accounts.findByEmailIgnoreCase(normalizedEmail);
            if (existingOpt.isEmpty() && req.profileId() != null && !req.profileId().isBlank()) {
                existingOpt = accounts.findByProfileId(req.profileId().trim());
            }
            if (existingOpt.isPresent()) {
                PortalAccount acc = existingOpt.get();
                if (req.name() != null && !req.name().isBlank()) {
                    acc.setDisplayName(req.name().trim());
                }
                if (req.phone() != null) {
                    acc.setPhone(req.phone().trim());
                }
                if (req.profileId() != null && !req.profileId().isBlank()) {
                    acc.setProfileId(req.profileId().trim());
                }
                accounts.save(acc);
            } else {
                accounts.save(new PortalAccount(
                        normalizedEmail,
                        encoder.encode("synced-customer"),
                        "CUSTOMER",
                        req.name() != null ? req.name().trim() : "Foodie Customer",
                        req.profileId() != null ? req.profileId().trim() : null,
                        req.phone() != null ? req.phone().trim() : ""));
            }
        }
        return Map.of("synced", true);
    }

    @PostMapping("/seller")
    @Transactional
    public Map<String, Object> syncSeller(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody SellerSyncReq req) {
        checkKey(key);
        if (req.sellerId() != null && !sellers.existsById(req.sellerId())) {
            Seller s = new Seller(
                    req.sellerId(), req.name(), req.ownerName(), "", "", req.cuisine(),
                    req.phone(), req.email(), req.address(), "Visakhapatnam", "", 4.5,
                    "ACTIVE", true, LocalDate.now().toString(), 0, 0.0, List.of());
            sellers.save(s);
        }
        return Map.of("synced", true);
    }

    @PostMapping("/seller-application")
    @Transactional
    public Map<String, Object> submitSellerApplication(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody SellerAppSyncReq req) {
        checkKey(key);
        String email = req.email().trim().toLowerCase();
        String hash = req.passwordHash() != null ? req.passwordHash() : encoder.encode("pending");
        SellerApplication app = sellerApps.findByEmailIgnoreCase(email).orElse(null);
        if (app != null) {
            app.resubmit(hash, req.restaurantName(), req.ownerName(), req.cuisine(),
                    req.phone(), req.address(), req.city() != null ? req.city() : "Visakhapatnam",
                    req.fssaiNumber() != null ? req.fssaiNumber() : "FSSAI-PENDING", null, null);
        } else {
            app = new SellerApplication(
                    UUID.randomUUID().toString(), email, hash,
                    req.restaurantName(), req.ownerName(), req.cuisine(),
                    req.phone(), req.address(), req.city() != null ? req.city() : "Visakhapatnam",
                    req.fssaiNumber() != null ? req.fssaiNumber() : "FSSAI-PENDING", null, null);
        }
        sellerApps.save(app);
        return Map.of("applicationId", app.getId(), "status", app.getStatus());
    }

    @PostMapping("/rider-application")
    @Transactional
    public Map<String, Object> submitRiderApplication(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody RiderAppSyncReq req) {
        checkKey(key);
        String email = req.email().trim().toLowerCase();
        String hash = req.passwordHash() != null ? req.passwordHash() : encoder.encode("pending");
        RiderApplication app = riderApps.findByEmailIgnoreCase(email).orElse(null);
        if (app != null) {
            app.resubmit(hash, req.name(), req.phone(), req.vehicle(),
                    req.vehicleNumber(), req.licenseNumber(),
                    req.city() != null ? req.city() : "Visakhapatnam", null, null);
        } else {
            app = new RiderApplication(
                    UUID.randomUUID().toString(), email, hash,
                    req.name(), req.phone(), req.vehicle(), req.vehicleNumber(),
                    req.licenseNumber(), req.city() != null ? req.city() : "Visakhapatnam",
                    null, null);
        }
        riderApps.save(app);
        return Map.of("applicationId", app.getId(), "status", app.getStatus());
    }
}
