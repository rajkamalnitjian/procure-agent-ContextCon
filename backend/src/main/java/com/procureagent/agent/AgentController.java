package com.procureagent.agent;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class AgentController {
    private final AgentOrchestrator agent;

    public AgentController(AgentOrchestrator agent) {
        this.agent = agent;
    }

    /** Starts or resumes the agent in the background. Watch progress on /requests/{id}/stream. */
    @PostMapping("/requests/{id}/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> run(@PathVariable Long id) {
        agent.startAsync(id);
        return Map.of("requestId", id, "started", true);
    }

    @GetMapping("/requests/{id}/runs")
    public List<AgentRun> runs(@PathVariable Long id) {
        return agent.runsFor(id);
    }

    @GetMapping("/runs/{runId}/steps")
    public List<AgentStep> steps(@PathVariable Long runId) {
        return agent.stepsFor(runId);
    }
}
