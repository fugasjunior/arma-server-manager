-- Additional servers become manageable from the UI: generated IDs, launch arguments, working directory.

-- Converting the id column to AUTO_INCREMENT treats an existing 0 as "generate a value", which renumbers the row
-- or fails on a duplicate key. Rows were inserted by hand and often start at 0, so move that row out of the way first.
SET @next_additional_server_id = (SELECT COALESCE(MAX(id), 0) + 1 FROM additional_server);
UPDATE additional_server SET id = @next_additional_server_id WHERE id = 0;

ALTER TABLE additional_server MODIFY id BIGINT NOT NULL AUTO_INCREMENT;

ALTER TABLE additional_server RENAME COLUMN command TO executable;
ALTER TABLE additional_server RENAME COLUMN server_dir TO working_directory;
ALTER TABLE additional_server MODIFY executable VARCHAR(1024) NULL;
ALTER TABLE additional_server MODIFY working_directory VARCHAR(1024) NULL;
ALTER TABLE additional_server MODIFY image_url VARCHAR(1024) NULL;

CREATE TABLE additional_server_arguments
(
    additional_server_id BIGINT        NOT NULL,
    argument             VARCHAR(1024) NOT NULL,
    argument_order       INT           NOT NULL,
    CONSTRAINT pk_additional_server_arguments PRIMARY KEY (additional_server_id, argument_order),
    CONSTRAINT fk_additional_server_arguments_server FOREIGN KEY (additional_server_id)
        REFERENCES additional_server (id) ON DELETE CASCADE
);

INSERT INTO permissions (code, description)
VALUES ('ADDITIONAL_SERVER_MANAGE', 'Create, edit and delete additional servers (can run programs on the host)'),
       ('ADDITIONAL_SERVER_LOGS_VIEW', 'View additional server log files');

INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, 'ADDITIONAL_SERVER_MANAGE' FROM roles r WHERE r.name = 'Admin';

INSERT INTO role_permissions (role_id, permission_code)
SELECT rp.role_id, 'ADDITIONAL_SERVER_LOGS_VIEW' FROM role_permissions rp WHERE rp.permission_code = 'SERVER_LOGS_VIEW';
