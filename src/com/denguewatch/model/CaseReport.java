package com.denguewatch.model;

import java.time.LocalDateTime;

/**
 * Report of a suspected or confirmed dengue case (worth 3 risk points when verified).
 */
public class CaseReport extends Report {

    private static final long serialVersionUID = 1L;
    public static final int RISK_POINTS = 3;

    public CaseReport(String id,
                      String blockId,
                      String reporterId,
                      String locationDetails,
                      String description,
                      LocalDateTime createdAt) {
        super(id, blockId, reporterId, locationDetails, description, createdAt);
    }

    @Override
    public int getRiskPoints() {
        return RISK_POINTS;
    }

    @Override
    public ReportType getReportType() {
        return ReportType.CASE;
    }
}
