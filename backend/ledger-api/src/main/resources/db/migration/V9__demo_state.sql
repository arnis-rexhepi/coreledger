-- When the public demo was last put back to its starting state. A free server can be asleep at the
-- time of the nightly reset, so on waking the API compares this with the schedule and catches up.
-- The table always holds at most one row, and the reset's TRUNCATE leaves it alone.
CREATE TABLE demo_state (
    id            boolean PRIMARY KEY DEFAULT true CHECK (id),
    last_reset_at timestamptz NOT NULL
);
