-- Enable required extensions
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Create the table to store our documents and embeddings
CREATE TABLE vector_store
(
    id uuid DEFAULT uuid_generate_v4() PRIMARY KEY,
    embedding vector(1536),
    content   text,
    metadata  json
);

CREATE INDEX ON vector_store USING HNSW (embedding vector_cosine_ops);

CREATE TABLE todo_tasks
(
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    description  text           not null,
    status varchar(20) not null,
    created_on TIMESTAMPTZ NOT NULL, 
    due_date DATE, 
    version int not null
);