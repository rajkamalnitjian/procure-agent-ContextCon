-- Supplier logins: a SUPPLIER user answers offers for one supplier only.
ALTER TABLE app_user ADD COLUMN supplier_id BIGINT NULL,
    ADD CONSTRAINT fk_user_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id);

INSERT INTO app_user (id, name, email, role, manager_id, cost_center, supplier_id) VALUES
 (6, 'Sunil (Bharat IT Wholesale)', 'sales@bharat-it.test', 'SUPPLIER', NULL, 'SUPPLIER', 1),
 (7, 'Priya (QuickShip Tech)', 'deals@quickship.test', 'SUPPLIER', NULL, 'SUPPLIER', 2),
 (8, 'Anand (Prime Enterprise Supplies)', 'orders@prime-enterprise.test', 'SUPPLIER', NULL, 'SUPPLIER', 3),
 (9, 'Vikram (NovaGear Traders)', 'hello@novagear.test', 'SUPPLIER', NULL, 'SUPPLIER', 4);
