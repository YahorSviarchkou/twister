-- What every amount is in, as an ISO 4217 code (tw-docs/adr/0012), and the warranty for the work: both are printed on
-- the work receipt. NULL until the owner gives them.
ALTER TABLE workshop_settings ADD COLUMN currency TEXT CHECK (length(currency) = 3);
ALTER TABLE workshop_settings ADD COLUMN warranty TEXT;
