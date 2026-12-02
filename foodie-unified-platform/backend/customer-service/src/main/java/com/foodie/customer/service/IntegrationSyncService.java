package com.foodie.customer.service;

import com.foodie.customer.model.OrderEntity;
import com.foodie.customer.model.OrderItem;
import com.foodie.customer.model.Restaurant;
import com.foodie.customer.model.User;
import com.foodie.customer.repo.Repos.UserRepo;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class IntegrationSyncService {
    private static final Logger log = LoggerFactory.getLogger(IntegrationSyncService.class);
    private static final Pattern PIN_PATTERN = Pattern.compile("\\b(\\d{6})\\b");

    private final UserRepo users;
    private final RestTemplate rest = new RestTemplate();

    @Value("${foodie.integration.seller-url:http://localhost:8082}")
    private String sellerUrl;

    @Value("${foodie.integration.rider-url:http://localhost:8083}")
    private String riderUrl;

    @Value("${foodie.integration.admin-url:http://localhost:8084}")
    private String adminUrl;

    @Value("${foodie.integration.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    @Value("${foodie.integration.order-source-key:foodie-sync-key-2026}")
    private String orderSourceKey;

    public void notifyCustomerRegistered(User user) {
        syncCustomerToAdmin(user);
    }

    public void notifyCustomerUpdated(User user) {
        syncCustomerToAdmin(user);
    }

    private void syncCustomerToAdmin(User user) {
        if (user == null || user.getEmail() == null) return;
        try {
            HttpHeaders headers = internalHeaders();
            Map<String, Object> payload = new HashMap<>();
            payload.put("email", user.getEmail());
            payload.put("name", user.getName() != null ? user.getName() : "Foodie Customer");
            payload.put("phone", user.getPhone() != null ? user.getPhone() : "");
            payload.put("profileId", "CUST-" + user.getId());
            payload.put("city", user.getLocationLabel() != null ? user.getLocationLabel() : "");
            rest.postForEntity(adminUrl + "/api/internal/sync/customer", new HttpEntity<>(payload, headers), String.class);
        } catch (Exception ex) {
            log.debug("Admin customer sync skipped: {}", ex.getMessage());
        }
    }

    public void notifyOrderPlaced(OrderEntity order, Restaurant restaurant) {
        User customer = users.findById(order.getUserId()).orElse(null);
        String customerName = customer != null && customer.getName() != null ? customer.getName() : "Foodie Customer";
        String customerPhone = customer != null && customer.getPhone() != null && !customer.getPhone().isBlank()
                ? customer.getPhone() : "+91 9876543210";

        // 1. Forward to Seller live order queue
        try {
            List<Map<String, Object>> lines = order.getItems().stream()
                    .map(i -> Map.<String, Object>of(
                            "name", i.getName(),
                            "quantity", i.getQty(),
                            "price", i.getPrice(),
                            "veg", i.isVeg()))
                    .toList();

            Map<String, Object> sellerPayload = new HashMap<>();
            sellerPayload.put("customerOrderId", order.getId());
            sellerPayload.put("sellerId", restaurant.getSellerId());
            sellerPayload.put("restaurantName", restaurant.getName());
            sellerPayload.put("customerName", customerName);
            sellerPayload.put("paymentMode", order.getPaymentMethod());
            sellerPayload.put("items", lines);

            rest.postForEntity(
                    sellerUrl + "/api/seller/internal/orders",
                    new HttpEntity<>(sellerPayload, internalHeaders()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Seller order sync skipped: {}", ex.getMessage());
        }

        // 2. Forward to Rider & Admin shared foodie_admin order feed
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Order-Source-Key", orderSourceKey);

            String firstItem = order.getItems().isEmpty() ? "Foodie Order" : order.getItems().get(0).getName();
            int totalQty = Math.max(1, order.getItems().stream().mapToInt(OrderItem::getQty).sum());

            Map<String, Object> riderPayload = new HashMap<>();
            riderPayload.put("orderId", "ORD-" + order.getId());
            riderPayload.put("customerName", customerName);
            riderPayload.put("customerPhone", customerPhone);
            riderPayload.put("customerAddress", order.getAddress());
            riderPayload.put("customerPinCode", extractPin(order.getAddress()));
            riderPayload.put("customerLatitude", order.getLat() != null ? order.getLat() : 17.6868);
            riderPayload.put("customerLongitude", order.getLon() != null ? order.getLon() : 83.2185);
            riderPayload.put("sellerId", "S" + restaurant.getId());
            riderPayload.put("sellerName", restaurant.getName());
            riderPayload.put("sellerAddress", restaurant.getArea() != null ? restaurant.getArea() : "Visakhapatnam");
            riderPayload.put("sellerLatitude", restaurant.getLat() != 0.0 ? restaurant.getLat() : 17.7231);
            riderPayload.put("sellerLongitude", restaurant.getLon() != 0.0 ? restaurant.getLon() : 83.3012);
            riderPayload.put("itemName", firstItem);
            riderPayload.put("quantity", totalQty);
            riderPayload.put("amount", Math.max(1.0, order.getTotal()));
            riderPayload.put("payment", order.getPaymentMethod() != null ? order.getPaymentMethod() : "COD");
            riderPayload.put("expectedDeliveryAt", Instant.now().plusSeconds(1800));

            rest.postForEntity(
                    riderUrl + "/api/order-source/orders",
                    new HttpEntity<>(riderPayload, headers),
                    String.class);
        } catch (Exception ex) {
            log.debug("Rider/Admin order sync skipped: {}", ex.getMessage());
        }
    }

    public void notifyOrderCancelled(OrderEntity order) {
        try {
            rest.postForEntity(
                    sellerUrl + "/api/seller/internal/orders/" + order.getId() + "/status",
                    new HttpEntity<>(Map.of("status", "CANCELLED"), internalHeaders()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Seller cancel sync skipped: {}", ex.getMessage());
        }
        try {
            rest.postForEntity(
                    riderUrl + "/api/internal/orders/ORD-" + order.getId() + "/status",
                    new HttpEntity<>(Map.of("status", "CANCELLED"), internalHeaders()),
                    String.class);
        } catch (Exception ex) {
            log.debug("Rider/Admin cancel sync skipped: {}", ex.getMessage());
        }
    }

    private HttpHeaders internalHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Internal-Key", internalKey);
        return headers;
    }

    private static String extractPin(String address) {
        if (address != null) {
            Matcher m = PIN_PATTERN.matcher(address);
            if (m.find()) return m.group(1);
        }
        return "530001";
    }
}
