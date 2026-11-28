CREATE TABLE partner_availability (
    partner_id VARCHAR(64) PRIMARY KEY,
    status VARCHAR(20) NOT NULL,
    active_order_id VARCHAR(64) NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_partner_status (status)
);

CREATE TABLE delivery_assignments (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    partner_id VARCHAR(64) NOT NULL,
    assignment_status VARCHAR(25) NOT NULL,
    distance_km DOUBLE NULL,
    expires_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_assignment_partner FOREIGN KEY (partner_id) REFERENCES partner_availability (partner_id),
    INDEX idx_assignments_order (order_id),
    INDEX idx_assignments_status_expires (assignment_status, expires_at)
);
