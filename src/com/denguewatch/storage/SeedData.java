package com.denguewatch.storage;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.BreedingSiteReport;
import com.denguewatch.model.CaseReport;
import com.denguewatch.model.City;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.Country;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Resident;
import com.denguewatch.model.Zone;
import java.time.LocalDateTime;

/**
 * Populates demo data on first run or reset:
 * - Place hierarchy: Bangladesh -> Dhaka -> 8 Zones -> 48 Dhaka areas
 * - 8 Dhaka resident accounts, 1 City Corporation Officer, 2 Cleaning Crews
 * - 40 reports total (at most 4 pending), all timestamped relative to store clock now():
 *   * Mirpur-10 RED, waiting for a cleaner
 *   * Dhanmondi-27 RED, DONE cleaning task waiting for officer approval
 *   * Rampura RED, ASSIGNED cleaning task in progress
 *   * Farmgate & Uttara Sector 7 turn RED when their pending CaseReport is verified
 *   * Kazipara, Banani, Motijheel YELLOW (watching for 7 days)
 *   * Representative GREEN areas (both "A few reports, stay alert" and "No major reports")
 */
public final class SeedData {

    private SeedData() {
    }

    public static void populate(DataStore store) {
        LocalDateTime now = store.getClock().now();

        Country bangladesh = buildPlaceHierarchy();
        store.setRootCountry(bangladesh);

        // Main demo accounts
        Resident resident = new Resident(
                store.nextUserId(), "Nadia Rahman", "resident", "1234",
                "01711-111111", "Road 5, Mirpur-10");
        resident.setMyAreaBlockId("Mirpur-10");

        Officer officer = new Officer(
                store.nextUserId(), "Tariq Mahmud", "officer", "1234",
                "01711-222222", "City Corporation Officer");

        Cleaner cleaner = new Cleaner(
                store.nextUserId(), "Kamal Hossain", "cleaner", "1234",
                "01711-333333", "Team Alpha");

        // Extra Dhaka community residents and second cleaning crew
        Resident r2 = new Resident(
                store.nextUserId(), "Arif Chowdhury", "arif", "1234",
                "01812-445566", "Road 9/A, Dhanmondi");
        r2.setMyAreaBlockId("Dhanmondi-27");

        Resident r3 = new Resident(
                store.nextUserId(), "Farhana Yasmin", "farhana", "1234",
                "01911-778899", "Sector 7, Uttara");
        r3.setMyAreaBlockId("Uttara Sector 7");

        Resident r4 = new Resident(
                store.nextUserId(), "Mahmudul Hasan", "mahmud", "1234",
                "01715-223344", "Lane 3, Banani");
        r4.setMyAreaBlockId("Banani");

        Resident r5 = new Resident(
                store.nextUserId(), "Sadia Afrin", "sadia", "1234",
                "01618-556677", "North Badda Link Road");
        r5.setMyAreaBlockId("North Badda");

        Resident r6 = new Resident(
                store.nextUserId(), "Tanvir Ahmed", "tanvir", "1234",
                "01819-667788", "Tajmahal Road, Mohammadpur");
        r6.setMyAreaBlockId("Mohammadpur");

        Resident r7 = new Resident(
                store.nextUserId(), "Nusrat Jahan", "nusrat", "1234",
                "01714-889900", "Indira Road, Farmgate");
        r7.setMyAreaBlockId("Farmgate");

        Resident r8 = new Resident(
                store.nextUserId(), "Imran Kabir", "imran", "1234",
                "01914-332211", "Arambagh, Motijheel");
        r8.setMyAreaBlockId("Motijheel");

        Cleaner cleaner2 = new Cleaner(
                store.nextUserId(), "Rafiqul Islam", "cleaner2", "1234",
                "01611-334455", "Team Beta");

        store.getUsers().add(resident);
        store.getUsers().add(officer);
        store.getUsers().add(cleaner);
        store.getUsers().add(r2);
        store.getUsers().add(r3);
        store.getUsers().add(r4);
        store.getUsers().add(r5);
        store.getUsers().add(r6);
        store.getUsers().add(r7);
        store.getUsers().add(r8);
        store.getUsers().add(cleaner2);

        String off = officer.getId();
        String c1 = cleaner.getId();
        String c2 = cleaner2.getId();
        String[] res = {
            resident.getId(), r2.getId(), r3.getId(), r4.getId(),
            r5.getId(), r6.getId(), r7.getId(), r8.getId()
        };

        // 1. Key pending demo reports (placed first so Officer sees them immediately — 4 pending total)
        // Farmgate currently has 4 verified points (GREEN); verifying this case raises it to 7 (RED)
        addVerifiedCase(store, "Farmgate", res[6], off, "Farmgate Indira Road",
                "Verified dengue fever case", now.minusDays(4), now.minusDays(3));
        addVerifiedBreeding(store, "Farmgate", res[0], off, "Khamarbari Road",
                "Standing water in broken flower pots", now.minusDays(2), now.minusDays(1));
        addPendingCase(store, "Farmgate", res[1], "Tejturi Bazar Lane",
                "Confirmed NS1 positive dengue fever case", now.minusHours(28));

        // Uttara Sector 7 currently has 4 verified points (GREEN); verifying this case raises it to 7 (RED)
        addVerifiedCase(store, "Uttara Sector 7", res[2], off, "Sector 7, Road 12",
                "Verified dengue fever case", now.minusDays(4), now.minusDays(3));
        addVerifiedBreeding(store, "Uttara Sector 7", res[1], off, "Sector 7 Park",
                "Standing water in park planters", now.minusDays(2), now.minusDays(1));
        addPendingCase(store, "Uttara Sector 7", res[3], "Sector 7 Lake Side",
                "Hospital-confirmed dengue fever patient", now.minusHours(26));

        // Two extra pending breeding-site reports (4 pending total across demo seed)
        addVerifiedBreeding(store, "Mirpur-11", res[1], off, "Avenue 3 Gate",
                "Rainwater pooled in old buckets", now.minusDays(3), now.minusDays(2));
        addPendingBreeding(store, "Mirpur-11", res[4], "Mirpur-11 Market Back Gate",
                "Open drums behind beverage stall", now.minusHours(25));

        addVerifiedCase(store, "Mohammadpur", res[5], off, "Tajmahal Road",
                "Confirmed dengue fever recovery at home", now.minusDays(4), now.minusDays(3));
        addPendingBreeding(store, "Mohammadpur", res[6], "Town Hall Roadside",
                "Stagnant water inside discarded tires", now.minusHours(25));

        // 2. RED areas across all three task stages (10 reports)
        // Mirpur-10: RED (2 cases + 2 breeding = 8 pts), NO task -> Waiting for a cleaner
        addVerifiedCase(store, "Mirpur-10", res[1], off, "House 12, Lane 4",
                "Confirmed dengue fever case in ground-floor flat", now.minusDays(6), now.minusDays(5));
        addVerifiedCase(store, "Mirpur-10", res[2], off, "Block C Apartment 3A",
                "Hospital-confirmed NS1 positive dengue patient", now.minusDays(4), now.minusDays(3));
        addVerifiedBreeding(store, "Mirpur-10", res[3], off, "Behind Block C Market",
                "Stagnant rainwater in discarded tires", now.minusDays(5), now.minusDays(4));
        addVerifiedBreeding(store, "Mirpur-10", res[4], off, "Metro Pillar 252 Drain",
                "Blocked roadside drain holding stagnant water", now.minusDays(3), now.minusDays(2));
        findBlock(store, "Mirpur-10").setStatusByOfficer(BlockStatus.RED, now.minusDays(2));

        // Dhanmondi-27: RED (2 cases + 1 breeding = 7 pts), DONE task waiting for approval
        addVerifiedCase(store, "Dhanmondi-27", res[1], off, "Road 27, Apt 4B",
                "NS1 positive dengue case in apartment", now.minusDays(5), now.minusDays(4));
        addVerifiedCase(store, "Dhanmondi-27", res[5], off, "Road 16 Corner",
                "Clinic-verified dengue fever case", now.minusDays(3), now.minusDays(2));
        addVerifiedBreeding(store, "Dhanmondi-27", res[2], off, "Near Lake Walkway",
                "Accumulated rainwater in plastic planters", now.minusDays(2), now.minusDays(1));
        findBlock(store, "Dhanmondi-27").setStatusByOfficer(BlockStatus.RED, now.minusDays(2));
        CleaningTask dhanmondiDone = new CleaningTask(
                store.nextTaskId(), "Dhanmondi-27", c1, off, now.minusDays(1));
        dhanmondiDone.updateChecklist(true, true, true);
        dhanmondiDone.markDone(now.minusHours(3));
        store.getTasks().add(dhanmondiDone);

        // Rampura: RED (2 cases + 1 breeding = 7 pts), ASSIGNED task for Cleaner
        addVerifiedCase(store, "Rampura", res[4], off, "Rampura Bazar Lane",
                "Confirmed dengue patient in family residence", now.minusDays(5), now.minusDays(4));
        addVerifiedCase(store, "Rampura", res[7], off, "Ulon Road",
                "Doctor-confirmed dengue case", now.minusDays(3), now.minusDays(2));
        addVerifiedBreeding(store, "Rampura", res[6], off, "Banasree Gate",
                "Standing water in blocked storm inlet", now.minusDays(2), now.minusDays(1));
        findBlock(store, "Rampura").setStatusByOfficer(BlockStatus.RED, now.minusDays(2));
        CleaningTask rampuraAssigned = new CleaningTask(
                store.nextTaskId(), "Rampura", c1, off, now.minusDays(1));
        rampuraAssigned.updateChecklist(true, false, false);
        store.getTasks().add(rampuraAssigned);

        // 3. YELLOW areas (7 reports + 3 APPROVED tasks)
        // Kazipara: cleaned 3d ago + 1 post-clean breeding site 1d ago (still 6 days left on restart)
        seedYellowArea(store, "Kazipara", res[0], res[1], off, c2, now, 3,
                "Fogged Rokeya Sarani side lanes", now.minusDays(1), res[2]);
        // Banani: cleaned 4d ago -> turns GREEN on 7-day advance
        seedYellowArea(store, "Banani", res[3], res[4], off, c1, now, 4,
                "Cleared Banani Road 11 drains", null, res[3]);
        // Motijheel: cleaned 2d ago -> turns GREEN on 7-day advance
        seedYellowArea(store, "Motijheel", res[7], res[6], off, c2, now, 2,
                "Treated Arambagh & Dilkusha alleys", null, res[7]);

        // 4. Representative GREEN areas (13 reports: mix of low-count alerts, archived, and rejected)
        // Mirpur-1: keeps at least 1 recent verified report for green alert wording + resident[0] > 24h old
        addVerifiedCase(store, "Mirpur-1", res[2], off, "Mazar Road Lane 1",
                "Confirmed dengue fever recovery at home", now.minusDays(5), now.minusDays(4));
        addVerifiedBreeding(store, "Mirpur-1", res[0], off, "Zoo Road Corner",
                "Rainwater pooled inside old vehicle tires", now.minusDays(2), now.minusDays(1));

        addVerifiedCase(store, "Mirpur-6", res[0], off, "Section 6, Lane 2",
                "Confirmed dengue admission at local clinic", now.minusDays(4), now.minusDays(3));
        addVerifiedBreeding(store, "Mirpur-6", res[3], off, "Section 6 Market Roof",
                "Uncovered plastic drums with mosquito larvae", now.minusDays(2), now.minusDays(1));

        addVerifiedBreeding(store, "Pallabi", res[2], off, "Pallabi Road 4",
                "Blocked street drain cleared by residents", now.minusDays(3), now.minusDays(2));

        addRejectedBreeding(store, "Shewrapara", res[3], off, "Shewrapara Bus Stand",
                "Small spill near footpath", "Found dry upon inspection",
                now.minusDays(3), now.minusDays(2));

        addVerifiedCase(store, "Kalshi", res[1], off, "Kalshi Main Road",
                "Earlier dengue case recovered over two weeks ago",
                now.minusDays(18), now.minusDays(17));

        addVerifiedBreeding(store, "Jigatola", res[4], off, "Jigatola Lane 4",
                "Discarded buckets collecting rainwater", now.minusDays(3), now.minusDays(2));

        addVerifiedCase(store, "Gulshan-1", res[3], off, "Gulshan Circle 1",
                "Confirmed dengue case recovering at home", now.minusDays(4), now.minusDays(3));

        addVerifiedBreeding(store, "North Badda", res[4], off, "Badda Link Road",
                "Standing water in rooftop tank overflow", now.minusDays(3), now.minusDays(2));

        addVerifiedBreeding(store, "Tejgaon", res[6], off, "Tejgaon Kunipara",
                "Open industrial drums holding rainwater", now.minusDays(3), now.minusDays(2));

        addVerifiedBreeding(store, "Paltan", res[7], off, "Purana Paltan Lane",
                "Blocked courtyard drain holding rainwater", now.minusDays(3), now.minusDays(2));

        addVerifiedCase(store, "Uttara Sector 1", res[2], off, "Sector 1 Road 7",
                "Confirmed dengue case under home rest", now.minusDays(4), now.minusDays(3));

        // Initial City Corporation notices for sample zones
        for (Zone zone : store.getZones()) {
            if ("Mirpur".equals(zone.getName())) {
                zone.setOfficerMessage(
                        "Anti-mosquito spraying and drain inspection running along Mirpur-10 this week.",
                        now.minusHours(6));
            } else if ("Dhanmondi".equals(zone.getName())) {
                zone.setOfficerMessage(
                        "Please cover water storage drums and report stagnant water around Road 27.",
                        now.minusHours(10));
            }
        }
    }

    private static void seedYellowArea(DataStore store,
                                       String blockId,
                                       String residentId1,
                                       String residentId2,
                                       String officerId,
                                       String cleanerId,
                                       LocalDateTime now,
                                       int daysAgoApproved,
                                       String approvalNote,
                                       LocalDateTime postCleanBreedingAt,
                                       String postCleanReporterId) {
        int reportAge1 = daysAgoApproved + 3;
        int reportAge2 = daysAgoApproved + 2;

        addVerifiedCase(store, blockId, residentId1, officerId,
                blockId + " Main Lane", "Earlier dengue case prior to city cleanup",
                now.minusDays(reportAge1), now.minusDays(reportAge2));
        addVerifiedCase(store, blockId, residentId2, officerId,
                blockId + " Block B", "Second confirmed case prior to cleanup",
                now.minusDays(reportAge2), now.minusDays(reportAge2));

        CleaningTask task = new CleaningTask(
                store.nextTaskId(), blockId, cleanerId, officerId, now.minusDays(daysAgoApproved + 1));
        task.updateChecklist(true, true, true);
        task.markDone(now.minusDays(daysAgoApproved));
        task.approve(now.minusDays(daysAgoApproved), approvalNote);
        store.getTasks().add(task);

        Block block = findBlock(store, blockId);
        block.recordCleaningCutoff(task.getCompletedAt());
        block.setStatusByOfficer(BlockStatus.YELLOW, task.getApprovedAt());

        if (postCleanBreedingAt != null) {
            addVerifiedBreeding(store, blockId, postCleanReporterId, officerId,
                    blockId + " Rooftop", "Standing water spotted after cleanup",
                    postCleanBreedingAt.minusHours(2), postCleanBreedingAt);
        }
    }

    private static Country buildPlaceHierarchy() {
        Country bangladesh = new Country("BD", "Bangladesh");
        City dhaka = new City("DHAKA", "Dhaka");
        bangladesh.addChild(dhaka);

        dhaka.addChild(createZone("Mirpur", new String[] {
            "Mirpur-1", "Mirpur-2", "Mirpur-6", "Mirpur-10", "Mirpur-11",
            "Mirpur-12", "Pallabi", "Kalshi", "Kazipara", "Shewrapara"
        }));
        dhaka.addChild(createZone("Uttara", new String[] {
            "Uttara Sector 1", "Uttara Sector 3", "Uttara Sector 7",
            "Uttara Sector 11", "Uttara Sector 14", "Diabari"
        }));
        dhaka.addChild(createZone("Gulshan-Banani", new String[] {
            "Banani", "Gulshan-1", "Gulshan-2", "Baridhara", "Niketan"
        }));
        dhaka.addChild(createZone("Badda", new String[] {
            "North Badda", "Middle Badda", "South Badda", "Natun Bazar", "Rampura"
        }));
        dhaka.addChild(createZone("Dhanmondi", new String[] {
            "Dhanmondi-27", "Dhanmondi-15", "Dhanmondi-4", "Kalabagan", "Jigatola", "Green Road"
        }));
        dhaka.addChild(createZone("Mohammadpur", new String[] {
            "Mohammadpur", "Lalmatia", "Adabor", "Shyamoli", "Gabtoli"
        }));
        dhaka.addChild(createZone("Farmgate-Tejgaon", new String[] {
            "Farmgate", "Tejgaon", "Karwan Bazar", "Sher-e-Bangla Nagar", "Mohakhali"
        }));
        dhaka.addChild(createZone("Motijheel", new String[] {
            "Motijheel", "Paltan", "Kakrail", "Shantinagar", "Wari", "Shahbagh"
        }));

        return bangladesh;
    }

    private static Zone createZone(String zoneName, String[] blockNames) {
        Zone zone = new Zone("ZONE-" + zoneName.toUpperCase(), zoneName);
        for (String blockName : blockNames) {
            zone.addChild(new Block(blockName, blockName));
        }
        return zone;
    }

    private static void addVerifiedCase(DataStore store,
                                        String blockId,
                                        String residentId,
                                        String officerId,
                                        String locationDetails,
                                        String description,
                                        LocalDateTime createdAt,
                                        LocalDateTime verifiedAt) {
        CaseReport report = new CaseReport(
                store.nextReportId(), blockId, residentId, locationDetails, description, createdAt);
        report.verify(officerId, verifiedAt);
        store.getReports().add(report);
    }

    private static void addVerifiedBreeding(DataStore store,
                                            String blockId,
                                            String residentId,
                                            String officerId,
                                            String locationDetails,
                                            String description,
                                            LocalDateTime createdAt,
                                            LocalDateTime verifiedAt) {
        BreedingSiteReport report = new BreedingSiteReport(
                store.nextReportId(), blockId, residentId, locationDetails, description, createdAt);
        report.verify(officerId, verifiedAt);
        store.getReports().add(report);
    }

    private static void addPendingCase(DataStore store,
                                       String blockId,
                                       String residentId,
                                       String locationDetails,
                                       String description,
                                       LocalDateTime createdAt) {
        store.getReports().add(new CaseReport(
                store.nextReportId(), blockId, residentId, locationDetails, description, createdAt));
    }

    private static void addPendingBreeding(DataStore store,
                                           String blockId,
                                           String residentId,
                                           String locationDetails,
                                           String description,
                                           LocalDateTime createdAt) {
        store.getReports().add(new BreedingSiteReport(
                store.nextReportId(), blockId, residentId, locationDetails, description, createdAt));
    }

    private static void addRejectedBreeding(DataStore store,
                                            String blockId,
                                            String residentId,
                                            String officerId,
                                            String locationDetails,
                                            String description,
                                            String reason,
                                            LocalDateTime createdAt,
                                            LocalDateTime rejectedAt) {
        BreedingSiteReport report = new BreedingSiteReport(
                store.nextReportId(), blockId, residentId, locationDetails, description, createdAt);
        report.reject(officerId, rejectedAt, reason);
        store.getReports().add(report);
    }

    private static Block findBlock(DataStore store, String blockId) {
        for (Block block : store.getBlocks()) {
            if (block.getId().equals(blockId)) {
                return block;
            }
        }
        throw new IllegalStateException("Seed block not found: " + blockId);
    }
}
