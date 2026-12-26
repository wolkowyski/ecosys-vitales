-- Changing or resetting a password closes the sessions that were open: every token carries this number.
ALTER TABLE app_user ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

-- "Aprobación del pedido #N: " plus the reason of the request, which can take 300 characters.
ALTER TABLE medical_record_version ALTER COLUMN reason TYPE VARCHAR(400);

-- Two changes of diet at the same time left two current ones: the newest stays.
UPDATE resident_diet d SET end_date = GREATEST(d.start_date, n.start_date)
FROM resident_diet n
WHERE n.resident_id = d.resident_id AND n.end_date IS NULL AND d.end_date IS NULL
  AND (n.start_date, n.id) > (d.start_date, d.id);

-- Reports read a period of the care notes and of the stock movements.
CREATE INDEX ix_care_note_at ON care_note (at);
CREATE INDEX ix_movement_at ON inventory_movement (at DESC);
CREATE INDEX ix_order_line_order ON purchase_order_line (order_id);
CREATE INDEX ix_appointment_resident ON appointment (resident_id);
-- The chat always asks by message number.
DROP INDEX ix_chat_channel;
CREATE INDEX ix_chat_channel ON chat_message (channel, id DESC);
