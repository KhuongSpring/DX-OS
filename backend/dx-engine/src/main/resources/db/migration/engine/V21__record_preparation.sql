-- SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
-- SPDX-License-Identifier: Apache-2.0
-- What the AI agent of a person proposes for them to submit: a new record, a change of one or an
-- action on it. It is apart from the records, and only its owner reads it. content holds the fields
-- or the note, grounds what the proposal rests on, unsure what the agent could not settle and
-- missing the fields that still need a value. record_version and model_version are what it was
-- judged on; it is out of date once either moved. A used one stays until the cleanup, so that it is
-- not used twice.

CREATE TABLE record_preparation (
  id             BIGSERIAL   PRIMARY KEY,
  owner          TEXT        NOT NULL,
  model          TEXT        NOT NULL,
  entity         TEXT        NOT NULL,
  record_id      BIGINT,
  kind           TEXT        NOT NULL CHECK (kind IN ('create', 'change', 'action')),
  action         TEXT,
  content        JSONB       NOT NULL,
  grounds        TEXT        NOT NULL,
  unsure         TEXT,
  missing        JSONB       NOT NULL,
  record_version BIGINT,
  model_version  BIGINT      NOT NULL,
  status         TEXT        NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'used')),
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK ((kind = 'create') = (record_id IS NULL)),
  CHECK ((kind = 'action') = (action IS NOT NULL))
);

CREATE INDEX record_preparation_owner ON record_preparation (owner, status, id DESC);
CREATE INDEX record_preparation_updated ON record_preparation (updated_at);
