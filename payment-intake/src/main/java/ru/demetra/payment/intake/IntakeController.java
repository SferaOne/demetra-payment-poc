package ru.demetra.payment.intake;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.*;
import java.util.*;

@Tag(name = "Payments", description = "Inbound payment registration and allocation")
@RestController
@RequestMapping("/api/payments")
public class IntakeController {
    private final RecordStore store;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final RestClient rest;

    public IntakeController(RecordStore s, ObjectMapper j, JdbcTemplate db, @Value("${obligations.url:http://localhost:8085}") String url) {
        store = s;
        json = j;
        jdbc = db;
        rest = RestClient.builder().baseUrl(url).build();
    }

    public record Receive(@NotNull UUID obligationId, @NotNull @DecimalMin("0.01") BigDecimal amount,
                          @NotBlank String currency, @NotBlank String externalPaymentId) {
    }

    @Operation(summary = "Register inbound payment")
    @PostMapping
    public ResponseEntity<?> receive(@Valid @RequestBody Receive r) {
        UUID id = UUID.nameUUIDFromBytes(("stub-payment:" + r.externalPaymentId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            return ResponseEntity.ok(store.get(id));
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() != 404) throw e;
        }
        Map<?, ?> obligation = rest.get().uri("/api/obligations/{id}", r.obligationId).retrieve().body(Map.class);
        JsonNode ob = json.valueToTree(obligation);
        JsonNode p = ob.path("payload");
        if (!r.currency.equals(p.path("currency").asText()))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Currency mismatch");
        ObjectNode payload = json.createObjectNode();
        payload.put("obligationId", r.obligationId.toString());
        payload.put("externalPaymentId", r.externalPaymentId);
        payload.put("amount", r.amount.toPlainString());
        payload.put("currency", r.currency);
        var created = store.insert(id, r.obligationId, "RECEIVED", payload);
        try {
            Map<?, ?> updated = rest.post().uri("/api/obligations/{id}/allocations", r.obligationId).contentType(MediaType.APPLICATION_JSON).body(Map.of("paymentId", id, "amount", r.amount)).retrieve().body(Map.class);
            JsonNode state = json.valueToTree(updated);
            String status = state.path("status").asText();
            payload.put("obligationStatus", status);
            payload.set("obligation", state.path("payload"));
            created = store.update(id, "ALLOCATED", payload);
            UUID eventId = UUID.randomUUID();
            ObjectNode event = json.createObjectNode();
            event.put("eventId", eventId.toString());
            event.put("eventType", "payment.allocated.v1");
            event.put("paymentId", id.toString());
            event.put("obligationId", r.obligationId.toString());
            event.put("status", status);
            event.set("obligation", state.path("payload"));
            jdbc.update("INSERT INTO intake.outbox(id,event_type,aggregate_id,payload) VALUES(?,'payment.allocated.v1',?,?::jsonb)", eventId, r.obligationId, event.toString());
        } catch (Exception e) {
            store.update(id, "ALLOCATION_PENDING", payload);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Allocation unavailable; retry with same externalPaymentId", e);
        }
        return ResponseEntity.status(201).body(created);
    }

    @Operation(summary = "Get payment by id")
    @GetMapping("/{id}")
    public Object get(@PathVariable UUID id) {
        return store.get(id);
    }

    @Operation(summary = "List undelivered outbox events")
    @GetMapping("/events/pending")
    public Object events() {
        return jdbc.queryForList("SELECT id,event_type,aggregate_id,payload::text FROM intake.outbox WHERE delivered_at IS NULL ORDER BY created_at LIMIT 100");
    }
}
