CREATE TABLE chats (
    id BIGSERIAL PRIMARY KEY,
    title TEXT NOT NULL,
    memory_summary TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    archived BOOLEAN NOT NULL DEFAULT false,
    exchanges_since_summary INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE chat_messages (
    id BIGSERIAL PRIMARY KEY,
    chat_id BIGINT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    role TEXT NOT NULL CHECK (role IN ('USER', 'ASSISTANT')),
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_chats_archived_updated_at ON chats (archived, updated_at DESC);
CREATE INDEX idx_chat_messages_chat_id_created_at ON chat_messages (chat_id, created_at, id);
