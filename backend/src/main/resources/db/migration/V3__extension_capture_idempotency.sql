-- Unique idempotency constraint on jobs(user_id, external_id) for safe extension retry sync
CREATE UNIQUE INDEX uk_jobs_user_external_id ON jobs(user_id, external_id);
