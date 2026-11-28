ALTER TABLE users ADD COLUMN auth_source VARCHAR(16) NOT NULL DEFAULT 'LOCAL';
ALTER TABLE users ADD COLUMN external_issuer VARCHAR(255) NULL;
ALTER TABLE users ADD COLUMN external_subject VARCHAR(255) NULL;
ALTER TABLE users MODIFY password_hash VARCHAR(255) NULL;
ALTER TABLE users ADD UNIQUE KEY uq_users_external_identity (external_issuer, external_subject);

CREATE TABLE role_idp_groups (
    role_id    BIGINT       NOT NULL,
    group_name VARCHAR(255) NOT NULL,
    PRIMARY KEY (role_id, group_name),
    CONSTRAINT fk_role_idp_groups_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE
);
