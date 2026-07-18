CREATE TABLE clients (
                         client_id VARCHAR(100) PRIMARY KEY,
                         client_name VARCHAR(255) NOT NULL,
                         requests_per_minute INTEGER NOT NULL,
                         burst_capacity INTEGER NOT NULL,
                         enabled BOOLEAN NOT NULL,
                         created_date TIMESTAMP NOT NULL,
                         updated_date TIMESTAMP NOT NULL
);

-- CREATE TABLE clients (
--     client_id VARCHAR(100) PRIMARY KEY,
--     client_name VARCHAR(255) NOT NULL,
--     requests_per_minute INTEGER NOT NULL,
--     burst_capacity INTEGER NOT NULL,
--     enabled BOOLEAN NOT NULL,
--     created_date TIMESTAMP NOT NULL,
--     updated_date TIMESTAMP NOT NULL
-- );
--
