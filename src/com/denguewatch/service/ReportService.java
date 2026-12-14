package com.denguewatch.service;

import com.denguewatch.model.Block;
import com.denguewatch.model.BreedingSiteReport;
import com.denguewatch.model.CaseReport;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Report;
import com.denguewatch.model.ReportState;
import com.denguewatch.model.ReportType;
import com.denguewatch.model.Resident;
import com.denguewatch.storage.DataStore;
import com.denguewatch.util.Validator;
import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Handles report submission (with 24-hour per-type per-block rate limiting)
 * and officer verification/rejection workflow.
 */
public class ReportService {

    public static final int COOLDOWN_HOURS = 24;

    private final DataStore store;
    private final BlockService blockService;

    public ReportService(DataStore store, BlockService blockService) {
        this.store = store;
        this.blockService = blockService;
    }

    /**
     * Checks whether the resident can submit a report of the given type for the target block
     * without violating the 1-report-per-type-per-block-per-24-hours rule.
     */
    public boolean canResidentSubmit(String residentId, String blockId, ReportType reportType) {
        if (reportType == null) {
            throw new IllegalArgumentException("Report type is required.");
        }
        LocalDateTime now = store.getClock().now();
        LocalDateTime cutoff = now.minusHours(COOLDOWN_HOURS);

        for (Report report : store.getReports()) {
            if (report.getState() == ReportState.REJECTED) {
                continue;
            }
            if (!report.getReporterId().equals(residentId)) {
                continue;
            }
            if (!report.getBlockId().equals(blockId)) {
                continue;
            }
            if (report.getReportType() != reportType) {
                continue;
            }
            if (report.getCreatedAt().isAfter(cutoff)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Submits a new PENDING report on behalf of a resident and saves.
     */
    public Report submitReport(Resident resident,
                               String blockId,
                               ReportType reportType,
                               String locationDetails,
                               String description) {
        if (resident == null) {
            throw new IllegalArgumentException("Only logged-in residents can submit reports.");
        }
        if (reportType == null) {
            throw new IllegalArgumentException("Report type is required.");
        }
        Block block = blockService.requireBlock(blockId);
        if (!Validator.isValidDescription(description)) {
            throw new IllegalArgumentException(
                    "Please enter a description (at least 5 characters).");
        }
        if (!canResidentSubmit(resident.getId(), block.getId(), reportType)) {
            throw new IllegalStateException(
                    "Limit reached: you can submit at most one " + reportType.getDisplayName()
                    + " report for " + block.getName() + " every 24 hours.");
        }

        LocalDateTime now = store.getClock().now();
        String safeLocation = locationDetails == null ? "" : locationDetails.trim();
        Report report = reportType == ReportType.CASE
                ? new CaseReport(store.nextReportId(), block.getId(), resident.getId(),
                        safeLocation, description.trim(), now)
                : new BreedingSiteReport(store.nextReportId(), block.getId(), resident.getId(),
                        safeLocation, description.trim(), now);

        store.getReports().add(report);
        store.save();
        return report;
    }

    /**
     * Verifies a pending report without changing area or zone color automatically.
     * The officer controls area/zone status colors directly.
     */
    public void verifyReport(Officer officer, String reportId) {
        if (officer == null) {
            throw new IllegalArgumentException("Officer is required to verify reports.");
        }
        Report report = requireReport(reportId);
        report.verify(officer.getId(), store.getClock().now());
        store.save();
    }

    /**
     * Rejects a pending report (rejected reports never affect block scores).
     */
    public void rejectReport(Officer officer, String reportId, String note) {
        if (officer == null) {
            throw new IllegalArgumentException("Officer is required to reject reports.");
        }
        Report report = requireReport(reportId);
        report.reject(officer.getId(), store.getClock().now(), note);
        store.save();
    }

    public ArrayList<Report> getPendingReports() {
        ArrayList<Report> pending = new ArrayList<>();
        for (Report report : store.getReports()) {
            if (report.getState() == ReportState.PENDING) {
                pending.add(report);
            }
        }
        return pending;
    }

    public ArrayList<Report> getReportsByResident(String residentId) {
        ArrayList<Report> list = new ArrayList<>();
        for (Report report : store.getReports()) {
            if (report.getReporterId().equals(residentId)) {
                list.add(report);
            }
        }
        return list;
    }

    public ArrayList<Report> getAllReports() {
        return store.getReports();
    }

    public Report findReportById(String reportId) {
        if (reportId == null) {
            return null;
        }
        for (Report report : store.getReports()) {
            if (report.getId().equals(reportId)) {
                return report;
            }
        }
        return null;
    }

    private Report requireReport(String reportId) {
        Report report = findReportById(reportId);
        if (report == null) {
            throw new IllegalArgumentException("Report not found: " + reportId);
        }
        return report;
    }
}
