package com.procureagent.intake;

import com.procureagent.audit.AuditService;
import com.procureagent.common.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Owns purchase requests and the clarifying chat with the requester. */
@Service
public class IntakeService {
    private final PurchaseRequestRepository requests;
    private final RequestMessageRepository messages;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public IntakeService(PurchaseRequestRepository requests, RequestMessageRepository messages,
                         AuditService audit, ApplicationEventPublisher events) {
        this.requests = requests;
        this.messages = messages;
        this.audit = audit;
        this.events = events;
    }

    /** Published when the requester answers a clarifying question, so the agent can resume. */
    public record RequesterReplied(Long requestId) {}

    @Transactional
    public PurchaseRequest create(Long requesterId, String costCenter, String text) {
        PurchaseRequest r = new PurchaseRequest();
        r.requesterId = requesterId;
        r.costCenter = costCenter;
        r.rawText = text;
        r.status = RequestStatus.SUBMITTED;
        r = requests.save(r);
        addMessage(r.id, "USER", text);
        audit.record(r.id, "USER", "REQUEST_SUBMITTED", "Purchase request submitted", null, null);
        return r;
    }

    public PurchaseRequest get(Long id) {
        return requests.findById(id).orElseThrow(() -> new NotFoundException("Request", id));
    }

    public List<PurchaseRequest> list() {
        return requests.findAllByOrderByIdDesc();
    }

    public List<RequestMessage> messages(Long requestId) {
        return messages.findByRequestIdOrderByIdAsc(requestId);
    }

    @Transactional
    public RequestMessage addMessage(Long requestId, String sender, String body) {
        RequestMessage m = new RequestMessage();
        m.requestId = requestId;
        m.sender = sender;
        m.body = body;
        return messages.save(m);
    }

    @Transactional
    public RequestMessage reply(Long requestId, String body) {
        get(requestId);
        RequestMessage m = addMessage(requestId, "USER", body);
        events.publishEvent(new RequesterReplied(requestId));
        return m;
    }

    @Transactional
    public PurchaseRequest updateSpec(Long id, String specJson, Long budgetPaise, LocalDate neededBy) {
        PurchaseRequest r = get(id);
        r.parsedSpec = specJson;
        if (budgetPaise != null) r.budgetPaise = budgetPaise;
        if (neededBy != null) r.neededBy = neededBy;
        return requests.save(r);
    }

    /** Forgets the parsed spec, so the next agent run reads the request (and any new guidance) again. */
    @Transactional
    public PurchaseRequest clearSpec(Long id) {
        PurchaseRequest r = get(id);
        r.parsedSpec = null;
        return requests.save(r);
    }

    @Transactional
    public PurchaseRequest setStatus(Long id, RequestStatus status) {
        PurchaseRequest r = get(id);
        r.status = status;
        return requests.save(r);
    }
}
