package com.foodie.customer.web;

import com.foodie.customer.model.MenuItem;
import com.foodie.customer.model.OrderEntity;
import com.foodie.customer.model.OrderStatus;
import com.foodie.customer.model.Restaurant;
import com.foodie.customer.model.Rider;
import com.foodie.customer.model.Address;
import com.foodie.customer.repo.Repos.AddressRepo;
import com.foodie.customer.repo.Repos.MenuItemRepo;
import com.foodie.customer.repo.Repos.OrderRepo;
import com.foodie.customer.repo.Repos.RestaurantRepo;
import com.foodie.customer.repo.Repos.RiderRepo;
import com.foodie.customer.repo.Repos.UserRepo;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import com.foodie.customer.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/internal")
@RequiredArgsConstructor
public class InternalOrderSyncController {

    private final OrderRepo orders;
    private final RiderRepo riders;
    private final RestaurantRepo restaurants;
    private final MenuItemRepo menuItems;
    private final UserRepo users;
    private final AddressRepo addresses;
    private final NotificationService notifications;

    @Value("${foodie.integration.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    public record SyncStatusReq(String status, String riderName, String riderPhone, String riderVehicle, String deliveryOtp) {}
    public record RestaurantOnlineReq(Boolean open) {}
    public record RestaurantSyncReq(Long sellerId, String name, String cuisines, String area, Boolean open) {}
    public record MenuItemSyncDto(String name, String description, int price, boolean veg,
                                  String category, boolean available, String imageUrl) {}
    public record MenuSyncReq(Long sellerId, List<MenuItemSyncDto> items) {}
    public record CustomerStatusSyncReq(String profileId, String email, String status) {}

    private void checkKey(String key) {
        if (key == null || !key.equals(internalKey)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal key");
        }
    }

    @PostMapping("/orders/{id}/status")
    @Transactional
    public Map<String, Object> syncStatus(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @PathVariable Long id,
            @RequestBody SyncStatusReq req) {
        checkKey(key);
        OrderEntity order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        if (req.riderName() != null && !req.riderName().isBlank()) {
            Rider rider = riders.findAll().stream()
                    .filter(r -> req.riderName().equalsIgnoreCase(r.getName()))
                    .findFirst()
                    .orElseGet(() -> {
                        Rider r = new Rider();
                        r.setName(req.riderName());
                        r.setPhone(req.riderPhone() != null ? req.riderPhone() : "+91 9876543210");
                        r.setVehicle(req.riderVehicle() != null ? req.riderVehicle() : "Bike");
                        return riders.save(r);
                    });
            order.setRiderId(rider.getId());
        }

        if (req.deliveryOtp() != null && !req.deliveryOtp().isBlank()) {
            order.setDeliveryOtp(req.deliveryOtp().trim());
        }

        if (req.status() != null && !req.status().isBlank()) {
            try {
                OrderStatus next = OrderStatus.valueOf(req.status().trim().toUpperCase());
                order.setStatusNow(next);
                notifications.toUser(
                        order.getUserId(),
                        "ORDER_" + next.name(),
                        "Order #" + order.getId() + " " + next.name().replace('_', ' ').toLowerCase(),
                        "Update for your order from " + order.getRestaurantName() + ": " + next.name().replace('_', ' '),
                        order.getId());
            } catch (IllegalArgumentException ignored) {
                // Ignore unknown statuses
            }
        }
        orders.save(order);
        return Map.of("orderId", order.getId(), "status", order.getStatus().name());
    }

    @GetMapping("/customers")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCustomers(
            @RequestHeader(value = "X-Internal-Key", required = false) String key) {
        checkKey(key);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
                .withZone(ZoneId.of("Asia/Kolkata"));
        return users.findAll().stream()
                .map(u -> {
                    List<Address> savedAddrs = addresses.findByUserIdOrderByIdDesc(u.getId());
                    String address = !savedAddrs.isEmpty() && savedAddrs.get(0).getLine() != null
                            ? savedAddrs.get(0).getLine()
                            : (u.getLocationLabel() != null ? u.getLocationLabel() : "");
                    String city = u.getLocationLabel() != null && !u.getLocationLabel().isBlank()
                            ? u.getLocationLabel()
                            : "Not set";
                    String joinedOn = u.getCreatedAt() != null ? fmt.format(u.getCreatedAt()) : "";
                    List<OrderEntity> userOrders = orders.findByUserIdOrderByIdDesc(u.getId());
                    double totalSpent = userOrders.stream()
                            .filter(o -> o.getStatus() != OrderStatus.CANCELLED)
                            .mapToDouble(OrderEntity::getTotal)
                            .sum();
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", "CUST-" + u.getId());
                    row.put("name", u.getName() != null ? u.getName() : "Foodie Customer");
                    row.put("email", u.getEmail() != null ? u.getEmail() : "");
                    row.put("phone", u.getPhone() != null ? u.getPhone() : "");
                    row.put("city", city);
                    row.put("address", address);
                    row.put("joinedOn", joinedOn);
                    row.put("status", u.getStatus() != null && !u.getStatus().isBlank() ? u.getStatus() : "ACTIVE");
                    row.put("totalOrders", userOrders.size());
                    row.put("totalSpent", totalSpent);
                    return row;
                })
                .toList();
    }

    @PostMapping("/customers/status")
    @Transactional
    public Map<String, Object> syncCustomerStatus(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody CustomerStatusSyncReq req) {
        checkKey(key);
        String nextStatus = req.status() != null && "BLOCKED".equalsIgnoreCase(req.status().trim())
                ? "BLOCKED" : "ACTIVE";
        com.foodie.customer.model.User target = null;
        if (req.email() != null && !req.email().isBlank()) {
            target = users.findByEmailIgnoreCase(req.email().trim()).orElse(null);
        }
        if (target == null && req.profileId() != null && !req.profileId().isBlank()) {
            String digits = req.profileId().replaceAll("[^0-9]", "");
            if (!digits.isBlank()) {
                try {
                    target = users.findById(Long.parseLong(digits)).orElse(null);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (target != null) {
            target.setStatus(nextStatus);
            users.save(target);
            return Map.of("synced", true, "userId", target.getId(), "status", nextStatus);
        }
        return Map.of("synced", false);
    }

    @PostMapping("/restaurants/sync")
    @Transactional
    public Map<String, Object> syncRestaurant(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody RestaurantSyncReq req) {
        checkKey(key);
        if (req.sellerId() == null || req.name() == null || req.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sellerId and name are required");
        }
        Restaurant r = restaurants.findBySellerId(req.sellerId())
                .or(() -> restaurants.findByNameIgnoreCase(req.name().trim()))
                .orElseGet(() -> {
                    Restaurant created = new Restaurant();
                    created.setEmoji("🍽️");
                    created.setRating(4.5);
                    created.setDeliveryMinutes(25);
                    created.setCostForTwo(350);
                    created.setLat(17.7231);
                    created.setLon(83.3012);
                    created.setOffer("NEW ON FOODIE");
                    return created;
                });
        r.setSellerId(req.sellerId());
        r.setName(req.name().trim());
        r.setCuisines(req.cuisines() != null && !req.cuisines().isBlank() ? req.cuisines().trim() : "Multi-Cuisine");
        r.setArea(req.area() != null && !req.area().isBlank() ? req.area().trim() : "Visakhapatnam");
        if (req.open() != null) {
            r.setOpen(req.open());
        }
        r = restaurants.save(r);
        return Map.of("restaurantId", r.getId(), "sellerId", r.getSellerId());
    }

    @PostMapping("/restaurants/sync-menu")
    @Transactional
    public Map<String, Object> syncRestaurantMenu(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @RequestBody MenuSyncReq req) {
        checkKey(key);
        if (req.sellerId() == null) return Map.of("synced", false);
        Restaurant r = restaurants.findBySellerId(req.sellerId()).orElse(null);
        if (r == null) return Map.of("synced", false);

        List<MenuItem> existing = menuItems.findByRestaurantId(r.getId());
        List<MenuItemSyncDto> incoming = req.items() == null ? List.of() : req.items();

        // Update existing items by name or add new items; mark removed ones unavailable
        for (MenuItem ex : existing) {
            boolean stillPresent = incoming.stream()
                    .anyMatch(i -> i.name() != null && i.name().equalsIgnoreCase(ex.getName()));
            if (!stillPresent) {
                ex.setAvailable(false);
                menuItems.save(ex);
            }
        }
        for (MenuItemSyncDto dto : incoming) {
            if (dto.name() == null || dto.name().isBlank()) continue;
            MenuItem mi = existing.stream()
                    .filter(ex -> dto.name().equalsIgnoreCase(ex.getName()))
                    .findFirst()
                    .orElseGet(() -> {
                        MenuItem created = new MenuItem();
                        created.setRestaurantId(r.getId());
                        created.setEmoji(dto.veg() ? "🥗" : "🍛");
                        return created;
                    });
            mi.setName(dto.name().trim());
            mi.setDescription(dto.description() != null ? dto.description() : "");
            mi.setPrice(Math.max(1, dto.price()));
            mi.setVeg(dto.veg());
            mi.setCategory(dto.category() != null && !dto.category().isBlank() ? dto.category().trim() : "Specials");
            mi.setAvailable(dto.available());
            mi.setImageUrl(dto.imageUrl());
            menuItems.save(mi);
        }
        return Map.of("synced", true, "restaurantId", r.getId(), "count", incoming.size());
    }

    @PostMapping("/restaurants/{sellerId}/online")
    @Transactional
    public Map<String, Object> syncRestaurantOnline(
            @RequestHeader(value = "X-Internal-Key", required = false) String key,
            @PathVariable Long sellerId,
            @RequestBody RestaurantOnlineReq req) {
        checkKey(key);
        Restaurant r = restaurants.findBySellerId(sellerId)
                .or(() -> restaurants.findById(sellerId))
                .orElse(null);
        if (r != null && req.open() != null) {
            r.setOpen(req.open());
            restaurants.save(r);
        }
        return Map.of("synced", r != null);
    }
}
