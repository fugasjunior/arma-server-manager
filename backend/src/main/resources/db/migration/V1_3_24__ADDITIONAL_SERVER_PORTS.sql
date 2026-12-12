-- Ports an additional server uses, so starting it can be refused while another server holds one of them.
CREATE TABLE additional_server_ports
(
    additional_server_id BIGINT NOT NULL,
    port                 INT    NOT NULL,
    port_order           INT    NOT NULL,
    CONSTRAINT pk_additional_server_ports PRIMARY KEY (additional_server_id, port_order),
    CONSTRAINT fk_additional_server_ports_server FOREIGN KEY (additional_server_id)
        REFERENCES additional_server (id) ON DELETE CASCADE
);
