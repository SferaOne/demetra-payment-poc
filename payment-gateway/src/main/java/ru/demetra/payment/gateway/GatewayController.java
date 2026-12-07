package ru.demetra.payment.gateway;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.annotations.Operation;import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import org.springframework.http.*;import org.springframework.web.bind.annotation.*;
import java.math.*;import java.util.*;
@Tag(name="Payment links",description="Payment link creation (stub)")
@RestController @RequestMapping("/api/payment-links")
public class GatewayController {
 private final RecordStore store;private final ObjectMapper json;
 public GatewayController(RecordStore s,ObjectMapper j){store=s;json=j;}
 public record Create(@NotNull UUID obligationId,@NotNull @DecimalMin("0.01") BigDecimal amount,@NotBlank String currency){}
 @Operation(summary="Create payment link") @PostMapping public ResponseEntity<?> create(@Valid @RequestBody Create r){
  UUID id=UUID.randomUUID();ObjectNode p=json.createObjectNode();p.put("obligationId",r.obligationId.toString());p.put("amount",r.amount.toPlainString());p.put("currency",r.currency);p.put("url","https://payment-stub.invalid/pay/"+id);
  return ResponseEntity.status(201).body(store.insert(id,r.obligationId,"CREATED",p));
 }
 @Operation(summary="Get payment link by id") @GetMapping("/{id}") public Object get(@PathVariable UUID id){return store.get(id);}
}
