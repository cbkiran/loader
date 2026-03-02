package com.tariff.loader.batch;

import com.tariff.loader.model.TariffRecord;
import com.tariff.loader.util.FixedLengthParser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.item.file.LineMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * Maps a single raw flat-file line → TariffRecord.
 *
 * ─────────────────────────────────────────────────────────────────────────────
 *  CUSTOMISE YOUR FIELD MAP HERE.
 *  Change the start positions and lengths to match your actual file layout.
 *  The total of all fields should equal loader.file.line-length in application.yml
 * ─────────────────────────────────────────────────────────────────────────────
 */
@Slf4j
@Component
public class TariffLineMapper implements LineMapper<TariffRecord> {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // ── Define your field layout here ────────────────────────────────────────
    private static final FixedLengthParser PARSER = FixedLengthParser.builder()
            .field("commodityCode",     0,  10)
            .field("hsCode",           10,   8)
            .field("description",      18, 100)
            .field("measureTypeId",   118,   3)
            .field("geoAreaId",       121,   5)
            .field("dutyExpression",  126,  15)
            .field("validityStart",   141,  10)  // YYYY-MM-DD
            .field("validityEnd",     151,  10)  // YYYY-MM-DD
            .field("regulationRef",   161,  20)
            .field("reductionInd",    181,   2)
            .field("quotaOrderNo",    183,  15)
            .field("additionalCode",  198,  12)
            .field("originCountry",   210,  10)
            .field("unitCode",        220,   5)
            .field("dutyAmount",      225,  10)
            // spare:                 235,  65
            .build();
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    public TariffRecord mapLine(String line, int lineNumber) {
        Map<String, String> f = PARSER.parse(line);

        return TariffRecord.builder()
                .commodityCode    (f.get("commodityCode"))
                .hsCode           (f.get("hsCode"))
                .description      (f.get("description"))
                .measureTypeId    (f.get("measureTypeId"))
                .geographicalAreaId(f.get("geoAreaId"))
                .dutyExpression   (f.get("dutyExpression"))
                .validityStartDate(parseDate(f.get("validityStart"), lineNumber))
                .validityEndDate  (parseDate(f.get("validityEnd"),   lineNumber))
                .regulationRef    (f.get("regulationRef"))
                .reductionIndicator(f.get("reductionInd"))
                .quotaOrderNumber (f.get("quotaOrderNo"))
                .additionalCode   (f.get("additionalCode"))
                .originCountry    (f.get("originCountry"))
                .unitCode         (f.get("unitCode"))
                .dutyAmount       (parseDecimal(f.get("dutyAmount"), lineNumber))
                .sourceLineNumber ((long) lineNumber)
                .build();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private LocalDate parseDate(String value, int lineNumber) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim(), DATE_FMT);
        } catch (DateTimeParseException e) {
            log.warn("Line {}: unparseable date '{}', storing null", lineNumber, value);
            return null;
        }
    }

    private BigDecimal parseDecimal(String value, int lineNumber) {
        if (value == null || value.isBlank()) return null;
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            log.warn("Line {}: unparseable decimal '{}', storing null", lineNumber, value);
            return null;
        }
    }
}
