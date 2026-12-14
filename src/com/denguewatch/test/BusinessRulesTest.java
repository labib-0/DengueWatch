package com.denguewatch.test;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.City;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.CompositePlace;
import com.denguewatch.model.Country;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Place;
import com.denguewatch.model.Report;
import com.denguewatch.model.ReportType;
import com.denguewatch.model.Resident;
import com.denguewatch.model.TaskState;
import com.denguewatch.model.Zone;
import com.denguewatch.service.AuthService;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.ReportService;
import com.denguewatch.service.TaskService;
import com.denguewatch.storage.DataStore;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Standalone business-rule verification suite (plain Java main, no JUnit).
 * Uses only a temporary DataStore file and never touches data/denguewatch.dat.
 */
public class BusinessRulesTest {

    private static int failures = 0;

    private static void report(boolean condition, String description) {
        if (condition) {
            System.out.println("PASS: " + description);
        } else {
            System.out.println("FAIL: " + description);
            failures++;
        }
    }

    public static void main(String[] args) throws Exception {
        Path tempDir = Files.createTempDirectory("dw-business-rules");
        Path tempFile = tempDir.resolve("denguewatch.dat");

        try {
            DataStore store = DataStore.loadOrCreate(tempFile);
            AuthService auth = new AuthService(store);
            BlockService blocks = new BlockService(store);
            ReportService reports = new ReportService(store, blocks);
            TaskService tasks = new TaskService(store, blocks);

            Resident resA = auth.registerResident(
                    "Test Resident A", "testres_a", "1234", "01711-111222", "Mirpur");
            Resident resB = auth.registerResident(
                    "Test Resident B", "testres_b", "1234", "01711-333444", "Mirpur");
            Resident resC = auth.registerResident(
                    "Test Resident C", "testres_c", "1234", "01711-555666", "Mirpur");
            Officer officer = (Officer) auth.login("officer", "1234");
            Cleaner cleaner = (Cleaner) auth.login("cleaner", "1234");

            Block target = new Block("RULE-TEST-BLK", "RuleTestArea");
            blocks.findZoneByName("Mirpur").addChild(target);
            store.getBlocks().add(target);

            // 1. Score calculation & zero automatic color transitions on verify/advance
            Report site1 = reports.submitReport(resA, target.getId(), ReportType.BREEDING_SITE, "Lane 1", "Standing water bucket");
            reports.verifyReport(officer, site1.getId()); // 1 pt
            Report case1 = reports.submitReport(resA, target.getId(), ReportType.CASE, "Lane 2", "Confirmed dengue fever");
            reports.verifyReport(officer, case1.getId()); // 4 pts
            Report case2 = reports.submitReport(resB, target.getId(), ReportType.CASE, "Lane 3", "Second dengue fever case");
            reports.verifyReport(officer, case2.getId()); // 7 pts
            Report pendingCase = reports.submitReport(resC, target.getId(), ReportType.CASE, "Lane 4", "Suspected dengue case");
            Report toReject = reports.submitReport(resC, target.getId(), ReportType.BREEDING_SITE, "Lane 5", "Dry spill");
            reports.rejectReport(officer, toReject.getId(), "Could not verify");

            report(blocks.calculateScore(target) == 7
                            && target.getStatus() == BlockStatus.GREEN,
                    "Verifying 7 points updates risk score without automatically changing area color");
            reports.rejectReport(officer, pendingCase.getId(), "Duplicate report");

            // 2. Officer manual area color changes work anytime anywhere
            blocks.setBlockStatus(officer, target.getId(), BlockStatus.RED);
            report(target.getStatus() == BlockStatus.RED,
                    "Officer can set any area to RED manually at any time");

            // Advancing time past 14 days updates score window but never changes color automatically
            blocks.advanceClockDays(16);
            report(blocks.calculateScore(target) == 0 && target.getStatus() == BlockStatus.RED,
                    "Area keeps officer-set RED color even after reports age past 14 days");

            // 3. Cleaning checklist workflow + approval with NO 7-day wait
            CleaningTask task = tasks.assignTask(officer, target.getId(), cleaner.getId());

            boolean duplicateOpenBlocked = false;
            try {
                tasks.assignTask(officer, target.getId(), cleaner.getId());
            } catch (IllegalStateException ex) {
                duplicateOpenBlocked = true;
            }
            report(duplicateOpenBlocked, "One open cleaning task per area enforced");

            tasks.updateChecklist(cleaner, task.getId(), true, true, false);
            boolean incompleteBlocked = false;
            try {
                tasks.markTaskDone(cleaner, task.getId());
            } catch (IllegalStateException ex) {
                incompleteBlocked = true;
            }
            report(incompleteBlocked && task.getState() == TaskState.ASSIGNED,
                    "Incomplete checklist (2/3) cannot be marked DONE");

            tasks.updateChecklist(cleaner, task.getId(), true, true, true);
            tasks.markTaskDone(cleaner, task.getId());
            tasks.sendBackTask(officer, task.getId(), "Re-check backyard drain");
            report(task.getState() == TaskState.ASSIGNED && target.getStatus() == BlockStatus.RED,
                    "Sending task back returns DONE to ASSIGNED cleanly");

            tasks.updateChecklist(cleaner, task.getId(), true, true, true);
            tasks.markTaskDone(cleaner, task.getId());
            tasks.approveTask(officer, task.getId(), "Verified clean");
            report(task.getState() == TaskState.APPROVED && target.getStatus() == BlockStatus.RED,
                    "Approving cleaning task completes task without forcing automatic color or 7-day wait");

            // Officer can turn cleaned area straight to GREEN (or YELLOW) immediately with 0 days waiting
            blocks.setBlockStatus(officer, target.getId(), BlockStatus.GREEN);
            report(target.getStatus() == BlockStatus.GREEN,
                    "Officer turns cleaned area directly to GREEN anytime with no 7-day waiting");

            blocks.setBlockStatus(officer, target.getId(), BlockStatus.YELLOW);
            blocks.advanceClockDays(10);
            report(target.getStatus() == BlockStatus.YELLOW,
                    "YELLOW never flips automatically to GREEN after 7+ days; stays YELLOW until Officer changes it");

            // 4. Whole Zone manual color control + custom zone messages
            Zone badda = blocks.findZoneByName("Badda");
            blocks.setZoneStatus(officer, "Badda", BlockStatus.RED);
            boolean allBaddaRed = true;
            for (Block b : badda.collectBlocks()) {
                if (b.getStatus() != BlockStatus.RED) {
                    allBaddaRed = false;
                }
            }
            report(allBaddaRed && badda.getStatus() == BlockStatus.RED,
                    "Officer setting whole Zone color to RED updates every area in that zone");

            blocks.setZoneStatus(officer, "Badda", BlockStatus.GREEN);
            boolean allBaddaGreen = true;
            for (Block b : badda.collectBlocks()) {
                if (b.getStatus() != BlockStatus.GREEN) {
                    allBaddaGreen = false;
                }
            }
            report(allBaddaGreen && badda.getStatus() == BlockStatus.GREEN,
                    "Officer setting whole Zone color to GREEN updates every area in that zone immediately");

            blocks.sendZoneMessage(officer, "Badda", "Fogging van visiting Badda main lanes tomorrow at 9 AM");
            report(badda.hasOfficerMessage()
                            && badda.getOfficerMessage().contains("Fogging van visiting Badda"),
                    "Officer can send a custom message to any zone");
            blocks.clearZoneMessage(officer, "Badda");
            report(!badda.hasOfficerMessage(),
                    "Officer can clear custom zone message cleanly");

            // 5. 24-hour per-type per-block report limit (rejected excluded)
            Report freshCase = reports.submitReport(resB, target.getId(), ReportType.CASE, "Road 8", "High fever case");
            report(freshCase != null, "Resident submits first dengue case report for area");

            boolean blockedSameTypeSameDay = false;
            try {
                reports.submitReport(resB, target.getId(), ReportType.CASE, "Road 8", "Duplicate case same day");
            } catch (IllegalStateException ex) {
                blockedSameTypeSameDay = true;
            }
            report(blockedSameTypeSameDay, "24-hour same-type limit blocks second CaseReport for same block");

            Report freshSite = reports.submitReport(resB, target.getId(), ReportType.BREEDING_SITE, "Road 8", "Open pot in yard");
            report(freshSite != null, "Resident can submit BreedingSiteReport within same 24h window");

            blocks.advanceClockDays(1);
            Report nextDayCase = reports.submitReport(resB, target.getId(), ReportType.CASE, "Road 8", "Another case after 24h");
            report(nextDayCase != null, "Same report type is allowed again once 24 hours pass");

            Block rejBlock = blocks.requireBlock("Mirpur-6");
            Report rejectedSubmission = reports.submitReport(resA, rejBlock.getId(), ReportType.CASE, "Road 2", "Fever report with typo");
            reports.rejectReport(officer, rejectedSubmission.getId(), "Incomplete street details");
            report(reports.canResidentSubmit(resA.getId(), rejBlock.getId(), ReportType.CASE),
                    "Rejected report does not block 24-hour submission limit");
            Report resubmitted = reports.submitReport(resA, rejBlock.getId(), ReportType.CASE, "Road 2 House 9", "Corrected fever case");
            report(resubmitted != null, "Resident can resubmit same type immediately after previous report is rejected");

            // 6. Honest 14-day counts vs cleaning cut-off score isolation
            Block honestBlock = blocks.requireBlock("Mirpur-2");
            Report hb1 = reports.submitReport(resA, honestBlock.getId(), ReportType.CASE, "Block A", "Verified case 1");
            Report hb2 = reports.submitReport(resB, honestBlock.getId(), ReportType.CASE, "Block B", "Verified case 2");
            reports.verifyReport(officer, hb1.getId());
            reports.verifyReport(officer, hb2.getId());
            CleaningTask hbTask = tasks.assignTask(officer, honestBlock.getId(), cleaner.getId());
            tasks.updateChecklist(cleaner, hbTask.getId(), true, true, true);
            tasks.markTaskDone(cleaner, hbTask.getId());
            tasks.approveTask(officer, hbTask.getId(), "Sprayed");
            blocks.setBlockStatus(officer, honestBlock.getId(), BlockStatus.GREEN);
            report(honestBlock.getStatus() == BlockStatus.GREEN
                            && blocks.calculateScore(honestBlock) == 0
                            && blocks.countRecentVerifiedCases(honestBlock) == 2,
                    "After cleanup and turning GREEN, score is 0 while last-14-day verified case count stays 2");

            verifySeededDemoAndDesign(tempDir.resolve("demo-verify.dat"));
        } finally {
            deleteRecursively(tempDir);
        }

        if (failures > 0) {
            System.out.println("BUSINESS RULES TEST FAILED (" + failures + " failure(s))");
            System.exit(1);
        }
        System.out.println("ALL BUSINESS RULES PASSED");
    }

    private static void verifySeededDemoAndDesign(Path demoFile) {
        DataStore demo = DataStore.loadOrCreate(demoFile);
        AuthService auth = new AuthService(demo);
        BlockService blocks = new BlockService(demo);
        ReportService reports = new ReportService(demo, blocks);
        TaskService tasks = new TaskService(demo, blocks);

        Officer officer = (Officer) auth.login("officer", "1234");
        Cleaner cleaner = (Cleaner) auth.login("cleaner", "1234");
        Resident resident = (Resident) auth.login("resident", "1234");

        int totalAreas = blocks.getAllBlocks().size();
        int totalReports = reports.getAllReports().size();
        int pendingCount = reports.getPendingReports().size();
        report(totalAreas == 48 && totalReports == 40 && pendingCount == 4,
                "Seed data keeps 48 areas with 40 reports and 4 pending (got areas="
                        + totalAreas + ", reports=" + totalReports + ", pending=" + pendingCount + ")");

        Block mirpur10 = blocks.requireBlock("Mirpur-10");
        Block mirpur1 = blocks.requireBlock("Mirpur-1");
        Block dhanmondi27 = blocks.requireBlock("Dhanmondi-27");
        Block farmgate = blocks.requireBlock("Farmgate");
        Block kazipara = blocks.requireBlock("Kazipara");
        Block banani = blocks.requireBlock("Banani");

        report(mirpur10.getStatus() == BlockStatus.RED && tasks.findOpenTaskForBlock("Mirpur-10") == null,
                "Seed: Mirpur-10 is RED and waiting for a cleaner");
        CleaningTask dhanTask = tasks.findOpenTaskForBlock("Dhanmondi-27");
        report(dhanmondi27.getStatus() == BlockStatus.RED
                        && dhanTask != null && dhanTask.getState() == TaskState.DONE,
                "Seed: Dhanmondi-27 is RED with DONE task waiting for approval");
        report(kazipara.getStatus() == BlockStatus.YELLOW && banani.getStatus() == BlockStatus.YELLOW
                        && mirpur1.getStatus() == BlockStatus.GREEN
                        && (blocks.countRecentVerifiedCases(mirpur1) + blocks.countRecentVerifiedBreedingSites(mirpur1)) > 0
                        && blocks.findZoneByName("Mirpur").hasOfficerMessage(),
                "Seed: Yellow areas, alert Green Mirpur-1, and sample custom zone notice initialized");

        // Manual Officer demo actions + persistence
        blocks.setBlockStatus(officer, "Farmgate", BlockStatus.RED);
        report(farmgate.getStatus() == BlockStatus.RED,
                "Demo step: Officer can set Farmgate RED manually anytime");

        tasks.approveTask(officer, dhanTask.getId(), "Approved in demo check");
        blocks.setBlockStatus(officer, "Dhanmondi-27", BlockStatus.GREEN);
        report(dhanmondi27.getStatus() == BlockStatus.GREEN,
                "Demo step: Approving Dhanmondi-27 then turning it directly GREEN works without waiting 7 days");

        blocks.sendZoneMessage(officer, "Uttara", "Fogging schedule updated for Sector 7 today");
        CleaningTask mirpurTask = tasks.assignTask(officer, "Mirpur-10", cleaner.getId());
        tasks.updateChecklist(cleaner, mirpurTask.getId(), true, true, true);
        tasks.markTaskDone(cleaner, mirpurTask.getId());
        tasks.approveTask(officer, mirpurTask.getId(), "Mirpur-10 sprayed");
        blocks.setBlockStatus(officer, "Mirpur-10", BlockStatus.GREEN);

        DataStore reloaded = DataStore.loadOrCreate(demoFile);
        BlockService reloadedBlocks = new BlockService(reloaded);
        report(reloadedBlocks.requireBlock("Mirpur-10").getStatus() == BlockStatus.GREEN
                        && reloadedBlocks.findZoneByName("Uttara").getOfficerMessage().contains("Sector 7"),
                "Persistence: Manual color changes and custom zone messages survive reload");

        // Reset demo data restores initial state and clock 0
        blocks.resetDemoData();
        report(demo.getClock().getOffsetDays() == 0
                        && blocks.requireBlock("Mirpur-10").getStatus() == BlockStatus.RED
                        && blocks.requireBlock("Farmgate").getStatus() == BlockStatus.GREEN
                        && !blocks.findZoneByName("Uttara").hasOfficerMessage()
                        && tasks.findOpenTaskForBlock("Dhanmondi-27").getState() == TaskState.DONE,
                "Demo step: Reset demo data restores statuses, notices, tasks, and +0 day clock");

        // Structural, security & storage checks
        boolean blockHasAddChild;
        try {
            Block.class.getMethod("addChild", Place.class);
            blockHasAddChild = true;
        } catch (NoSuchMethodException expected) {
            blockHasAddChild = false;
        }
        report(!blockHasAddChild
                        && CompositePlace.class.isAssignableFrom(Country.class)
                        && CompositePlace.class.isAssignableFrom(City.class)
                        && CompositePlace.class.isAssignableFrom(Zone.class)
                        && !CompositePlace.class.isAssignableFrom(Block.class),
                "Design: CompositePlace holds Country/City/Zone while Block has no addChild method");

        Resident reloadedRes = (Resident) auth.login("resident", "1234");
        boolean wrongPasswordRejected = false;
        try {
            auth.login("resident", "wrong-pass");
        } catch (IllegalArgumentException expected) {
            wrongPasswordRejected = true;
        }
        report(reloadedRes.checkPassword("1234") && wrongPasswordRejected,
                "Security: Salted SHA-256 authentication accepts valid password and rejects wrong password");

        // Confirm ReportService still accepts ReportType submission for My current location cleanly
        Report r = reports.submitReport(resident, resident.getMyAreaBlockId(),
                ReportType.CASE, "Road 5", "Confirmed fever case");
        report(r != null && r.getBlockId().equals(resident.getMyAreaBlockId()),
                "Resident can submit report for their My current location area");
    }

    private static void deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted((a, b) -> b.compareTo(a))
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (Exception ignored) {
                        }
                    });
        } catch (Exception ignored) {
        }
    }
}
