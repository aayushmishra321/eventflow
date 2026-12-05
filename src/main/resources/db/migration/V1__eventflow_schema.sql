CREATE TABLE topics (
    id varchar(255) PRIMARY KEY,
    name varchar(255) NOT NULL,
    is_active boolean NOT NULL,
    created_at bigint NOT NULL
);
CREATE INDEX topics_page_idx ON topics (created_at, id);

CREATE TABLE subscribers (
    id varchar(255) PRIMARY KEY,
    email varchar(255) NOT NULL,
    created_at bigint NOT NULL,
    last_heartbeat bigint NOT NULL
);

CREATE TABLE subscriptions (
    id varchar(255) PRIMARY KEY,
    topic_id varchar(255) NOT NULL REFERENCES topics(id),
    subscriber_id varchar(255) NOT NULL REFERENCES subscribers(id),
    is_active boolean NOT NULL,
    created_at bigint NOT NULL,
    UNIQUE (id, subscriber_id)
);
CREATE UNIQUE INDEX subscriptions_one_active_idx ON subscriptions (topic_id, subscriber_id) WHERE is_active;
CREATE INDEX subscriptions_active_subscriber_idx ON subscriptions (subscriber_id, topic_id) WHERE is_active;

CREATE TABLE messages (
    id varchar(255) PRIMARY KEY,
    topic_id varchar(255) NOT NULL REFERENCES topics(id),
    content varchar(10000) NOT NULL,
    published_at bigint NOT NULL,
    priority varchar(255) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT'))
);
CREATE INDEX messages_topic_time_idx ON messages (topic_id, published_at, id);

CREATE TABLE message_deliveries (
    id varchar(255) PRIMARY KEY,
    message_id varchar(255) NOT NULL REFERENCES messages(id),
    subscriber_id varchar(255) NOT NULL REFERENCES subscribers(id),
    subscription_id varchar(255) NOT NULL,
    channel varchar(255) NOT NULL CHECK (channel IN ('EMAIL', 'REALTIME')),
    status varchar(255) NOT NULL CHECK (status IN ('PENDING', 'DELIVERED', 'ACKNOWLEDGED')),
    created_at bigint NOT NULL,
    acknowledged_at bigint,
    FOREIGN KEY (subscription_id, subscriber_id) REFERENCES subscriptions (id, subscriber_id),
    UNIQUE (message_id, subscriber_id, channel)
);
CREATE INDEX deliveries_active_subscription_idx ON message_deliveries (subscription_id, created_at, id)
    WHERE status <> 'ACKNOWLEDGED';
CREATE INDEX deliveries_active_subscriber_idx ON message_deliveries (subscriber_id, created_at, id)
    WHERE status <> 'ACKNOWLEDGED';
