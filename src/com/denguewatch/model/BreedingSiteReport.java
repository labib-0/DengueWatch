package com.denguewatch.model;

import java.time.LocalDateTime;

/**
 * Report of a potential mosquito breeding site such as standing water
 * (worth 1 risk point when verified).
 */
public class BreedingSiteReport extends Report {

    private static final long serialVersionUID = 1L;
    public static final int RISK_POINTS = 1;

    public BreedingSiteReport(String id,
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
        return ReportType.BREEDING_SITE;
    }
}
