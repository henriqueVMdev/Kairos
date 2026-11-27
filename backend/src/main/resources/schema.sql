-- Tabela de usuários: a ÚNICA que o backend grava (regra de ouro do Kairós).
-- As outras tabelas (clientes, contratos, consultor...) são criadas e gravadas pelo serviço Python.
-- Por isso o Python sobe primeiro: esta tabela aponta para "consultor", que é dele.
-- IF NOT EXISTS: roda a cada subida do backend sem apagar nada.
CREATE TABLE IF NOT EXISTS usuarios (
    id           SERIAL PRIMARY KEY,
    email        VARCHAR(255) NOT NULL UNIQUE,
    role         VARCHAR(255) NOT NULL CHECK (role IN ('CLIENTE', 'CONSULTOR')),
    senha_hash   VARCHAR(255) NOT NULL,
    consultor_id INTEGER REFERENCES consultor (id)
);
