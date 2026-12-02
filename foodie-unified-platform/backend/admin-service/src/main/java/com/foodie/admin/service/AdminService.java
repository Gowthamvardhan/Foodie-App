package com.foodie.admin.service;

import com.foodie.admin.data.DummyData;
import com.foodie.admin.model.Customer;
import com.foodie.admin.model.DashboardStats;
import com.foodie.admin.model.Detail;
import com.foodie.admin.dto.RiderRequest;
import com.foodie.admin.dto.SellerRequest;
import com.foodie.admin.model.Order;
import com.foodie.admin.model.PortalAccount;
import com.foodie.admin.model.Rider;
import com.foodie.admin.model.RiderDocument;
import com.foodie.admin.model.Seller;
import com.foodie.admin.repository.RiderRepository;
import com.foodie.admin.repository.SellerRepository;
import com.foodie.admin.repository.FoodOrderRepository;
import com.foodie.admin.repository.PortalAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.RestTemplate;

@Service
public class AdminService {

    private static final Set<String> CUSTOMER_STATUS = Set.of("ACTIVE", "BLOCKED");
    private static final Set<String> SELLER_STATUS = Set.of("ACTIVE", "PENDING", "SUSPENDED");
    private static final Set<String> RIDER_STATUS =
            Set.of("ONLINE", "ON_DELIVERY", "OFFLINE", "PENDING", "REJECTED", "SUSPENDED");

    /** Demo customers/orders are combined with persistent portal accounts and orders. */
    private final DummyData data;
    private final SellerRepository sellerRepo;
    private final RiderRepository riderRepo;
    private final FoodOrderRepository foodOrderRepo;
    private final PortalAccountRepository portalAccountRepo;
    private final RestTemplate rest = new RestTemplate();

    @Value("${foodie.integration.customer-url:http://localhost:8081}")
    private String customerServiceUrl;

    @Value("${foodie.integration.seller-url:http://localhost:8082}")
    private String sellerServiceUrl;

    @Value("${foodie.integration.internal-key:foodie-internal-dev-key}")
    private String internalKey;

    public AdminService(DummyData data, SellerRepository sellerRepo, RiderRepository riderRepo,
                        FoodOrderRepository foodOrderRepo, PortalAccountRepository portalAccountRepo) {
        this.data = data;
        this.sellerRepo = sellerRepo;
        this.riderRepo = riderRepo;
        this.foodOrderRepo = foodOrderRepo;
        this.portalAccountRepo = portalAccountRepo;
    }

    // ---------------------------------------------------------------- dashboard
    public synchronized DashboardStats dashboard() {
        int ridersOnline = (int) riderRepo.countByStatusIn(List.of("ONLINE", "ON_DELIVERY"));
        int pending = (int) (sellerRepo.countByStatus("PENDING") + riderRepo.countByStatus("PENDING"));
        List<Order> allOrders = allOrders();
        Set<String> liveStatuses = Set.of("ON_THE_WAY", "PREPARING", "AWAITING_SELLER",
                "AWAITING_RIDER", "PLACED", "ACCEPTED", "READY", "READY_FOR_PICKUP",
                "RIDER_ASSIGNED", "PICKED_UP", "DISPATCHED");
        int live = (int) allOrders.stream().filter(o -> o.status() != null && liveStatuses.contains(o.status())).count();
        double revenue = allOrders.stream().filter(o -> Objects.equals("DELIVERED", o.status()))
                .mapToDouble(Order::amount).sum();

        return new DashboardStats(customers().size(), (int) sellerRepo.count(), (int) riderRepo.count(),
                ridersOnline, pending, allOrders.size(), live, revenue,
                allOrders.subList(0, Math.min(6, allOrders.size())));
    }

    // ---------------------------------------------------------------- customers
    public synchronized List<Customer> customers() {
        List<Order> allOrders = allOrders();
        Map<String, Customer> result = new LinkedHashMap<>();
        java.util.Set<String> seenEmails = new java.util.HashSet<>();

        // 1. Live customers from customer-service (always freshest source of truth)
        for (Customer live : fetchLiveCustomers(allOrders)) {
            result.put(live.id(), live);
            if (live.email() != null && !live.email().isBlank()) {
                seenEmails.add(live.email().trim().toLowerCase(Locale.ROOT));
            }
        }

        // 2. Fallback to synced customer portal accounts not already in live list
        for (PortalAccount account : portalAccountRepo.findByRole("CUSTOMER")) {
            String emailKey = account.getEmail() != null ? account.getEmail().trim().toLowerCase(Locale.ROOT) : "";
            if (!emailKey.isBlank() && seenEmails.contains(emailKey)) continue;
            String pid = account.getProfileId() != null && !account.getProfileId().isBlank()
                    ? account.getProfileId() : ("CUST-" + account.getId());
            if (!result.containsKey(pid)) {
                result.put(pid, customerFromAccount(account, allOrders));
                if (!emailKey.isBlank()) seenEmails.add(emailKey);
            }
        }

        // 3. Demo customers (C1..C8) appended after live customers without colliding
        data.customers.forEach((id, demoCust) -> result.putIfAbsent(id, demoCust));
        return new ArrayList<>(result.values());
    }

    private List<Customer> fetchLiveCustomers(List<Order> allOrders) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Internal-Key", internalKey);
            var res = rest.exchange(
                    customerServiceUrl + "/api/internal/customers",
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {});
            if (res.getBody() == null) return List.of();
            List<Customer> out = new ArrayList<>();
            for (Map<String, Object> m : res.getBody()) {
                String id = String.valueOf(m.getOrDefault("id", "")).trim();
                if (id.isBlank()) continue;
                String name = String.valueOf(m.getOrDefault("name", "Foodie Customer"));
                String email = String.valueOf(m.getOrDefault("email", ""));
                String phone = String.valueOf(m.getOrDefault("phone", ""));
                String city = String.valueOf(m.getOrDefault("city", "Not set"));
                String address = String.valueOf(m.getOrDefault("address", ""));
                String joinedOn = String.valueOf(m.getOrDefault("joinedOn", ""));
                if (joinedOn.isBlank()) joinedOn = today();

                // Preserve admin-managed status (ACTIVE / BLOCKED) from portalAccountRepo
                String status = resolveCustomerStatus(id, email);

                List<Order> custOrders = matchingCustomerOrders(allOrders, id, name);
                int liveOrderCount = m.get("totalOrders") instanceof Number n ? n.intValue() : 0;
                double liveSpent = m.get("totalSpent") instanceof Number n ? n.doubleValue() : 0.0;
                double orderSpent = custOrders.stream()
                        .filter(o -> Objects.equals("DELIVERED", o.status()))
                        .mapToDouble(Order::amount).sum();

                int totalOrders = Math.max(liveOrderCount, custOrders.size());
                double totalSpent = Math.max(liveSpent, orderSpent);

                out.add(new Customer(
                        id,
                        name,
                        email,
                        phone,
                        null,
                        city,
                        address,
                        joinedOn,
                        status,
                        totalOrders,
                        totalSpent));
            }
            return out;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String resolveCustomerStatus(String id, String email) {
        var byPid = portalAccountRepo.findByProfileId(id);
        if (byPid.isPresent() && byPid.get().getStatus() != null) {
            return byPid.get().getStatus();
        }
        if (email != null && !email.isBlank()) {
            var byEmail = portalAccountRepo.findByEmailIgnoreCase(email.trim());
            if (byEmail.isPresent() && byEmail.get().getStatus() != null) {
                return byEmail.get().getStatus();
            }
        }
        Customer cached = data.customers.get(id);
        if (cached != null && cached.status() != null) {
            return cached.status();
        }
        return "ACTIVE";
    }

    private List<Order> matchingCustomerOrders(List<Order> allOrders, String id, String name) {
        return allOrders.stream()
                .filter(o -> Objects.equals(id, o.customerId())
                        || (name != null && !name.isBlank()
                        && (o.customerId() == null || o.customerId().isBlank() || "EXTERNAL".equalsIgnoreCase(o.customerId()))
                        && name.equalsIgnoreCase(o.customerName())))
                .toList();
    }

    public synchronized Detail<Customer> customer(String id) {
        Customer c = customerById(id);
        return new Detail<>(c, matchingCustomerOrders(allOrders(), id, c.name()));
    }

    public synchronized Customer setCustomerStatus(String id, String status) {
        check(CUSTOMER_STATUS, status);
        Customer existing = customerById(id);
        Customer updated = existing.withStatus(status);
        if (data.customers.containsKey(id)) {
            data.customers.put(id, updated);
        }
        var accOpt = portalAccountRepo.findByProfileId(id);
        if (accOpt.isEmpty() && existing.email() != null && !existing.email().isBlank()) {
            accOpt = portalAccountRepo.findByEmailIgnoreCase(existing.email().trim());
        }
        if (accOpt.isPresent()) {
            PortalAccount account = accOpt.get();
            account.setStatus(status);
            account.setProfileId(id);
            portalAccountRepo.save(account);
        } else if (existing.email() != null && !existing.email().isBlank()) {
            PortalAccount created = new PortalAccount(
                    existing.email().trim().toLowerCase(Locale.ROOT),
                    "managed-by-admin",
                    "CUSTOMER",
                    existing.name(),
                    id,
                    existing.phone());
            created.setStatus(status);
            portalAccountRepo.save(created);
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            headers.set("X-Internal-Key", internalKey);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("profileId", id);
            payload.put("email", existing.email() != null ? existing.email() : "");
            payload.put("status", status);
            rest.postForEntity(
                    customerServiceUrl + "/api/internal/customers/status",
                    new HttpEntity<>(payload, headers),
                    String.class);
        } catch (Exception ignored) {
        }
        return updated;
    }

    // ---------------------------------------------------------------- sellers (MySQL)
    public synchronized List<Seller> sellers() {
        return sellerRepo.findAll().stream().sorted(BY_ID_NUMBER_SELLER).toList();
    }

    public synchronized Detail<Seller> seller(String id) {
        Seller s = findSeller(id);
        return new Detail<>(s, ordersWhere(o -> o.sellerId().equals(id)));
    }

    public synchronized Seller setSellerStatus(String id, String status, String note) {
        check(SELLER_STATUS, status);
        Seller s = findSeller(id);
        s.setStatusNote(statusNote(status, s.getStatus(), note, s.getStatusNote(), false));
        s.setStatus(status);
        Seller saved = sellerRepo.save(s);
        if (saved.getEmail() != null && !saved.getEmail().isBlank()) {
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.set("Content-Type", "application/json");
                headers.set("X-Internal-Key", internalKey);
                String mapped = "SUSPENDED".equals(status) ? "SUSPENDED" : ("ACTIVE".equals(status) ? "APPROVED" : status);
                rest.postForEntity(
                        sellerServiceUrl + "/api/seller/internal/approval",
                        new HttpEntity<>(Map.of(
                                "email", saved.getEmail(),
                                "status", mapped,
                                "note", saved.getStatusNote() != null ? saved.getStatusNote() : ""), headers),
                        String.class);
            } catch (Exception ignored) {
            }
        }
        return saved;
    }

    public synchronized Seller createSeller(SellerRequest r) {
        String status = orDefault(r.status(), "ACTIVE");
        check(SELLER_STATUS, status);
        String id = nextId("S", sellerRepo.findAll().stream().map(Seller::getId).toList());
        Seller s = new Seller(id, "", "", null, null, "", "", "", "", "", "", 0.0, status,
                r.open() == null || r.open(), today(), 0, 0.0, List.of());
        s.setStatusNote(statusNote(status, null, r.statusNote(), null, false));
        applySeller(s, r);
        return sellerRepo.save(s);
    }

    public synchronized Seller updateSeller(String id, SellerRequest r) {
        Seller s = findSeller(id);
        String status = orDefault(r.status(), s.getStatus());
        check(SELLER_STATUS, status);
        s.setStatusNote(statusNote(status, s.getStatus(), r.statusNote(), s.getStatusNote(), false));
        s.setStatus(status);
        applySeller(s, r);
        return sellerRepo.save(s);
    }

    public synchronized void deleteSeller(String id) {
        sellerRepo.delete(findSeller(id));
    }

    private void applySeller(Seller s, SellerRequest r) {
        s.setName(r.name().trim());
        s.setOwnerName(r.ownerName().trim());
        s.setOwnerAvatar(blankToNull(r.ownerAvatar()));
        s.setImage(blankToNull(r.image()));
        s.setCuisine(r.cuisine().trim());
        s.setPhone(r.phone().trim());
        s.setEmail(r.email().trim());
        s.setAddress(r.address().trim());
        s.setCity(r.city().trim());
        s.setFssaiNumber(r.fssaiNumber().trim());
        if (r.open() != null) s.setOpen(r.open());
    }

    private Seller findSeller(String id) {
        return find(sellerRepo.findById(id).orElse(null), "Seller", id);
    }

    // ---------------------------------------------------------------- riders (MySQL)
    public synchronized List<Rider> riders() {
        return riderRepo.findAll().stream().sorted(BY_ID_NUMBER_RIDER).toList();
    }

    public synchronized Detail<Rider> rider(String id) {
        Rider r = findRider(id);
        return new Detail<>(r, ordersWhere(o -> id.equals(o.riderId())));
    }

    public synchronized Rider setRiderStatus(String id, String status, String note) {
        check(RIDER_STATUS, status);
        Rider r = findRider(id);
        r.setStatusNote(statusNote(status, r.getStatus(), note, r.getStatusNote(), true));
        r.setStatus(status);
        Rider saved = riderRepo.save(r);
        portalAccountRepo.findByProfileId(id).ifPresent(acc -> {
            if ("SUSPENDED".equals(status)) {
                acc.setStatus("SUSPENDED");
            } else if ("REJECTED".equals(status)) {
                acc.setStatus("REJECTED");
            } else if ("PENDING".equals(status)) {
                acc.setStatus("PENDING");
            } else {
                acc.setStatus("ACTIVE");
            }
            portalAccountRepo.save(acc);
        });
        return saved;
    }

    public synchronized Rider createRider(RiderRequest r) {
        String status = orDefault(r.status(), "OFFLINE");
        check(RIDER_STATUS, status);
        String initialStatusNote = statusNote(status, null, r.statusNote(), null, true);
        String id = nextId("R", riderRepo.findAll().stream().map(Rider::getId).toList());
        String docStatus = status.equals("PENDING") ? "PENDING" : "VERIFIED";
        List<RiderDocument> docs = List.of(
                new RiderDocument("Driving Licence", "VERIFIED"),
                new RiderDocument("Aadhaar Card", docStatus),
                new RiderDocument("Vehicle RC", docStatus),
                new RiderDocument("Selfie Verification", docStatus));
        Rider rider = new Rider(id, "", null, "", "", "", "", "", "", status, 0.0, 0, 0.0, today(), docs);
        rider.setStatusNote(initialStatusNote);
        applyRider(rider, r);
        return riderRepo.save(rider);
    }

    public synchronized Rider updateRider(String id, RiderRequest r) {
        Rider rider = findRider(id);
        String status = orDefault(r.status(), rider.getStatus());
        check(RIDER_STATUS, status);
        rider.setStatusNote(statusNote(status, rider.getStatus(), r.statusNote(), rider.getStatusNote(), true));
        rider.setStatus(status);
        applyRider(rider, r);
        return riderRepo.save(rider);
    }

    public synchronized void deleteRider(String id) {
        riderRepo.delete(findRider(id));
    }

    private void applyRider(Rider rider, RiderRequest r) {
        rider.setName(r.name().trim());
        rider.setAvatar(blankToNull(r.avatar()));
        rider.setPhone(r.phone().trim());
        rider.setEmail(r.email().trim());
        rider.setVehicle(r.vehicle().trim());
        rider.setVehicleNumber(r.vehicleNumber().trim());
        rider.setLicenseNumber(r.licenseNumber().trim());
        rider.setCity(r.city().trim());
    }

    private Rider findRider(String id) {
        return find(riderRepo.findById(id).orElse(null), "Rider", id);
    }

    // ---------------------------------------------------------------- orders
    public synchronized List<Order> orders() {
        return allOrders();
    }

    // ---------------------------------------------------------------- helpers
    private List<Order> ordersWhere(java.util.function.Predicate<Order> p) {
        return allOrders().stream().filter(p).toList();
    }

    private List<Order> allOrders() {
        Map<String, Order> combined = new LinkedHashMap<>();
        foodOrderRepo.findAll().stream()
                .sorted(Comparator.comparing(com.foodie.admin.model.FoodOrder::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(order -> combined.put(order.getId(), order.toOrder()));
        data.orders.forEach(order -> combined.putIfAbsent(order.id(), order));
        return new ArrayList<>(combined.values());
    }

    private Customer customerById(String id) {
        List<Order> all = allOrders();
        Customer live = fetchLiveCustomers(all).stream()
                .filter(c -> Objects.equals(id, c.id())).findFirst().orElse(null);
        if (live != null) return live;
        PortalAccount account = portalAccountRepo.findByProfileId(id).orElse(null);
        if (account != null) return customerFromAccount(account, all);
        Customer demo = data.customers.get(id);
        return find(demo, "Customer", id);
    }

    private Customer customerFromAccount(PortalAccount account, List<Order> allOrders) {
        String pid = account.getProfileId() != null ? account.getProfileId() : ("C" + account.getId());
        List<Order> customerOrders = allOrders.stream().filter(order ->
                Objects.equals(pid, order.customerId())).toList();
        double spent = customerOrders.stream().filter(order -> Objects.equals("DELIVERED", order.status()))
                .mapToDouble(Order::amount).sum();
        return new Customer(pid, account.getDisplayName(), account.getEmail(),
                account.getPhone(), null, "Visakhapatnam", "", today(),
                account.getStatus() != null ? account.getStatus() : "ACTIVE",
                customerOrders.size(), spent);
    }

    private static <T> T find(T value, String what, String id) {
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, what + " " + id + " not found");
        }
        return value;
    }

    private static final java.util.Comparator<Seller> BY_ID_NUMBER_SELLER =
            java.util.Comparator.comparingInt(x -> idNumber(x.getId()));
    private static final java.util.Comparator<Rider> BY_ID_NUMBER_RIDER =
            java.util.Comparator.comparingInt(x -> idNumber(x.getId()));

    /** "S12" -> 12, so S10 sorts after S9. */
    private static int idNumber(String id) {
        try {
            return Integer.parseInt(id.substring(1));
        } catch (RuntimeException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** Next free id such as S7 / R7: highest existing number + 1. */
    private static String nextId(String prefix, Collection<String> existing) {
        int max = 0;
        for (String id : existing) {
            int n = idNumber(id);
            if (n != Integer.MAX_VALUE && n > max) max = n;
        }
        return prefix + (max + 1);
    }

    private static String today() {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void check(Set<String> allowed, String status) {
        if (!allowed.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid status '" + status + "'. Allowed: " + allowed);
        }
    }

    private static String statusNote(String status, String previousStatus, String note, String existingNote,
                                     boolean rejectedNeedsNote) {
        boolean noteRequired = "SUSPENDED".equals(status)
                || (rejectedNeedsNote && "REJECTED".equals(status));
        if (!noteRequired) return null;
        if (note != null && !note.isBlank()) return note.trim();
        if (status.equals(previousStatus) && existingNote != null && !existingNote.isBlank()) {
            return existingNote;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason note is required for this status");
    }
}
