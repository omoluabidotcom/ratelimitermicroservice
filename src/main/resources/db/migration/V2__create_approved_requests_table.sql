CREATE TABLE approved_requests (
    id BIGSERIAL PRIMARY KEY,
    client_id VARCHAR(100) NOT NULL,
    request_id VARCHAR(100) NOT NULL,
    request_timestamp TIMESTAMP NOT NULL,
    latency BIGINT NOT NULL,
    remaining_tokens BIGINT NOT NULL,
    created_date TIMESTAMP NOT NULL,
    CONSTRAINT uk_approved_requests_request_id UNIQUE (request_id)
);

