-- ============================================================
--  AS400 / IBM DB2 DDL — TARICDATA table
--  Run this once on your AS400 BEFORE the first batch load.
--
--  Adjust TARLIB to your actual library name.
-- ============================================================

-- Create library / schema if it doesn't exist
-- CREATE SCHEMA TARLIB;

CREATE TABLE TARLIB.TARICDATA (
    ID               BIGINT        NOT NULL GENERATED ALWAYS AS IDENTITY
                                   (START WITH 1 INCREMENT BY 1),
    COMMODITY_CODE   CHAR(10)      NOT NULL,
    HS_CODE          CHAR(8),
    DESCRIPTION      VARCHAR(100),
    MEASURE_TYPE_ID  CHAR(3),
    GEO_AREA_ID      CHAR(5),
    DUTY_EXPRESSION  VARCHAR(15),
    VALIDITY_START   DATE,
    VALIDITY_END     DATE,
    REGULATION_REF   VARCHAR(20),
    REDUCTION_IND    CHAR(2),
    QUOTA_ORDER_NO   CHAR(15),
    ADDITIONAL_CODE  CHAR(12),
    ORIGIN_COUNTRY   CHAR(10),
    UNIT_CODE        CHAR(5),
    DUTY_AMOUNT      DECIMAL(12, 4),
    SOURCE_LINE_NO   BIGINT,
    LOAD_TIMESTAMP   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT PK_TARICDATA PRIMARY KEY (ID)
);

-- ── Indexes for clearance application lookups ─────────────────────────────────
-- Primary lookup: by commodity code
CREATE INDEX TARLIB.IDX_TARIC_COMM
    ON TARLIB.TARICDATA (COMMODITY_CODE);

-- Duty lookups by code + measure type
CREATE INDEX TARLIB.IDX_TARIC_COMM_MTYPE
    ON TARLIB.TARICDATA (COMMODITY_CODE, MEASURE_TYPE_ID);

-- Geographical / origin filtering
CREATE INDEX TARLIB.IDX_TARIC_GEO
    ON TARLIB.TARICDATA (GEO_AREA_ID);

-- Validity date range queries
CREATE INDEX TARLIB.IDX_TARIC_VALIDITY
    ON TARLIB.TARICDATA (VALIDITY_START, VALIDITY_END);

-- ── Optional: Truncate before reload ─────────────────────────────────────────
-- TRUNCATE TABLE TARLIB.TARICDATA;

-- ── Verify ────────────────────────────────────────────────────────────────────
-- SELECT COUNT(*) FROM TARLIB.TARICDATA;
