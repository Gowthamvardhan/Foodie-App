package com.foodie.seller.controller;

import com.foodie.seller.entity.OrderEntity;
import com.foodie.seller.entity.OrderLine;
import com.foodie.seller.entity.OrderStatus;
import com.foodie.seller.entity.Seller;
import com.foodie.seller.repository.OrderRepository;
import com.foodie.seller.repository.SellerRepository;
import com.foodie.seller.service.SellerPanelService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/seller/internal")
@RequiredArgsConstructor
public class InternalOrderSyncController {

    private final SellerPanelService service;
    private final SellerRepository sellers;
    private final OrderRepository orders;

    public record IncomingLine(String name, int quantity, BigDecimal price, boolean veg) {}
    public record IncomingOrderReq(Long customerOrderId, Long sellerId, String restaurantName,
                                   String customerName, String paymentMode, List<IncomingLine> items) {}
    public record SyncStatusReq(String status) {}
    public record ApprovalCallbackReq(String email, String status, String note) {}

    @PostMapping("/approval")
    public Map<String, Object> handleAdminApproval(@RequestBody ApprovalCallbackReq req) {
        service.applyAdminApproval(req.email(), req.status(), req.note());
        return Map.of("updated", true);
    }

    @PostMapping("/orders")
    public ResponseEntity<?> ingestCustomerOrder(@RequestBody IncomingOrderReq req) {
        Long targetSellerId = null;
        if (req.sellerId() != null && sellers.existsById(req.sellerId())) {
            targetSellerId = req.sellerId();
        } else if (req.restaurantName() != null && !req.restaurantName().isBlank()) {
            String wanted = req.restaurantName().trim();
            targetSellerId = sellers.findAll().stream()
                    .filter(s -> s.getRestaurantName() != null && wanted.equalsIgnoreCase(s.getRestaurantName().trim()))
                    .map(Seller::getId)
                    .findFirst()
                    .orElse(null);
        }

        // Strict routing: never send an order to a different seller's account
        if (targetSellerId == null) {
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(Map.of("routed", false, "message", "No matching seller account owns this restaurant"));
        }

        List<OrderLine> lines = req.items().stream()
                .map(i -> new OrderLine(
                        i.name(),
                        Math.max(1, i.quantity()),
                        i.price() != null ? i.price() : BigDecimal.ZERO))
                .toList();

        OrderEntity saved = service.placeOrder(
                targetSellerId,
                req.customerName() != null ? req.customerName() : "Foodie Customer",
                req.paymentMode() != null ? req.paymentMode() : "COD",
                lines,
                OrderStatus.PENDING,
                false,
                LocalDateTime.now());

        if (req.customerOrderId() != null) {
            saved.setOrderNumber("CUST-" + req.customerOrderId());
            saved = orders.save(saved);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/orders/{customerOrderId}/status")
    public Map<String, Object> syncExternalStatus(@PathVariable Long customerOrderId, @RequestBody SyncStatusReq req) {
        String key = "CUST-" + customerOrderId;
        OrderEntity match = orders.findAll().stream()
                .filter(o -> key.equals(o.getOrderNumber()))
                .findFirst()
                .orElse(null);
        if (match != null && req.status() != null) {
            try {
                match.setStatus(OrderStatus.valueOf(req.status().trim().toUpperCase()));
                orders.save(match);
            } catch (IllegalArgumentException ignored) {}
        }
        return Map.of("synced", match != null);
    }
}
