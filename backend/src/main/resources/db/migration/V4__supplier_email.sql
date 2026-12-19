ALTER TABLE supplier ADD COLUMN contact_email VARCHAR(120) NULL;
UPDATE supplier SET contact_email = 'sales@bharat-it.test' WHERE id = 1;
UPDATE supplier SET contact_email = 'deals@quickship.test' WHERE id = 2;
UPDATE supplier SET contact_email = 'orders@prime-enterprise.test' WHERE id = 3;
UPDATE supplier SET contact_email = 'hello@novagear.test' WHERE id = 4;
