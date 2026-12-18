-- ProcureAgent schema. Money is stored as BIGINT paise. Statuses are VARCHAR enums checked in Java.

CREATE TABLE app_user (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(200) NOT NULL UNIQUE,
    role          VARCHAR(20)  NOT NULL,            -- REQUESTER, MANAGER, FINANCE
    manager_id    BIGINT NULL,
    cost_center   VARCHAR(50)  NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_manager FOREIGN KEY (manager_id) REFERENCES app_user (id)
);

CREATE TABLE purchase_request (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    requester_id  BIGINT NOT NULL,
    raw_text      TEXT NOT NULL,
    parsed_spec   JSON NULL,
    budget_paise  BIGINT NULL,
    needed_by     DATE NULL,
    cost_center   VARCHAR(50) NOT NULL,
    status        VARCHAR(30) NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_request_user FOREIGN KEY (requester_id) REFERENCES app_user (id)
);

CREATE TABLE request_message (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT NOT NULL,
    sender        VARCHAR(10) NOT NULL,             -- AGENT, USER
    body          TEXT NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_msg_request FOREIGN KEY (request_id) REFERENCES purchase_request (id)
);

CREATE TABLE agent_run (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT NOT NULL,
    status        VARCHAR(20) NOT NULL,             -- RUNNING, WAITING, DONE, FAILED
    model         VARCHAR(60) NOT NULL,
    input_tokens  BIGINT NOT NULL DEFAULT 0,
    output_tokens BIGINT NOT NULL DEFAULT 0,
    started_at    TIMESTAMP NULL,
    ended_at      TIMESTAMP NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_run_request FOREIGN KEY (request_id) REFERENCES purchase_request (id)
);

CREATE TABLE agent_step (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id        BIGINT NOT NULL,
    seq           INT NOT NULL,
    tool_name     VARCHAR(60) NOT NULL,
    tool_input    JSON NULL,
    tool_output   JSON NULL,
    reason        TEXT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_step_run FOREIGN KEY (run_id) REFERENCES agent_run (id)
);

CREATE TABLE supplier (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    name           VARCHAR(120) NOT NULL,
    rating         DECIMAL(2,1) NOT NULL,
    avg_lead_days  INT NOT NULL,
    is_approved    BOOLEAN NOT NULL,
    kyc_done       BOOLEAN NOT NULL,
    personality    VARCHAR(30) NOT NULL,            -- CHEAP_SLOW, FAST_PRICEY, BEST_RATED, NEW_VENDOR
    payment_terms  VARCHAR(60) NOT NULL,
    created_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE product (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    supplier_id      BIGINT NOT NULL,
    sku              VARCHAR(60) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    category         VARCHAR(40) NOT NULL,
    specs            JSON NULL,
    unit_price_paise BIGINT NOT NULL,
    stock            INT NOT NULL,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_product_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id),
    UNIQUE KEY uq_product_sku (supplier_id, sku)
);

CREATE TABLE quote (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id       BIGINT NOT NULL,
    supplier_id      BIGINT NOT NULL,
    product_id       BIGINT NOT NULL,
    qty              INT NOT NULL,
    total_paise      BIGINT NOT NULL,
    lead_days        INT NOT NULL,
    warranty_months  INT NOT NULL,
    score            DECIMAL(5,2) NULL,
    score_breakdown  JSON NULL,
    is_winner        BOOLEAN NOT NULL DEFAULT FALSE,
    reason           TEXT NULL,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_quote_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_quote_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id),
    CONSTRAINT fk_quote_product FOREIGN KEY (product_id) REFERENCES product (id)
);

CREATE TABLE negotiation (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT NOT NULL,
    supplier_id   BIGINT NOT NULL,
    quote_id      BIGINT NOT NULL,
    status        VARCHAR(20) NOT NULL,             -- OPEN, AGREED, FAILED
    start_paise   BIGINT NOT NULL,
    final_paise   BIGINT NULL,
    floor_paise   BIGINT NOT NULL,                  -- hidden from the agent
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_neg_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_neg_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id),
    CONSTRAINT fk_neg_quote FOREIGN KEY (quote_id) REFERENCES quote (id)
);

CREATE TABLE negotiation_round (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    negotiation_id  BIGINT NOT NULL,
    round_no        INT NOT NULL,
    sender          VARCHAR(10) NOT NULL,           -- AGENT, SUPPLIER
    offer_paise     BIGINT NOT NULL,
    terms           JSON NULL,
    message         TEXT NOT NULL,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_round_neg FOREIGN KEY (negotiation_id) REFERENCES negotiation (id)
);

CREATE TABLE policy_rule (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(60) NOT NULL UNIQUE,
    description     VARCHAR(300) NOT NULL,
    rule_type       VARCHAR(40) NOT NULL,
    params          JSON NULL,
    outcome_on_fail VARCHAR(20) NOT NULL,           -- NEEDS_APPROVAL, BLOCK
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE budget (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    cost_center     VARCHAR(50) NOT NULL,
    period          CHAR(7) NOT NULL,               -- YYYY-MM
    limit_paise     BIGINT NOT NULL,
    spent_paise     BIGINT NOT NULL DEFAULT 0,
    reserved_paise  BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_budget (cost_center, period)
);

CREATE TABLE purchase_order (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT NOT NULL,
    supplier_id   BIGINT NOT NULL,
    total_paise   BIGINT NOT NULL,
    status        VARCHAR(30) NOT NULL,             -- DRAFT, POLICY_CHECKED, APPROVAL_PENDING, APPROVED, PAID, SHIPPED, DELIVERED, CANCELLED, ESCALATED
    po_number     VARCHAR(30) NULL UNIQUE,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_po_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_po_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id)
);

CREATE TABLE order_line (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id         BIGINT NOT NULL,
    product_id       BIGINT NOT NULL,
    qty              INT NOT NULL,
    unit_price_paise BIGINT NOT NULL,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_line_order FOREIGN KEY (order_id) REFERENCES purchase_order (id),
    CONSTRAINT fk_line_product FOREIGN KEY (product_id) REFERENCES product (id)
);

CREATE TABLE shipment_event (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id      BIGINT NOT NULL,
    status        VARCHAR(30) NOT NULL,             -- CONFIRMED, PACKED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED
    location      VARCHAR(120) NULL,
    eta           DATE NULL,
    occurred_at   TIMESTAMP NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_ship_order FOREIGN KEY (order_id) REFERENCES purchase_order (id)
);

CREATE TABLE policy_check (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id      BIGINT NOT NULL,
    decision      VARCHAR(20) NOT NULL,             -- PASS, NEEDS_APPROVAL, BLOCK
    results       JSON NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_check_order FOREIGN KEY (order_id) REFERENCES purchase_order (id)
);

CREATE TABLE approval_task (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id      BIGINT NOT NULL,
    approver_id   BIGINT NOT NULL,
    status        VARCHAR(20) NOT NULL,             -- PENDING, APPROVED, REJECTED
    comment       TEXT NULL,
    decided_at    TIMESTAMP NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_approval_order FOREIGN KEY (order_id) REFERENCES purchase_order (id),
    CONSTRAINT fk_approval_user FOREIGN KEY (approver_id) REFERENCES app_user (id)
);

CREATE TABLE virtual_card (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id      BIGINT NOT NULL,
    last4         CHAR(4) NOT NULL,
    cap_paise     BIGINT NOT NULL,
    spent_paise   BIGINT NOT NULL DEFAULT 0,
    status        VARCHAR(20) NOT NULL,             -- ACTIVE, USED, CANCELLED
    single_use    BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_card_order FOREIGN KEY (order_id) REFERENCES purchase_order (id)
);

CREATE TABLE payment (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_id          BIGINT NOT NULL,
    order_id         BIGINT NOT NULL,
    amount_paise     BIGINT NOT NULL,
    status           VARCHAR(20) NOT NULL,          -- AUTHORIZED, CAPTURED, DECLINED
    decline_reason   VARCHAR(200) NULL,
    idempotency_key  VARCHAR(80) NOT NULL UNIQUE,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_card FOREIGN KEY (card_id) REFERENCES virtual_card (id),
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES purchase_order (id)
);

CREATE TABLE ledger_entry (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id    BIGINT NOT NULL,
    account       VARCHAR(60) NOT NULL,
    debit_paise   BIGINT NOT NULL DEFAULT 0,
    credit_paise  BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_ledger_payment FOREIGN KEY (payment_id) REFERENCES payment (id)
);

CREATE TABLE escalation_ticket (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id       BIGINT NOT NULL,
    reason_code      VARCHAR(60) NOT NULL,
    brief            TEXT NOT NULL,
    suggested_action TEXT NULL,
    status           VARCHAR(20) NOT NULL,          -- OPEN, RESOLVED
    assignee_id      BIGINT NULL,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_esc_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_esc_user FOREIGN KEY (assignee_id) REFERENCES app_user (id)
);

CREATE TABLE decision_event (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT NOT NULL,
    actor         VARCHAR(10) NOT NULL,             -- AGENT, POLICY, USER, SYSTEM
    type          VARCHAR(40) NOT NULL,
    summary       VARCHAR(300) NOT NULL,
    reason        TEXT NULL,
    payload       JSON NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_event_request (request_id, id),
    CONSTRAINT fk_event_request FOREIGN KEY (request_id) REFERENCES purchase_request (id)
);
