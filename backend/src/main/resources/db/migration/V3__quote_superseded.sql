-- A new get_quotes call replaces the request's earlier quotes instead of piling up next to them.
-- Old rows stay (negotiations and orders point at them) but are marked superseded and ignored.
ALTER TABLE quote ADD COLUMN superseded BOOLEAN NOT NULL DEFAULT FALSE;
