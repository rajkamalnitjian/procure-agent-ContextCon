-- How a person closed an escalation: sent it back to the agent, cancelled the request, or handled it themselves.
ALTER TABLE escalation_ticket
    ADD COLUMN resolution      VARCHAR(20)  NULL,
    ADD COLUMN resolution_note TEXT         NULL,
    ADD COLUMN resolved_by     VARCHAR(120) NULL,
    ADD COLUMN resolved_at     TIMESTAMP    NULL;
