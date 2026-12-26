CREATE DATABASE IF NOT EXISTS practice;

CREATE TABLE IF NOT EXISTS practice.learning_events
(
    event_id String,
    event_type LowCardinality(String),
    source_id String,
    classroom_ids Array(String),
    student_id String,
    subject_id String,
    task_id String,
    question_id String,
    attempt_number UInt32,
    correct UInt8,
    has_reply UInt8,
    used_solver UInt8,
    input_tokens UInt32,
    output_tokens UInt32,
    latency_ms UInt64,
    model LowCardinality(String),
    created_ms Int64,
    created_at DateTime64(3, 'UTC') MATERIALIZED fromUnixTimestamp64Milli(created_ms, 'UTC')
)
ENGINE = ReplacingMergeTree
ORDER BY (student_id, task_id, question_id, event_id);

CREATE VIEW IF NOT EXISTS practice.attempt_events AS
SELECT * FROM practice.learning_events FINAL WHERE event_type = 'ANSWER';

CREATE VIEW IF NOT EXISTS practice.turn_events AS
SELECT * FROM practice.learning_events FINAL WHERE has_reply = 1;

CREATE VIEW IF NOT EXISTS practice.check_events AS
SELECT * FROM practice.learning_events FINAL WHERE event_type = 'CHECK';
