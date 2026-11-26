package com.foodie.seller.service;

import com.foodie.seller.entity.MenuItem;
import com.foodie.seller.entity.OrderEntity;
import com.foodie.seller.entity.Seller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class IntegrationSyncService {
    private static final Logger log = LoggerFactory.getLogger(IntegrationSyncService.class);
    private final RestTemplate rest = new RestTemplate();

    @Value("${foodie.integration.customer-url:http://localhost:8081}")
    private String customerUrl;

    @Value("${foodie.integration.rider-url:http://localhost:8083}")
    private String riderUrl;

    @Value("${foodie.integration.admin-url:http://localhost:8084}")
    private String adminUrl;

    @Value("${foodie.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    private HttpHeaders headers() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Internal-Key", internalKey);
        return h;
    }

    public void notifyOrderStatus(OrderEntity order) {
        String num = order.getOrderNumber();
        if (num == null || !num.startsWith("CUST-")) return;
        String customerOrderId = num.substring("CUST-".length());

        String customerStatus = switch (order.getStatus()) {
            case ACCEPTED -> "CONFIRMED";
            case PREPARING, READY_FOR_PICKUP -> "PREPARING";
            case DELIVERED -> "DELIVERED";
            case CANCELLED, REJECTED -> "CANCELLED";
            default -> null;
        };
        if (customerStatus != null) {
            try {
                rest.postForEntity(
                        customerUrl + "/api/internal/orders/" + customerOrderId + "/status",
                        new HttpEntity<>(Map.of("status", customerStatus), headers()),
                        String.class);
            } catch (Exception ex) {
                log.debug("Customer status sync skipped: {}", ex.getMessage());
            }
        }

        String riderStatus = switch (order.getStatus()) {
            case ACCEPTED, PREPARING -> "PREPARING";
            case READY_FOR_PICKUP -> "READY";
            case DELIVERED -> "DELIVERED";
            case CANCELLED, REJECTED -> "CANCELLED";
            default -> null;
        };
        if (riderStatus != null) {
            try {
                Map<String, Object> riderBody = new HashMap<>();
                riderBody.put("status", riderStatus);
                if (order.getPickupCode() != null && !order.getPickupCode().isBlank()) {
                    riderBody.put("pickupOtp", order.getPickupCode());
                }
                rest.postForEntity(
                        riderUrl + "/api/internal/orders/ORD-" + customerOrderId + "/status",
                        new HttpEntity<>(riderBody, headers()),
                        String.class);
            } catch (Exception ex) {
                log.debug("Rider/Admin status sync skipped: {}", ex.getMessage());
            }
        }
    }

    public void notifyStoreOnline(Long sellerId, boolean online) {
        try {
            rest.postForEntity(
                    customerUrl + "/api/internal/restaurants/" + sellerId + "/online",
                    new HttpEntity<>(Map.of("open", online), headers()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Customer store-online sync skipped: {}", ex.getMessage());
        }
    }

    public void submitSellerApplicationToAdmin(Seller seller) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("email", seller.getEmail());
            payload.put("passwordHash", seller.getPasswordHash());
            payload.put("restaurantName", seller.getRestaurantName());
            payload.put("ownerName", seller.getOwnerName() != null ? seller.getOwnerName() : "");
            payload.put("cuisine", seller.getCuisine() != null && !seller.getCuisine().isBlank() ? seller.getCuisine() : "Multi-Cuisine");
            payload.put("phone", seller.getPhone() != null ? seller.getPhone() : "");
            payload.put("address", seller.getAddress() != null && !seller.getAddress().isBlank() ? seller.getAddress() : "Visakhapatnam");
            payload.put("city", "Visakhapatnam");
            payload.put("fssaiNumber", "FSSAI-" + (100000 + seller.getId()));
            rest.postForEntity(
                    adminUrl + "/api/internal/sync/seller-application",
                    new HttpEntity<>(payload, headers()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Admin seller application sync skipped: {}", ex.getMessage());
        }
    }

    public void notifySellerToCustomer(Seller seller) {
        try {
            Map<String, Object> custPayload = new HashMap<>();
            custPayload.put("sellerId", seller.getId());
            custPayload.put("name", seller.getRestaurantName());
            custPayload.put("cuisines", seller.getCuisine() != null ? seller.getCuisine() : "Multi-Cuisine");
            custPayload.put("area", seller.getAddress() != null ? seller.getAddress() : "Visakhapatnam");
            custPayload.put("open", seller.isOnline());
            rest.postForEntity(
                    customerUrl + "/api/internal/restaurants/sync",
                    new HttpEntity<>(custPayload, headers()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Customer restaurant sync skipped: {}", ex.getMessage());
        }
    }

    public void notifySellerRegistered(Seller seller) {
        if ("APPROVED".equalsIgnoreCase(seller.getApprovalStatus()) || seller.getApprovalStatus() == null) {
            notifySellerToCustomer(seller);
        }
    }

    public void notifyMenuSynced(Long sellerId, List<MenuItem> items) {
        try {
            List<Map<String, Object>> dtoList = items.stream()
                    .map(i -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("name", i.getName());
                        m.put("description", i.getDescription() != null ? i.getDescription() : "");
                        m.put("price", i.getPrice() != null ? i.getPrice().intValue() : 100);
                        m.put("veg", i.isVeg());
                        m.put("category", i.getCategory() != null ? i.getCategory() : "Specials");
                        m.put("available", i.isInStock());
                        m.put("imageUrl", i.getImageUrl());
                        return m;
                    })
                    .toList();
            Map<String, Object> payload = Map.of("sellerId", sellerId, "items", dtoList);
            rest.postForEntity(
                    customerUrl + "/api/internal/restaurants/sync-menu",
                    new HttpEntity<>(payload, headers()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Customer menu sync skipped: {}", ex.getMessage());
        }
    }
}
