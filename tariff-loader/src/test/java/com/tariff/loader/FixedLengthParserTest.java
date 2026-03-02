package com.tariff.loader;

import com.tariff.loader.batch.TariffLineMapper;
import com.tariff.loader.model.TariffRecord;
import com.tariff.loader.util.FixedLengthParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FixedLengthParserTest {

    @Test
    void testParsesFieldsCorrectly() {
        // Build a 300-char test line matching the field layout in TariffLineMapper
        // POS 0-9:   commodityCode (10 chars)
        // POS 10-17: hsCode        (8 chars)
        // POS 18-117: description  (100 chars)
        String line = String.format(
            "%-10s%-8s%-100s%-3s%-5s%-15s%-10s%-10s%-20s%-2s%-15s%-12s%-10s%-5s%-10s%-65s",
            "0101210000",         // commodityCode
            "01012100",           // hsCode
            "Pure-bred breeding animals", // description
            "103",                // measureTypeId
            "ERGA ",              // geoAreaId
            "12.00 %       ",     // dutyExpression
            "2024-01-01",         // validityStart
            "2024-12-31",         // validityEnd
            "REG/2024/001",       // regulationRef
            "  ",                 // reductionInd
            "              ",     // quotaOrderNo
            "           ",        // additionalCode
            "          ",         // originCountry
            "     ",              // unitCode
            "12.0000   ",         // dutyAmount
            ""                    // spare
        );

        FixedLengthParser parser = FixedLengthParser.builder()
                .field("commodityCode",    0,  10)
                .field("hsCode",          10,   8)
                .field("description",     18, 100)
                .field("measureTypeId",  118,   3)
                .field("geoAreaId",      121,   5)
                .field("dutyExpression", 126,  15)
                .build();

        Map<String, String> fields = parser.parse(line);

        assertEquals("0101210000",             fields.get("commodityCode"));
        assertEquals("01012100",               fields.get("hsCode"));
        assertEquals("Pure-bred breeding animals", fields.get("description"));
        assertEquals("103",                    fields.get("measureTypeId"));
        assertEquals("ERGA",                   fields.get("geoAreaId"));
        assertEquals("12.00 %",                fields.get("dutyExpression"));
    }

    @Test
    void testHandlesShortLine() {
        // Should not throw even if line is shorter than expected
        FixedLengthParser parser = FixedLengthParser.builder()
                .field("f1",  0, 10)
                .field("f2", 10, 10)
                .build();
        Map<String, String> result = parser.parse("ABC");
        assertEquals("ABC", result.get("f1"));
        assertEquals("",    result.get("f2"));
    }

    @Test
    void testLineMapper() throws Exception {
        TariffLineMapper mapper = new TariffLineMapper();
        String line = String.format("%-300s", "0101210000");
        TariffRecord record = mapper.mapLine(line, 1);
        assertNotNull(record);
        assertEquals("0101210000", record.getCommodityCode());
        assertEquals(1L, record.getSourceLineNumber());
    }
}
