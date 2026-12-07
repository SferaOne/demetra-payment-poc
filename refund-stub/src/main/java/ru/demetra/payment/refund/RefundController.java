package ru.demetra.payment.refund;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.annotations.Operation;import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import org.springframework.http.*;import org.springframework.web.bind.annotation.*;
import java.math.*;import java.util.*;
@Tag(name="Refunds",description="Refund requests (no real payout)")
@RestController @RequestMapping("/api/refunds")
public class RefundController {
 private final RecordStore store;private final ObjectMapper json;
 public RefundController(RecordStore s,ObjectMapper j){store=s;json=j;}
 public record Create(@NotNull UUID paymentId,@NotNull UUID obligationId,@NotNull @DecimalMin("0.01") BigDecimal amount,@NotBlank String currency){}
 @Operation(summary="Create refund request") @PostMapping public ResponseEntity<?> create(@Valid @RequestBody Create r){
  UUID id=UUID.nameUUIDFromBytes(("refund:"+r.paymentId+":"+r.obligationId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  try{return ResponseEntity.ok(store.get(id));}catch(org.springframework.web.server.ResponseStatusException e){if(e.getStatusCode().value()!=404)throw e;}
  ObjectNode p=json.createObjectNode();p.put("paymentId",r.paymentId.toString());p.put("obligationId",r.obligationId.toString());p.put("amount",r.amount.toPlainString());p.put("currency",r.currency);
  return ResponseEntity.status(202).body(store.insert(id,r.obligationId,"REQUESTED",p));
 }
 @Operation(summary="Get refund by id") @GetMapping("/{id}") public Object get(@PathVariable UUID id){return store.get(id);}
}
