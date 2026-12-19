-- Real suppliers found through Crustdata, with the facts used to verify them.
ALTER TABLE supplier
    ADD COLUMN source               VARCHAR(20)  NOT NULL DEFAULT 'CATALOG',
    ADD COLUMN domain               VARCHAR(160) NULL,
    ADD COLUMN linkedin_url         VARCHAR(255) NULL,
    ADD COLUMN year_founded         INT          NULL,
    ADD COLUMN headcount            INT          NULL,
    ADD COLUMN headquarters         VARCHAR(200) NULL,
    ADD COLUMN description          TEXT         NULL,
    ADD COLUMN crustdata_company_id BIGINT       NULL,
    ADD COLUMN verification_note    VARCHAR(255) NULL,
    ADD COLUMN verified_at          TIMESTAMP    NULL;

CREATE INDEX idx_supplier_crustdata ON supplier (crustdata_company_id);

-- Crustdata responses, so the same question costs credits once a day.
CREATE TABLE crustdata_cache (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    cache_key     VARCHAR(64)  NOT NULL UNIQUE,
    endpoint      VARCHAR(60)  NOT NULL,
    response_json MEDIUMTEXT   NOT NULL,
    fetched_at    TIMESTAMP    NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
