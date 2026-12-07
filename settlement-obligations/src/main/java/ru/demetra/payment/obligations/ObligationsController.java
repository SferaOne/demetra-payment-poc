package ru.demetra.payment.obligations;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.*;import java.util.*;
@Tag(name="Obligations",description="Obligation storage and payment allocations")
@RestController @RequestMapping("/api/obligations")
public class ObligationsController {
 private final RecordStore store; private final ObjectMapper json;
 public ObligationsController(RecordStore s,ObjectMapper j){store=s;json=j;}
 public record Create(@NotNull UUID policyId,@NotNull @DecimalMin("0.01") BigDecimal amount,@NotBlank String currency){}
 public record Allocate(@NotNull UUID paymentId,@NotNull @DecimalMin("0.01") BigDecimal amount){}
 @Operation(summary="Create obligation") @PostMapping public ResponseEntity<?> create(@Valid @RequestBody Create r){
  UUID id=UUID.randomUUID();ObjectNode p=json.createObjectNode();p.put("policyId",r.policyId.toString());p.put("amount",r.amount.toPlainString());p.put("allocated","0");p.put("currency",r.currency);p.putArray("payments");
  return ResponseEntity.status(201).body(store.insert(id,r.policyId,"OPEN",p));
 }
 @Operation(summary="Get obligation by id") @GetMapping("/{id}") public Object get(@PathVariable UUID id){return store.get(id);}
 @Operation(summary="Register payment allocation") @PostMapping("/{id}/allocations") public Object allocate(@PathVariable UUID id,@Valid @RequestBody Allocate r){
  var row=store.get(id);ObjectNode p=((JsonNode)row.get("payload")).deepCopy();
  for(JsonNode existing:p.withArray("payments")) if(existing.path("paymentId").asText().equals(r.paymentId.toString()))return row;
  BigDecimal due=new BigDecimal(p.path("amount").asText());BigDecimal allocated=new BigDecimal(p.path("allocated").asText());
  BigDecimal next=allocated.add(r.amount);p.put("allocated",next.toPlainString());p.withArray("payments").addObject().put("paymentId",r.paymentId.toString()).put("amount",r.amount.toPlainString());
  p.put("remaining",due.subtract(next).max(BigDecimal.ZERO).toPlainString());p.put("overpayment",next.subtract(due).max(BigDecimal.ZERO).toPlainString());
  return store.update(id,next.compareTo(due)>=0?"SETTLED":"PARTIAL",p);
 }
}
