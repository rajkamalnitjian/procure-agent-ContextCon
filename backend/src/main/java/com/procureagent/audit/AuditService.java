package com.procureagent.audit;

import com.procureagent.common.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Append-only decision log. Every service records what it decided and why,
 * and the UI timeline streams these events live over server-sent events.
 */
@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final DecisionEventRepository repo;
    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public AuditService(DecisionEventRepository repo) {
        this.repo = repo;
    }

    /** Joins the caller's transaction; the live push to the UI happens only after commit. */
    @Transactional
    public DecisionEvent record(Long requestId, String actor, String type, String summary, String reason, Object payload) {
        DecisionEvent e = new DecisionEvent();
        e.requestId = requestId;
        e.actor = actor;
        e.type = type;
        e.summary = summary.length() > 300 ? summary.substring(0, 297) + "..." : summary;
        e.reason = reason;
        e.payload = Json.write(payload);
        DecisionEvent saved = repo.save(e);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    push(requestId, saved);
                }
            });
        } else {
            push(requestId, saved);
        }
        return saved;
    }

    public List<DecisionEvent> forRequest(Long requestId) {
        return repo.findByRequestIdOrderByIdAsc(requestId);
    }

    public SseEmitter subscribe(Long requestId) {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.computeIfAbsent(requestId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable remove = () -> emitters.getOrDefault(requestId, List.of()).remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(t -> remove.run());
        return emitter;
    }

    private void push(Long requestId, DecisionEvent event) {
        for (SseEmitter emitter : emitters.getOrDefault(requestId, List.of())) {
            try {
                emitter.send(SseEmitter.event().name("decision").data(event));
            } catch (IOException | IllegalStateException ex) {
                log.debug("Dropping closed SSE emitter for request {}", requestId);
                emitters.get(requestId).remove(emitter);
            }
        }
    }
}
