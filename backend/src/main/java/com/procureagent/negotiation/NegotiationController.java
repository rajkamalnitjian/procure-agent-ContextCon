package com.procureagent.negotiation;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/negotiations")
public class NegotiationController {
    private final NegotiationSimulator simulator;

    public NegotiationController(NegotiationSimulator simulator) {
        this.simulator = simulator;
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable Long id) {
        Negotiation n = simulator.get(id);
        List<NegotiationRound> rounds = simulator.rounds(id);
        return Map.of("negotiation", n, "rounds", rounds);
    }
}
