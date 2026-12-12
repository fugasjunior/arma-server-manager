-- How ASM queries an additional server for its status (NONE or A2S) and on which port.
ALTER TABLE additional_server
    ADD COLUMN query_type VARCHAR(16) NOT NULL DEFAULT 'NONE',
    ADD COLUMN query_port INT NULL;
