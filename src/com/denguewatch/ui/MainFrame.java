package com.denguewatch.ui;

import com.denguewatch.model.Block;
import com.denguewatch.model.BlockStatus;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.Officer;
import com.denguewatch.model.Resident;
import com.denguewatch.model.User;
import com.denguewatch.model.Zone;
import com.denguewatch.service.AuthService;
import com.denguewatch.service.BlockService;
import com.denguewatch.service.ReportService;
import com.denguewatch.service.TaskService;
import com.denguewatch.storage.DataStore;
import com.denguewatch.storage.MapPositionStore;
import com.denguewatch.util.AppClock;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

/**
 * Main application window for DengueWatch Dhaka.
 * Uses CardLayout to switch between login, area picker, continuous map + area card,
 * step-by-step report flow, and Officer/Cleaner dashboards.
 */
public class MainFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private static final String CARD_LOGIN = "LOGIN";
    private static final String CARD_REGISTER = "REGISTER";
    private static final String CARD_PICK_AREA = "PICK_AREA";
    private static final String CARD_MAP = "MAP";
    private static final String CARD_REPORT = "REPORT";
    private static final String CARD_OFFICER = "OFFICER";
    private static final String CARD_CLEANER = "CLEANER";

    private final DataStore store;
    private final AuthService authService;
    private final BlockService blockService;
    private final ReportService reportService;
    private final TaskService taskService;
    private final MapPositionStore mapPositionStore;

    private User currentUser;
    private boolean guestSession = false;
    private String guestAreaBlockId;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardPanel = new JPanel(cardLayout);

    // Top navigation bar (adapts cleanly between Resident/Guest and Officer/Cleaner)
    private final JPanel headerBar = new JPanel(new BorderLayout(10, 4));
    private final JLabel brandOrRoleLabel = new JLabel("DengueWatch");
    private final JLabel clockLabel = new JLabel();

    private final JButton navMapBtn = new JButton("Map");
    private final JButton navMyReportsBtn = new JButton("My reports");
    private final JButton userMenuBtn = new JButton("Account ▾");
    private final JButton navOfficerBtn = new JButton("Officer Dashboard");
    private final JButton navCleanerBtn = new JButton("Cleaner Dashboard");
    private final JButton logoutBtn = new JButton("Log out");

    // Bottom single-line footer
    private final JPanel footerBar = new JPanel(new BorderLayout());

    // Screens
    private final MapPanel mapPanel;
    private final BlockDetailsPanel blockDetailsPanel;
    private final AreaPickerPanel areaPickerPanel;
    private final LoginPanel loginPanel;
    private final RegisterPanel registerPanel;
    private final ReportFormPanel reportFormPanel;
    private final OfficerPanel officerPanel;
    private final CleanerPanel cleanerPanel;

    public MainFrame() {
        super("DengueWatch");

        this.store = DataStore.loadOrCreate();
        this.authService = new AuthService(store);
        this.blockService = new BlockService(store);
        this.reportService = new ReportService(store, blockService);
        this.taskService = new TaskService(store, blockService);
        this.mapPositionStore = new MapPositionStore();

        this.blockDetailsPanel = new BlockDetailsPanel(
                blockService,
                taskService,
                mapPositionStore,
                this::handleAreaPickedFromSearch,
                this::handleSetMyArea,
                this::handleOpenReportForSelectedArea,
                this::onOfficerUpdatedFromMap);
        this.mapPanel = new MapPanel(
                blockService,
                mapPositionStore,
                this::handleAreaSelectedOnMap,
                this::handleZoneSelectedOnMap);
        this.areaPickerPanel = new AreaPickerPanel(
                blockService,
                this::handleInitialAreaChosen,
                this::showLoginScreen);

        this.loginPanel = new LoginPanel(authService, this);
        this.registerPanel = new RegisterPanel(authService, this);
        this.reportFormPanel = new ReportFormPanel(reportService, blockService, this);
        this.officerPanel = new OfficerPanel(
                authService, blockService, reportService, taskService, store.getClock(), this);
        this.cleanerPanel = new CleanerPanel(taskService, blockService);

        configureWindow();
        buildHeaderBar();
        buildCards();
        buildFooterBar();
        showLoginScreen();
    }

    private void configureWindow() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 720);
        setMinimumSize(new Dimension(920, 620));
        setResizable(true);
        setLayout(new BorderLayout());
        setLocationRelativeTo(null);
    }

    private void buildHeaderBar() {
        headerBar.setBackground(UiStyle.BRAND_NAVY);
        headerBar.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));

        JPanel leftPanel = new JPanel();
        leftPanel.setLayout(new BoxLayout(leftPanel, BoxLayout.Y_AXIS));
        leftPanel.setOpaque(false);

        brandOrRoleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        brandOrRoleLabel.setForeground(Color.WHITE);
        clockLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        clockLabel.setForeground(new Color(210, 226, 244));

        leftPanel.add(brandOrRoleLabel);
        leftPanel.add(clockLabel);

        JPanel navButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        navButtons.setOpaque(false);

        styleHeaderButton(navMapBtn);
        styleHeaderButton(navMyReportsBtn);
        styleHeaderButton(userMenuBtn);
        styleHeaderButton(navOfficerBtn);
        styleHeaderButton(navCleanerBtn);
        styleHeaderButton(logoutBtn);

        navMapBtn.addActionListener(e -> showMapScreen());
        navMyReportsBtn.addActionListener(e -> showMyReportsScreen());
        userMenuBtn.addActionListener(e -> showUserMenu());
        navOfficerBtn.addActionListener(e -> showOfficerScreen());
        navCleanerBtn.addActionListener(e -> showCleanerScreen());
        logoutBtn.addActionListener(e -> showLoginScreen());

        navButtons.add(navMapBtn);
        navButtons.add(navMyReportsBtn);
        navButtons.add(userMenuBtn);
        navButtons.add(navOfficerBtn);
        navButtons.add(navCleanerBtn);
        navButtons.add(logoutBtn);

        headerBar.add(leftPanel, BorderLayout.WEST);
        headerBar.add(navButtons, BorderLayout.EAST);
        add(headerBar, BorderLayout.NORTH);
    }

    private void styleHeaderButton(JButton btn) {
        btn.setFont(UiStyle.BODY_FONT);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Dimension pref = btn.getPreferredSize();
        btn.setPreferredSize(new Dimension(Math.max(84, pref.width + 10), 40));
    }

    private void buildCards() {
        cardPanel.add(loginPanel, CARD_LOGIN);
        cardPanel.add(registerPanel, CARD_REGISTER);
        cardPanel.add(areaPickerPanel, CARD_PICK_AREA);
        cardPanel.add(buildMapWorkspace(), CARD_MAP);
        cardPanel.add(reportFormPanel, CARD_REPORT);
        cardPanel.add(officerPanel, CARD_OFFICER);
        cardPanel.add(cleanerPanel, CARD_CLEANER);

        add(cardPanel, BorderLayout.CENTER);
    }

    private JPanel buildMapWorkspace() {
        JPanel mapScreen = new JPanel(new BorderLayout());
        mapScreen.add(blockDetailsPanel, BorderLayout.WEST);
        mapScreen.add(mapPanel, BorderLayout.CENTER);
        return mapScreen;
    }

    private void buildFooterBar() {
        footerBar.setBackground(new Color(245, 248, 251));
        footerBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiStyle.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(4, 16, 4, 16)));
        JLabel disclaimer = new JLabel("Prototype: demo data, not medical advice");
        disclaimer.setFont(new Font("SansSerif", Font.PLAIN, 12));
        disclaimer.setForeground(UiStyle.TEXT_MUTED);
        footerBar.add(disclaimer, BorderLayout.WEST);
        add(footerBar, BorderLayout.SOUTH);
    }

    private void showUserMenu() {
        JPopupMenu menu = new JPopupMenu();

        JMenuItem goMyArea = new JMenuItem("Go to my area");
        goMyArea.setFont(UiStyle.BODY_FONT);
        goMyArea.addActionListener(e -> {
            showMapScreen();
            mapPanel.jumpToMyArea();
        });

        JMenuItem changeArea = new JMenuItem("Change my area");
        changeArea.setFont(UiStyle.BODY_FONT);
        changeArea.addActionListener(e -> showAreaPickerScreen());

        menu.add(goMyArea);
        menu.add(changeArea);
        menu.show(userMenuBtn, 0, userMenuBtn.getHeight());
    }

    public void showLoginScreen() {
        currentUser = null;
        guestSession = false;
        guestAreaBlockId = null;
        blockDetailsPanel.setContext(null, null, null);
        headerBar.setVisible(false);
        loginPanel.clearForm();
        cardLayout.show(cardPanel, CARD_LOGIN);
        revalidate();
        repaint();
    }

    public void showRegisterScreen() {
        currentUser = null;
        guestSession = false;
        headerBar.setVisible(false);
        registerPanel.clearForm();
        cardLayout.show(cardPanel, CARD_REGISTER);
        revalidate();
        repaint();
    }

    public void loginAsGuest() {
        currentUser = null;
        guestSession = true;
        guestAreaBlockId = null;
        showAreaPickerScreen();
    }

    public void onUserAuthenticated(User user) {
        this.currentUser = user;
        this.guestSession = false;

        if (user instanceof Officer) {
            updateNavigationForRole();
            showOfficerScreen();
            return;
        }
        if (user instanceof Cleaner) {
            updateNavigationForRole();
            showCleanerScreen();
            return;
        }
        if (user instanceof Resident resident && resident.getMyAreaBlockId() == null) {
            showAreaPickerScreen();
            return;
        }

        updateNavigationForRole();
        openResidentAreaOnMap();
    }

    private void showAreaPickerScreen() {
        headerBar.setVisible(false);
        areaPickerPanel.reset();
        cardLayout.show(cardPanel, CARD_PICK_AREA);
        revalidate();
        repaint();
    }

    private void handleInitialAreaChosen(Block chosen) {
        if (currentUser instanceof Resident resident) {
            authService.setResidentMyArea(resident, chosen.getId());
        } else if (guestSession) {
            guestAreaBlockId = chosen.getId();
        }
        updateNavigationForRole();
        openResidentAreaOnMap();
    }

    private void openResidentAreaOnMap() {
        String homeId = getActiveMyAreaId();
        Block homeBlock = homeId != null ? blockService.findBlockById(homeId) : null;
        if (homeBlock != null) {
            mapPanel.setMyAreaBlockId(homeBlock.getId());
            mapPanel.focusOnBlock(homeBlock);
            blockDetailsPanel.setContext(currentUser, homeId, homeBlock);
        }
        showMapScreen();
    }

    private void updateNavigationForRole() {
        headerBar.setVisible(true);
        boolean isStaff = (currentUser instanceof Officer) || (currentUser instanceof Cleaner);

        if (isStaff) {
            brandOrRoleLabel.setText(currentUser.getDashboardTitle());
            clockLabel.setVisible(true);
            refreshHeaderClock();
            navMapBtn.setVisible(true);
            navMyReportsBtn.setVisible(false);
            userMenuBtn.setVisible(false);
            navOfficerBtn.setVisible(currentUser instanceof Officer);
            navCleanerBtn.setVisible(currentUser instanceof Cleaner);
            logoutBtn.setText("Log out");
        } else {
            brandOrRoleLabel.setText("DengueWatch");
            clockLabel.setVisible(false);
            navMapBtn.setVisible(false);
            navOfficerBtn.setVisible(false);
            navCleanerBtn.setVisible(false);

            if (currentUser instanceof Resident resident) {
                navMyReportsBtn.setVisible(true);
                userMenuBtn.setVisible(true);
                userMenuBtn.setText(resident.getName() + " ▾");
                logoutBtn.setText("Log out");
            } else {
                navMyReportsBtn.setVisible(false);
                userMenuBtn.setVisible(true);
                userMenuBtn.setText("Guest ▾");
                logoutBtn.setText("Log in");
            }
        }

        revalidate();
        repaint();
    }

    public void refreshHeaderClock() {
        long offset = store.getClock().getOffsetDays();
        String suffix = offset > 0 ? " (Demo +" + offset + " days)" : "";
        clockLabel.setText("Date: " + AppClock.formatDateTime(store.getClock().now()) + suffix);
    }

    public void onDemoDataReset() {
        if (currentUser != null) {
            User refreshed = authService.findUserById(currentUser.getId());
            if (refreshed != null) {
                this.currentUser = refreshed;
            }
        }
        refreshHeaderClock();
        Block selected = blockDetailsPanel.getSelectedBlock();
        Block freshSelected = selected != null ? blockService.findBlockById(selected.getId()) : null;
        blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), freshSelected);
        mapPanel.repaint();
    }

    private void onOfficerUpdatedFromMap() {
        mapPanel.repaint();
        officerPanel.refresh();
    }

    public void refreshMapAfterOfficerChange() {
        Block selected = blockDetailsPanel.getSelectedBlock();
        blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), selected);
        mapPanel.repaint();
    }

    public void showMapScreen() {
        if (currentUser instanceof Officer || currentUser instanceof Cleaner) {
            refreshHeaderClock();
        }
        if (currentUser instanceof Officer) {
            Block selected = blockDetailsPanel.getSelectedBlock();
            blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), selected);
        }

        String homeId = getActiveMyAreaId();
        mapPanel.setMyAreaBlockId(homeId);

        Block selected = blockDetailsPanel.getSelectedBlock();
        if (selected == null && homeId != null) {
            selected = blockService.findBlockById(homeId);
            if (selected != null) {
                mapPanel.focusOnBlock(selected);
            }
        } else if (selected == null) {
            mapPanel.jumpToDhaka();
        }
        blockDetailsPanel.setContext(currentUser, homeId, selected);

        mapPanel.repaint();
        cardLayout.show(cardPanel, CARD_MAP);
    }

    public void showMyReportsScreen() {
        if (!(currentUser instanceof Resident resident)) {
            return;
        }
        reportFormPanel.showMyReports(resident);
        cardLayout.show(cardPanel, CARD_REPORT);
    }

    public void showOfficerScreen() {
        if (!(currentUser instanceof Officer officer)) {
            return;
        }
        officerPanel.setOfficer(officer);
        cardLayout.show(cardPanel, CARD_OFFICER);
    }

    public void showCleanerScreen() {
        if (!(currentUser instanceof Cleaner cleaner)) {
            return;
        }
        cleanerPanel.setCleaner(cleaner);
        cardLayout.show(cardPanel, CARD_CLEANER);
    }

    private String getActiveMyAreaId() {
        if (currentUser instanceof Resident resident) {
            return resident.getMyAreaBlockId();
        }
        return guestSession ? guestAreaBlockId : null;
    }

    private void handleAreaSelectedOnMap(Block block) {
        blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), block);
    }

    private void handleAreaPickedFromSearch(Block block) {
        mapPanel.focusOnBlock(block);
        blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), block);
    }

    private void handleZoneSelectedOnMap(Zone zone) {
        if (zone == null) {
            return;
        }
        Block chosen = pickMostRelevantBlockInZone(zone);
        if (chosen != null) {
            mapPanel.focusOnBlock(chosen);
            blockDetailsPanel.setContext(currentUser, getActiveMyAreaId(), chosen);
        }
    }

    private Block pickMostRelevantBlockInZone(Zone zone) {
        String homeId = getActiveMyAreaId();
        Block fallback = null;
        Block firstYellow = null;
        for (Block block : zone.collectBlocks()) {
            if (block.getId().equals(homeId)) {
                return block;
            }
            if (fallback == null) {
                fallback = block;
            }
            if (block.getStatus() == BlockStatus.RED) {
                return block;
            }
            if (block.getStatus() == BlockStatus.YELLOW && firstYellow == null) {
                firstYellow = block;
            }
        }
        return firstYellow != null ? firstYellow : fallback;
    }

    private void handleSetMyArea() {
        Block selected = blockDetailsPanel.getSelectedBlock();
        if (selected == null) {
            return;
        }
        if (currentUser instanceof Resident resident) {
            authService.setResidentMyArea(resident, selected.getId());
        } else if (guestSession) {
            guestAreaBlockId = selected.getId();
        }
        mapPanel.setMyAreaBlockId(selected.getId());
        blockDetailsPanel.setContext(currentUser, selected.getId(), selected);
    }

    private void handleOpenReportForSelectedArea() {
        Resident resident = (currentUser instanceof Resident r) ? r : null;
        Block selected = blockDetailsPanel.getSelectedBlock();
        reportFormPanel.startWizard(resident, selected);
        cardLayout.show(cardPanel, CARD_REPORT);
    }
}
