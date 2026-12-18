package com.procureagent.intake;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/requests")
public class IntakeController {
    private final IntakeService intake;

    public IntakeController(IntakeService intake) {
        this.intake = intake;
    }

    public record CreateRequest(@NotNull Long requesterId, @NotBlank String costCenter, @NotBlank String text) {}

    public record Reply(@NotBlank String text) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseRequest create(@Valid @RequestBody CreateRequest body) {
        return intake.create(body.requesterId(), body.costCenter(), body.text());
    }

    @GetMapping
    public List<PurchaseRequest> list() {
        return intake.list();
    }

    @GetMapping("/{id}")
    public PurchaseRequest get(@PathVariable Long id) {
        return intake.get(id);
    }

    @GetMapping("/{id}/messages")
    public List<RequestMessage> messages(@PathVariable Long id) {
        return intake.messages(id);
    }

    @PostMapping("/{id}/messages")
    public RequestMessage reply(@PathVariable Long id, @Valid @RequestBody Reply body) {
        return intake.reply(id, body.text());
    }
}
