-- SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
-- SPDX-License-Identifier: Apache-2.0
-- Whether the AI agent of the actor prepared what a line says they did: agent when they submitted
-- it as it was, edited when they changed it first, null when no agent prepared it. Version 3 of the
-- hash takes it in; versions 1 and 2 stay, so the history already written keeps verifying.
ALTER TABLE record_event
  ADD COLUMN prepared TEXT CHECK (prepared IN ('agent', 'edited')),
  ALTER COLUMN hash_version SET DEFAULT 3,
  DROP CONSTRAINT record_event_hash_version_valid,
  ADD CONSTRAINT record_event_hash_version_valid CHECK (hash_version IN (1, 2, 3));

CREATE FUNCTION record_event_hash_v3(prev TEXT, e record_event) RETURNS TEXT
LANGUAGE sql STABLE AS $$
  SELECT encode(sha256(convert_to(coalesce(prev, '') || jsonb_build_array(e.hash_version, e.id,
    e.model, e.entity, e.record_id, e.action, e.actor,
    to_char(e.at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'), e.from_status,
    e.to_status, e.prepared)::text, 'UTF8')), 'hex')
$$;

CREATE OR REPLACE FUNCTION record_event_hash(prev TEXT, e record_event) RETURNS TEXT
LANGUAGE sql STABLE AS $$
  SELECT CASE e.hash_version
    WHEN 1 THEN engine.record_event_hash_v1(prev, e)
    WHEN 2 THEN engine.record_event_hash_v2(prev, e)
    WHEN 3 THEN engine.record_event_hash_v3(prev, e)
  END
$$;
