-- IdP group names must match exactly: with the default accent/case-insensitive collation, an IdP group
-- named "ADMINS" or "ádmins" would match a role linked to "admins". utf8mb4_0900_bin is binary and NO PAD
-- (utf8mb4_bin would still ignore trailing spaces, so "admins " would match).
ALTER TABLE role_idp_groups MODIFY group_name VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL;
