package com.tariff.loader.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Represents one parsed record from the flat file.
 *
 * ──────────────────────────────────────────────────────────────────────────
 *  FIELD MAP — adjust start/end positions to match YOUR file layout.
 *  Each field is parsed by TariffRecordFieldSetMapper using substring().
 *
 *  POS  LEN  FIELD
 *  0    10   commodityCode
 *  10   8    hsCode
 *  18   100  description
 *  118  3    measureTypeId
 *  121  5    geographicalAreaId
 *  126  15   dutyExpression
 *  141  10   validityStartDate  (YYYY-MM-DD)
 *  151  10   validityEndDate    (YYYY-MM-DD)
 *  161  20   regulationRef
 *  181  2    reductionIndicator
 *  183  15   quotaOrderNumber
 *  198  12   additionalCode
 *  210  10   originCountry
 *  220  5    unitCode
 *  225  10   dutyAmount         (numeric)
 *  235  65   spare / reserved
 *  ────────────────────────────────────────────────────────── total: 300
 * ──────────────────────────────────────────────────────────────────────────
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "TARICDATA")   // AS400 table name — override via loader.table.name if needed
public class TariffRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE,
                    generator = "taric_seq")
    @SequenceGenerator(name = "taric_seq",
                       sequenceName = "TARIC_SEQ",
                       allocationSize = 1000)   // Fetch 1000 IDs at once → reduces round-trips
    private Long id;

    @Column(name = "COMMODITY_CODE", length = 10, nullable = false)
    private String commodityCode;

    @Column(name = "HS_CODE", length = 8)
    private String hsCode;

    @Column(name = "DESCRIPTION", length = 100)
    private String description;

    @Column(name = "MEASURE_TYPE_ID", length = 3)
    private String measureTypeId;

    @Column(name = "GEO_AREA_ID", length = 5)
    private String geographicalAreaId;

    @Column(name = "DUTY_EXPRESSION", length = 15)
    private String dutyExpression;

    @Column(name = "VALIDITY_START")
    private LocalDate validityStartDate;

    @Column(name = "VALIDITY_END")
    private LocalDate validityEndDate;

    @Column(name = "REGULATION_REF", length = 20)
    private String regulationRef;

    @Column(name = "REDUCTION_IND", length = 2)
    private String reductionIndicator;

    @Column(name = "QUOTA_ORDER_NO", length = 15)
    private String quotaOrderNumber;

    @Column(name = "ADDITIONAL_CODE", length = 12)
    private String additionalCode;

    @Column(name = "ORIGIN_COUNTRY", length = 10)
    private String originCountry;

    @Column(name = "UNIT_CODE", length = 5)
    private String unitCode;

    @Column(name = "DUTY_AMOUNT", precision = 12, scale = 4)
    private BigDecimal dutyAmount;

    @Column(name = "SOURCE_LINE_NO")
    private Long sourceLineNumber;   // For traceability back to original file line
}
