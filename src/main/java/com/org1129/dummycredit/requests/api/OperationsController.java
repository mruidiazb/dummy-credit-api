package com.org1129.dummycredit.requests.api;

import com.org1129.dummycredit.requests.application.CreditRequestService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/requests")
public class OperationsController {
    private final CreditRequestService service;

    public OperationsController(CreditRequestService service) { this.service = service; }

    @PostMapping("/{id}/risk-assignment")
    public CreditRequestController.CreditRequestResponse assign(@PathVariable UUID id,
            @Valid @RequestBody RiskAssignment body, Principal principal) {
        return CreditRequestController.CreditRequestResponse.from(service.assignRiskAnalyst(principal.getName(), id, body.analystUsername()));
    }

    public record RiskAssignment(@NotBlank String analystUsername) { }
}
