-- Interview Memory Bank ("Mistake & Question Tracker") columns
ALTER TABLE interviews ADD COLUMN questions_asked TEXT;
ALTER TABLE interviews ADD COLUMN weak_topics VARCHAR(500);
ALTER TABLE interviews ADD COLUMN self_rating INT NULL;
ALTER TABLE interviews ADD COLUMN reflection_summary TEXT;
