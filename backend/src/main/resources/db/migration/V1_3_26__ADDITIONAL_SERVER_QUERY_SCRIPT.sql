-- Additional servers can be queried with a status script: the file name of a script in the status-queries directory.
ALTER TABLE additional_server ADD COLUMN query_script VARCHAR(255) NULL;
