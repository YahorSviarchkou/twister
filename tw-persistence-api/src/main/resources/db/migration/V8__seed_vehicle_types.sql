-- The vehicle types the workshops of this product repair. The name is a stable code, never shown: the screens show
-- the message key vehicle.type.<code> of the selected language and fall back to the name for a type without one.
-- Reusing the unique name as the code needs no table rebuild, which the foreign key of vehicles would make one.
-- A code some existing type already has is not inserted again.
INSERT INTO vehicle_types (name, created_at, created_by)
SELECT 'BIKE', '2026-12-06T00:00:00.000000000Z', 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM vehicle_types WHERE name = 'BIKE');

INSERT INTO vehicle_types (name, created_at, created_by)
SELECT 'KICK_SCOOTER', '2026-12-06T00:00:00.000000000Z', 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM vehicle_types WHERE name = 'KICK_SCOOTER');

INSERT INTO vehicle_types (name, created_at, created_by)
SELECT 'E_SCOOTER', '2026-12-06T00:00:00.000000000Z', 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM vehicle_types WHERE name = 'E_SCOOTER');
