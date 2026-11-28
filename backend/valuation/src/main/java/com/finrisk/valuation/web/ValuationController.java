package com.finrisk.valuation.web;

import com.finrisk.valuation.application.CompareOutcome;
import com.finrisk.valuation.application.DcfOutcome;
import com.finrisk.valuation.application.DdmOutcome;
import com.finrisk.valuation.application.LynchOutcome;
import com.finrisk.valuation.application.PeerOutcome;
import com.finrisk.valuation.application.ValuationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/valuation")
public class ValuationController {

    private final ValuationService service;

    public ValuationController(ValuationService service) {
        this.service = service;
    }

    @PostMapping("/dcf")
    public DcfOutcome dcf(@Valid @RequestBody DcfRequest request) {
        return service.dcf(request.toCommand());
    }

    @PostMapping("/ddm")
    public DdmOutcome ddm(@Valid @RequestBody DdmRequest request) {
        return service.ddm(request.toCommand());
    }

    @PostMapping("/lynch")
    public LynchOutcome lynch(@Valid @RequestBody LynchRequest request) {
        return service.lynch(request.toCommand());
    }

    @PostMapping("/analyze")
    public PeerOutcome analyze(@Valid @RequestBody AnalyzeRequest request) {
        return service.analyze(request.toCommand());
    }

    @PostMapping("/compare")
    public CompareOutcome compare(@Valid @RequestBody CompareRequest request) {
        return service.compare(request.toCommand());
    }
}
