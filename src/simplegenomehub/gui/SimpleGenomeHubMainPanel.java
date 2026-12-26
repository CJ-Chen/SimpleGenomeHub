/*
 * SimpleGenomeHub Main GUI Panel
 */
package simplegenomehub.gui;

import simplegenomehub.config.SimpleGenomeHubConfig;
import simplegenomehub.i18n.I18n;
import simplegenomehub.model.*;
import javax.swing.*;
import java.awt.*;
import java.io.File;
import simplegenomehub.config.ApplicationLayout;
import simplegenomehub.util.RuntimeLogManager;
import java.io.IOException;
import java.util.concurrent.CompletionStage;
import simplegenomehub.runtime.HubHostContext;
import simplegenomehub.runtime.HubSession;
import biocjava.GUIexcutors.TabCloseGuard;

/**
 * Main GUI panel for SimpleGenomeHub application
 * Based on TBtools GUI patterns with Swing components
 * 
 * @author SimpleGenomeHub
 */
public class SimpleGenomeHubMainPanel extends JPanel implements SpeciesManager.SpeciesManagerListener, TabCloseGuard {
    
    // Core components
    private SimpleGenomeHubConfig config;
    private SpeciesManager speciesManager;
    private final HubSession session;
    
    // GUI components
    private SpeciesTreePanel speciesTreePanel;
    private SpeciesInfoPanel speciesInfoPanel;
    private JLabel statusLabel;
    private HubCitationPanel citationPanel;
    private HubCitationNotice citationNotice;
    /** Key and arguments of the last status message, so a language switch can redraw it. */
    private String statusKey = "main.status.ready";
    private Object[] statusArgs = new Object[0];
    private final Runnable languageListener = this::applyLanguage;
        
    /**
     * Constructor
     */
    public SimpleGenomeHubMainPanel() {
        this(HubHostContext.embedded(null));
    }

    public SimpleGenomeHubMainPanel(HubHostContext hostContext) {
        hostContext.bindOwnerIfAbsent(this);
        config = SimpleGenomeHubConfig.getInstance();
        try {
            session = new HubSession(hostContext, config.getDataRootDir());
        } catch (IOException failure) {
            throw new biocjava.GUIexcutors.ToolOpenException("Cannot open Simple Genome Hub: " + failure.getMessage(), failure);
        }
        HubSession.attach(this, session);
        RuntimeLogManager.attach(session);
        try {
            initializeComponents();
            setupLayout();
            setupEventHandlers();
            SimpleGenomeHubFontManager.registerRoot(this, session);
        } catch (RuntimeException | Error failure) {
            session.addCleanup(() -> {
                if (speciesManager != null) speciesManager.shutdown();
                SwingUtilities.invokeLater(() -> {
                    if (citationNotice != null) citationNotice.dispose();
                    SimpleGenomeHubFontManager.unregisterRoot(this);
                });
            });
            session.closeAsync();
            throw failure;
        }
        session.addCleanup(() -> {
            speciesManager.removeListener(this);
            speciesManager.shutdown();
            Runnable disposeUi = () -> {
                citationNotice.dispose();
                for (Window window : session.getOwnedWindows()) window.dispose();
                SimpleGenomeHubFontManager.unregisterRoot(this);
            };
            if (SwingUtilities.isEventDispatchThread()) disposeUi.run();
            else try { SwingUtilities.invokeAndWait(disposeUi); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
        });
        // Don't call refreshData() here since SpeciesManager constructor already loads data
        // refreshData();
        
        // Just update UI components to reflect the loaded data
        SwingUtilities.invokeLater(() -> {
            if (!session.isActive()) return;
            speciesTreePanel.clearFilter();
            speciesInfoPanel.setSpecies(null);
            setStatus("main.status.loaded", "count", speciesManager.getSpeciesCount());
        });

        // The main window lives across language switches; dialogs are created per use.
        I18n.addLanguageListener(languageListener);
        session.addCleanup(() -> I18n.removeLanguageListener(languageListener));
    }

    /**
     * Initialize core components
     */
    private void initializeComponents() {
        I18n.initialize();
        SimpleGenomeHubFontManager.install();
        speciesManager = new SpeciesManager(session.getDataRoot());
        speciesManager.setSession(session);
        speciesManager.addListener(this);
        
        // Create GUI components
        speciesTreePanel = new SpeciesTreePanel(speciesManager);
        speciesInfoPanel = new SpeciesInfoPanel(speciesManager);
        statusLabel = new JLabel(I18n.t("main.status.ready"));
        citationPanel = new HubCitationPanel();
        citationNotice = new HubCitationNotice(session::isActive, citationPanel::openPaper);
    }
    
    /**
     * Setup panel layout
     */
    private void setupLayout() {
        setLayout(new BorderLayout());
        setBackground(Color.WHITE);
        
        JPanel page = new JPanel(new BorderLayout());
        page.setBackground(Color.WHITE);
        page.add(createTitleBannerPanel(), BorderLayout.NORTH);

        JSplitPane mainSplitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        mainSplitPane.setDividerLocation(450);
        mainSplitPane.setResizeWeight(0.33);
        SimpleGenomeHubUi.styleSplitPane(mainSplitPane);
        mainSplitPane.setLeftComponent(speciesTreePanel);
        mainSplitPane.setRightComponent(speciesInfoPanel);

        JPanel contentPanel = new JPanel(new BorderLayout());
        contentPanel.setOpaque(false);
        contentPanel.setBorder(SimpleGenomeHubUi.createInnerPadding(14, 14, 12, 14));
        contentPanel.add(mainSplitPane, BorderLayout.CENTER);

        page.add(contentPanel, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.add(citationPanel, BorderLayout.CENTER);
        footer.add(createStatusPanel(), BorderLayout.SOUTH);
        page.add(footer, BorderLayout.SOUTH);
        citationNotice.setContent(page);
        add(citationNotice, BorderLayout.CENTER);
    }
    
    /**
     * Create the centered title banner based on the AAAA reference image
     */
    private JPanel createTitleBannerPanel() {
        final Color sideBarColor = new Color(218, 232, 247);

        JLabel titleLabel = new JLabel(I18n.t("main.title"));
        titleLabel.setHorizontalAlignment(SwingConstants.CENTER);
        titleLabel.setForeground(SimpleGenomeHubUi.TITLE_BLUE);
        titleLabel.setFont(SimpleGenomeHubStyle.FONT_SANS_BOLD_24);

        JPanel titlePanel = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);

                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setPaint(new LinearGradientPaint(
                        0, 0, getWidth(), 0,
                        new float[]{0.0f, 0.16f, 0.5f, 0.84f, 1.0f},
                        new Color[]{
                            new Color(218, 232, 247),
                            new Color(235, 243, 252),
                            new Color(249, 254, 255),
                            new Color(235, 243, 252),
                            new Color(218, 232, 247)
                        }
                    ));
                    g2.fillRect(0, 0, getWidth(), getHeight());

                    Font titleFont = titleLabel.getFont() != null
                        ? titleLabel.getFont()
                        : SimpleGenomeHubStyle.FONT_SANS_BOLD_24;
                    // Read the label text on every paint: the banner survives language switches.
                    String titleText = titleLabel.getText() == null ? "" : titleLabel.getText();
                    FontMetrics fontMetrics = g2.getFontMetrics(titleFont);
                    int titleWidth = fontMetrics.stringWidth(titleText);
                    int titleLeft = (getWidth() - titleWidth) / 2;
                    int titleRight = titleLeft + titleWidth;
                    int sidePadding = 34;
                    int titleGap = 30;
                    int barHeight = 4;
                    int barY = getHeight() / 2 - barHeight / 2 + 3;

                    g2.setColor(sideBarColor);
                    int leftBarWidth = titleLeft - titleGap - sidePadding;
                    if (leftBarWidth > 24) {
                        g2.fillRect(sidePadding, barY, leftBarWidth, barHeight);
                    }

                    int rightBarX = titleRight + titleGap;
                    int rightBarWidth = getWidth() - sidePadding - rightBarX;
                    if (rightBarWidth > 24) {
                        g2.fillRect(rightBarX, barY, rightBarWidth, barHeight);
                    }

                    g2.setColor(new Color(156, 179, 204));
                    g2.drawLine(0, 0, getWidth(), 0);
                    g2.setColor(new Color(124, 151, 180));
                    g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                } finally {
                    g2.dispose();
                }
            }
        };
        titlePanel.setOpaque(false);
        titlePanel.setPreferredSize(new Dimension(10, 84));
        titlePanel.add(titleLabel);

        return titlePanel;
    }
    
    /**
     * Create status panel
     */
    private JPanel createStatusPanel() {
        JPanel statusPanel = new JPanel(new BorderLayout(10, 0));
        statusPanel.setBorder(BorderFactory.createEtchedBorder());
        statusPanel.setBackground(new Color(236, 243, 252));
        statusPanel.add(statusLabel, BorderLayout.WEST);

        String dataDir = config.isDataRootConfigured()
            ? config.getDataRootDir().getAbsolutePath()
            : I18n.t("common.notConfigured");
        JLabel dataDirLabel = new JLabel(I18n.t("main.statusBar.dataDirectory", "path", dataDir));
        dataDirLabel.setFont(SimpleGenomeHubStyle.plain(dataDirLabel.getFont(), 11f));
        dataDirLabel.setToolTipText(dataDir);

        JPanel rightPanel = new JPanel(new BorderLayout(10, 0));
        rightPanel.setOpaque(false);
        JButton logButton = new JButton(I18n.t("main.statusBar.runtimeLog"));
        logButton.setToolTipText(I18n.t("main.statusBar.runtimeLogTip"));
        logButton.addActionListener(event -> {
            RuntimeLogDialog dialog = new RuntimeLogDialog(SwingUtilities.getWindowAncestor(this), session);
            dialog.setVisible(true);
        });
        rightPanel.add(logButton, BorderLayout.WEST);
        rightPanel.add(dataDirLabel, BorderLayout.CENTER);
        rightPanel.add(SimpleGenomeHubFontManager.createScaleControl(), BorderLayout.EAST);
        rightPanel.add(createLanguageButton());
        statusPanel.add(rightPanel, BorderLayout.CENTER);
        
        return statusPanel;
    }

    /** Button that switches to the other supported language (the label names it). */
    private JButton createLanguageButton() {
        JButton languageButton = SimpleGenomeHubUi.createSoftButton(
            I18n.t("main.statusBar.language"), new Dimension(92, 28));
        languageButton.setToolTipText(I18n.t("main.statusBar.languageTip"));
        languageButton.addActionListener(event -> I18n.setLanguage(I18n.otherLanguage()));
        return languageButton;
    }
    
    /**
     * Setup event handlers
     */
    private void setupEventHandlers() {
        speciesTreePanel.setRefreshAction(this::refreshData);
        speciesTreePanel.setConfigurationAction(this::showConfigurationDialog);
        speciesTreePanel.setImportGenomeAction(this::showImportDialog);

        // Listen to species tree selection
        speciesTreePanel.addSelectionListener(new SpeciesTreePanel.SelectionListener() {
            @Override
            public void onSpeciesSelected(SpeciesInfo species) {
                speciesInfoPanel.applyTreeSelection(speciesTreePanel.getCurrentSelectionContext());
            }
        });
    }
    
    /**
     * Show configuration dialog
     */
    private void showConfigurationDialog() {
        if (!session.isActive()) return;
        ConfigurationDialog dialog = new ConfigurationDialog(
            SwingUtilities.getWindowAncestor(this), config, speciesManager);
        HubSession.attach(dialog, session);
        dialog.setVisible(true);
    }
    
    /**
     * Show import dialog
     */
    private void showImportDialog() {
        if (!session.isActive()) return;
        if (!config.isDataRootConfigured()) {
            JOptionPane.showMessageDialog(this, 
                I18n.t("main.message.configurationRequired"),
                I18n.t("main.dialogTitle.configurationRequired"), JOptionPane.WARNING_MESSAGE);
            showConfigurationDialog();
            return;
        }
        
        SpeciesImportDialog dialog = new SpeciesImportDialog(
            SwingUtilities.getWindowAncestor(this), speciesManager);
        HubSession.attach(dialog, session);
        dialog.setVisible(true);
    }

    /**
     * Removed methods: showSearchDialog, showValidationDialog, showPerformanceDialog, showHelpDialog
     * These features were deemed unnecessary for the current application scope
     */
    
    /**
     * Refresh all data
     */
    private void refreshData() {
        final long generation = session.getGeneration();
        SwingUtilities.invokeLater(() -> {
            if (!session.accepts(generation)) return;
            setStatus("main.status.refreshing");
            
            // Refresh species manager
            speciesManager.loadSpeciesData();
            
            // Clear any search filters and update tree
            speciesTreePanel.clearFilter();
            
            // Clear info panel
            speciesInfoPanel.setSpecies(null);
            
            int count = speciesManager.getSpeciesCount();
            setStatus("main.status.loaded", "count", count);
        });
    }
    
    /**
     * Set the status message by translation key. The key and its arguments are
     * kept so the message can be redrawn after a language switch.
     */
    private void setStatus(String key, Object... args) {
        statusKey = key;
        statusArgs = args == null ? new Object[0] : args;
        statusLabel.setText(I18n.t(statusKey, statusArgs));
    }

    /**
     * Rebuilds the text of the always-open main window after a language switch.
     * Dialogs are created per use, so they pick the new language automatically.
     */
    private void applyLanguage() {
        if (!session.isActive()) {
            return;
        }
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::applyLanguage);
            return;
        }
        speciesTreePanel.applyLanguage();
        // The overview shows generated text and many static labels; recreating the
        // panel is cheaper and safer than writing a setter for every label.
        speciesInfoPanel = new SpeciesInfoPanel(speciesManager);
        citationNotice.dispose();
        citationPanel = new HubCitationPanel();
        citationNotice = new HubCitationNotice(session::isActive, citationPanel::openPaper);
        removeAll();
        setupLayout();
        SpeciesTreePanel.SelectionContext context = speciesTreePanel.getCurrentSelectionContext();
        if (context != null) {
            speciesInfoPanel.applyTreeSelection(context);
        }
        statusLabel.setText(I18n.t(statusKey, statusArgs));
        revalidate();
        repaint();
    }
    
    // SpeciesManagerListener implementation
    
    @Override
    public void onSpeciesAdded(SpeciesInfo species) {
        final long generation = session.getGeneration();
        SwingUtilities.invokeLater(() -> {
            if (!session.accepts(generation)) return;
            speciesTreePanel.refreshTree();
            setStatus("main.status.speciesAdded", "name", species.getSpeciesDirectoryName());
        });
    }
    
    @Override
    public void onSpeciesRemoved(SpeciesInfo species) {
        final long generation = session.getGeneration();
        SwingUtilities.invokeLater(() -> {
            if (!session.accepts(generation)) return;
            speciesTreePanel.refreshTree();
            speciesInfoPanel.setSpecies(null);
            setStatus("main.status.speciesRemoved", "name", species.getSpeciesDirectoryName());
        });
    }
    
    @Override
    public void onSpeciesUpdated(SpeciesInfo species) {
        final long generation = session.getGeneration();
        SwingUtilities.invokeLater(() -> {
            if (!session.accepts(generation)) return;
            speciesTreePanel.refreshTree();
            if (speciesInfoPanel.getCurrentSpecies() == species) {
                speciesInfoPanel.setSpecies(species);
            }
            setStatus("main.status.speciesUpdated", "name", species.getSpeciesDirectoryName());
        });
    }
    
    @Override
    public void onDataDirectoryChanged(File newDir) {
        SwingUtilities.invokeLater(() -> {
            if (!session.isActive() || session.getDataRoot() == null
                || !session.getDataRoot().equals(newDir)) return;
            // Model dialogs retain species objects from the old root. Retire
            // them before accepting writes in the replacement session.
            for (Window window : session.getOwnedWindows())
                if (!(window instanceof ConfigurationDialog)) window.dispose();
            refreshData();
            setStatus("main.status.dataDirectoryChanged", "path", newDir.getAbsolutePath());
            
            // Update status panel
            removeAll();
            setupLayout();
            revalidate();
            repaint();
        });
    }
    
    
    /**
     * Main method for running as standalone application
     */
    /**
     * Get the species manager for external access (e.g., from Gene Viewer)
     */
    public SpeciesManager getSpeciesManager() {
        return speciesManager;
    }

    public HubSession getHubSession() { return session; }

    @Override public boolean requestClose(Component parentForDialog) {
        // Asynchronous callers use requestCloseAsync. Synchronous callers must
        // keep the page until its completion has actually been observed.
        return session.getState() == HubSession.State.CLOSED;
    }

    @Override public CompletionStage<Boolean> requestCloseAsync(Component parentForDialog) {
        if (session.isActive() && session.hasRunningTasks()) {
            int answer = JOptionPane.showOptionDialog(parentForDialog,
                I18n.t("main.close.tasksRunning"),
                I18n.t("main.close.title"), JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE, null,
                new Object[]{I18n.t("main.close.waitAndClose"), I18n.t("main.close.keepOpen")},
                I18n.t("main.close.keepOpen"));
            if (answer != JOptionPane.YES_OPTION)
                return java.util.concurrent.CompletableFuture.completedFuture(Boolean.FALSE);
        }
        setStatus("main.status.closing");
        citationNotice.dispose();
        disableTree(this);
        for (Window window : session.getOwnedWindows()) disableTree(window);
        return session.closeAsync();
    }

    private static void disableTree(Component component) {
        component.setEnabled(false);
        if (component instanceof Container)
            for (Component child : ((Container) component).getComponents()) disableTree(child);
    }
    
    public static void main(String[] args) {
        RuntimeLogManager.initialize();
        I18n.initialize();
        SwingUtilities.invokeLater(() -> {
            // Use default Swing look and feel
            
            // Create main frame
            JFrame frame = new JFrame("SimpleGenomeHub");
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.setSize(1510, 860);
            frame.setLocationRelativeTo(null);
            
            // Add main panel
            SimpleGenomeHubMainPanel mainPanel = new SimpleGenomeHubMainPanel(HubHostContext.standalone(frame));
            frame.add(mainPanel);
            frame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosing(java.awt.event.WindowEvent event) {
                    mainPanel.requestCloseAsync(frame).whenComplete((closed, failure) ->
                        SwingUtilities.invokeLater(() -> {
                            if (failure != null) JOptionPane.showMessageDialog(frame,
                                failure.getMessage(), "Cannot close Hub", JOptionPane.ERROR_MESSAGE);
                            else if (Boolean.TRUE.equals(closed)) {
                                frame.dispose();
                                System.exit(0);
                            }
                        }));
                }
            });
            
            // Set window icon (if available)
            try {
                File iconFile = ApplicationLayout.findFirstExistingAppFile("assets/icons/app.png");
                if (iconFile != null) frame.setIconImage(new ImageIcon(iconFile.getAbsolutePath()).getImage());
            } catch (Exception e) {
                // Ignore icon loading errors
            }
            
            frame.setVisible(true);
        });
    }
}
