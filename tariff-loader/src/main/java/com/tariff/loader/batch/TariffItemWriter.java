package com.tariff.loader.batch;

import com.tariff.loader.model.TariffRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.ItemWriter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Date;
import java.util.List;

/**
 * High-performance ItemWriter using raw JDBC batch inserts.
 *
 * WHY JDBC instead of JPA?
 * ─────────────────────────
 * JPA (Hibernate) generates per-entity INSERT round-trips and identity column
 * lookups which are very slow at 2M records. Raw JDBC batchUpdate() sends all
 * records in a chunk as a single PreparedStatement batch — dramatically faster
 * on AS400 which has higher per-statement overhead than typical RDBMS.
 *
 * Throughput target: ~50,000–100,000 records/min depending on AS400 model/network.
 */
@Slf4j
@Component
public class TariffItemWriter implements ItemWriter<TariffRecord> {

    private final JdbcTemplate as400JdbcTemplate;
    private final String tableName;

    // ── SQL ───────────────────────────────────────────────────────────────────
    private static final String INSERT_SQL =
            "INSERT INTO %s " +
            "(COMMODITY_CODE, HS_CODE, DESCRIPTION, MEASURE_TYPE_ID, GEO_AREA_ID, " +
            " DUTY_EXPRESSION, VALIDITY_START, VALIDITY_END, REGULATION_REF, " +
            " REDUCTION_IND, QUOTA_ORDER_NO, ADDITIONAL_CODE, ORIGIN_COUNTRY, " +
            " UNIT_CODE, DUTY_AMOUNT, SOURCE_LINE_NO) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    public TariffItemWriter(
            @Qualifier("as400JdbcTemplate") JdbcTemplate as400JdbcTemplate,
            @Value("${loader.table.name}") String tableName) {
        this.as400JdbcTemplate = as400JdbcTemplate;
        this.tableName = tableName;
    }

    @Override
    public void write(List<? extends TariffRecord> items) throws Exception {
        String sql = String.format(INSERT_SQL, tableName);

        as400JdbcTemplate.batchUpdate(sql, items, items.size(), (ps, record) -> {
            ps.setString( 1,  trimTo(record.getCommodityCode(),     10));
            ps.setString( 2,  trimTo(record.getHsCode(),             8));
            ps.setString( 3,  trimTo(record.getDescription(),       100));
            ps.setString( 4,  trimTo(record.getMeasureTypeId(),       3));
            ps.setString( 5,  trimTo(record.getGeographicalAreaId(),  5));
            ps.setString( 6,  trimTo(record.getDutyExpression(),     15));
            ps.setDate  ( 7,  toSqlDate(record.getValidityStartDate()));
            ps.setDate  ( 8,  toSqlDate(record.getValidityEndDate()));
            ps.setString( 9,  trimTo(record.getRegulationRef(),      20));
            ps.setString(10,  trimTo(record.getReductionIndicator(),  2));
            ps.setString(11,  trimTo(record.getQuotaOrderNumber(),   15));
            ps.setString(12,  trimTo(record.getAdditionalCode(),     12));
            ps.setString(13,  trimTo(record.getOriginCountry(),      10));
            ps.setString(14,  trimTo(record.getUnitCode(),            5));

            if (record.getDutyAmount() != null) {
                ps.setBigDecimal(15, record.getDutyAmount());
            } else {
                ps.setNull(15, java.sql.Types.DECIMAL);
            }

            ps.setLong  (16,  record.getSourceLineNumber());
        });

        log.debug("Written {} records to {}", items.size(), tableName);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String trimTo(String value, int maxLength) {
        if (value == null) return null;
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    private Date toSqlDate(java.time.LocalDate localDate) {
        return localDate == null ? null : Date.valueOf(localDate);
    }
}
