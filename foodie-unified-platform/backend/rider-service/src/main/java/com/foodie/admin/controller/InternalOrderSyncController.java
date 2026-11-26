package com.foodie.admin.controller;

import com.foodie.admin.model.FoodOrder;
import com.foodie.admin.repository.FoodOrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/internal/orders")
public class InternalOrderSyncController {

    private final FoodOrderRepository orders;
    private final String internalKey;

    public InternalOrderSyncController(FoodOrderRepository orders,
                                       @Value("${foodie.integration.internal-key:foodie-internal-dev-key}") String internalKey) {
        this.orders = orders;
        this.internalKey = internalKey;
    }

    public record StatusUpdateReq(String status, String pickupOtp) {}

    @PostMapping("/{orderId}/status")
    @Transactional
    public Map<String, Object> syncOrderStatus(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @PathVariable String orderId,
            @RequestBody StatusUpdateReq req) {
        if (key == null || !key.equals(internalKey)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal key");
        }
        FoodOrder order = orders.findById(orderId).orElse(null);
        if (order != null) {
            if (req.pickupOtp() != null && !req.pickupOtp().isBlank()) {
                order.setPickupOtp(req.pickupOtp().trim());
            }
            if (req.status() != null && !req.status().isBlank()) {
                order.setStatus(req.status().trim().toUpperCase());
            }
            orders.save(order);
        }
        return Map.of("synced", order != null);
    }
}
