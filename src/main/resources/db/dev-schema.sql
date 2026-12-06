-- Add the state version column to databases created before
-- MissionSession.stateVersion was introduced.
--
-- IF EXISTS supports fresh databases where Hibernate has not
-- created the mission_sessions table yet.
--
-- DEFAULT 0 safely initializes existing records.

ALTER TABLE IF EXISTS public.mission_sessions
    ADD COLUMN IF NOT EXISTS state_version BIGINT NOT NULL DEFAULT 0;