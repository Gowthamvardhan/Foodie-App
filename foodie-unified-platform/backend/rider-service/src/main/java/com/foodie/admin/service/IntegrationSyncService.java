package com.foodie.admin.service;

import com.foodie.admin.model.FoodOrder;
import com.foodie.admin.model.Rider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
public class IntegrationSyncService {
    private static final Logger log = LoggerFactory.getLogger(IntegrationSyncService.class);
    private final RestTemplate rest = new RestTemplate();

    @Value("${foodie.integration.customer-url:http://localhost:8081}")
    private String customerUrl;

    @Value("${foodie.integration.seller-url:http://localhost:8082}")
    private String sellerUrl;

    @Value("${foodie.integration.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    public void notifyCustomerAndSeller(FoodOrder order, Rider rider, String customerStatus) {
        if (order == null || order.getId() == null || !order.getId().startsWith("ORD-")) return;
        String customerOrderId = order.getId().substring("ORD-".length());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Internal-Key", internalKey);

        try {
            Map<String, Object> payload = new HashMap<>();
            if (customerStatus != null) payload.put("status", customerStatus);
            if (order.getDeliveryOtp() != null && !order.getDeliveryOtp().isBlank()) {
                payload.put("deliveryOtp", order.getDeliveryOtp());
            }
            if (rider != null) {
                payload.put("riderName", rider.getName());
                payload.put("riderPhone", rider.getPhone());
                payload.put("riderVehicle", rider.getVehicle() + " (" + rider.getVehicleNumber() + ")");
            }
            rest.postForEntity(
                    customerUrl + "/api/internal/orders/" + customerOrderId + "/status",
                    new HttpEntity<>(payload, headers),
                    String.class);
        } catch (Exception ex) {
            log.debug("Customer rider-update sync skipped: {}", ex.getMessage());
        }

        if ("DELIVERED".equals(customerStatus)) {
            try {
                rest.postForEntity(
                        sellerUrl + "/api/seller/internal/orders/" + customerOrderId + "/status",
                        new HttpEntity<>(Map.of("status", "DELIVERED"), headers),
                        String.class);
            } catch (Exception ex) {
                log.debug("Seller delivered sync skipped: {}", ex.getMessage());
            }
        }
    }
}
