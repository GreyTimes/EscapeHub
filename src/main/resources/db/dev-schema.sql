-- Add the state version column to databases created before
-- MissionSession.stateVersion was introduced.
--
-- IF EXISTS supports fresh databases where Hibernate has not
-- created the mission_sessions table yet.
--
-- DEFAULT 0 safely initializes existing records.

ALTER TABLE IF EXISTS public.mission_sessions
    ADD COLUMN IF NOT EXISTS state_version BIGINT NOT NULL DEFAULT 0;

-- Collaborative puzzles store answers in their individual contributions.
-- Their parent puzzle does not need a correct_answer.

ALTER TABLE IF EXISTS public.puzzles
ALTER COLUMN correct_answer DROP NOT NULL;

-- Mission mode resolution metadata on puzzles.

ALTER TABLE IF EXISTS public.puzzles
    ADD COLUMN IF NOT EXISTS optional BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE IF EXISTS public.puzzles
    ADD COLUMN IF NOT EXISTS solo_alternative_key VARCHAR(100);

ALTER TABLE IF EXISTS public.puzzles
    ADD COLUMN IF NOT EXISTS alternative_only BOOLEAN NOT NULL DEFAULT FALSE;

-- Shared session-level item collection tracking.

ALTER TABLE IF EXISTS public.player_inventory_items
    ADD COLUMN IF NOT EXISTS session_id UUID;

-- Explicit room environment identifier on mission nodes (schemaVersion 2).

ALTER TABLE IF EXISTS public.mission_nodes
    ADD COLUMN IF NOT EXISTS environment VARCHAR(100);