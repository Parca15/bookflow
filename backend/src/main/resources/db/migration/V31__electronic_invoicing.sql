-- Facturación electrónica DIAN por empresa (cada negocio factura con su propio NIT).
-- El proveedor (MATIAS API, Factus, ...) se elige con einvoice.provider; aquí va lo que es
-- propio de cada negocio: su cuenta en el proveedor, la resolución de numeración y el IVA.
CREATE TABLE company_einvoice_settings (
    company_id          BIGINT        PRIMARY KEY,
    enabled             BOOLEAN       NOT NULL DEFAULT FALSE,
    provider            VARCHAR(20)   NOT NULL DEFAULT 'NONE',
    document_kind       VARCHAR(20)   NOT NULL DEFAULT 'INVOICE',
    -- Identificador del negocio dentro de la cuenta de Bookflow en el proveedor
    -- (en MATIAS API, el client_uuid de la sub-cuenta). No es una contraseña.
    provider_account_id VARCHAR(80),
    resolution_number   VARCHAR(40),
    prefix              VARCHAR(10),
    range_from          BIGINT,
    range_to            BIGINT,
    next_number         BIGINT,
    resolution_valid_to DATE,
    vat_responsible     BOOLEAN       NOT NULL DEFAULT FALSE,
    vat_rate            NUMERIC(5, 2) NOT NULL DEFAULT 19.00,
    send_email          BOOLEAN       NOT NULL DEFAULT TRUE,
    pos_terminal        VARCHAR(40),
    updated_at          TIMESTAMP     NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_einvoice_settings_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT ck_einvoice_vat_rate CHECK (vat_rate >= 0 AND vat_rate <= 100),
    CONSTRAINT ck_einvoice_range CHECK (range_from IS NULL OR range_to IS NULL OR range_from <= range_to)
);

-- Resultado de la emisión electrónica de cada factura.
ALTER TABLE invoices
    ADD COLUMN einvoice_status      VARCHAR(20) NOT NULL DEFAULT 'NOT_SENT',
    ADD COLUMN einvoice_provider    VARCHAR(20),
    ADD COLUMN einvoice_kind        VARCHAR(20),
    ADD COLUMN einvoice_number      VARCHAR(30),
    ADD COLUMN einvoice_key         VARCHAR(120),
    ADD COLUMN einvoice_qr          TEXT,
    ADD COLUMN einvoice_pdf_url     VARCHAR(500),
    ADD COLUMN einvoice_message     VARCHAR(1000),
    ADD COLUMN einvoice_sent_at     TIMESTAMP,
    ADD COLUMN einvoice_company_id  BIGINT,
    -- Un mismo consecutivo DIAN no se puede usar dos veces dentro de la misma empresa.
    ADD CONSTRAINT uk_invoice_einvoice_number UNIQUE (einvoice_company_id, einvoice_number);
