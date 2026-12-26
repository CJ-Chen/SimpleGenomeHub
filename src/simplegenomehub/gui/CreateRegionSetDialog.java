package simplegenomehub.gui;

import simplegenomehub.runtime.HubWorker;

import simplegenomehub.i18n.I18n;
import simplegenomehub.model.SpeciesInfo;
import simplegenomehub.util.fileio.SetNoteSupport;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

final class CreateRegionSetDialog extends JDialog {

    private static final Logger logger = Logger.getLogger(CreateRegionSetDialog.class.getName());
    private static final String REGION_SET_TEMPLATE = GeneSetFileSupport.REGION_SET_HEADER + "\n"
        + "ChrName1 StartPos EndPos\n"
        + "ChrName2 StartPos EndPos\n"
        + "...";

    private final SpeciesInfo species;
    private final Runnable onCreateSuccess;
    private final JTextField regionSetNameField;
    private final JTextArea regionSetArea;
    private final JButton createButton;
    private final JButton noteButton;
    private volatile boolean regionSetCreated;
    private boolean showingTemplate;
    private Map<String, SetNoteSupport.Note> pendingNotes = new LinkedHashMap<>();

    CreateRegionSetDialog(Window parent, SpeciesInfo species, Runnable onCreateSuccess) {
        super(parent, I18n.t("dialog.createRegionSet.title"), ModalityType.MODELESS);
        simplegenomehub.runtime.HubSession.attach(this, simplegenomehub.runtime.HubSession.forComponent(parent));
        this.species = species;
        simplegenomehub.runtime.HubSession.attach(this, simplegenomehub.runtime.HubSession.forDataPath(species.getSpeciesDir()));
        this.onCreateSuccess = onCreateSuccess;
        this.regionSetNameField = new JTextField();
        this.regionSetArea = new JTextArea(14, 48);
        this.createButton = new JButton(I18n.t("dialog.createRegionSet.button.create"));
        this.noteButton = new JButton(I18n.t("dialog.createRegionSet.button.note"));

        initializeComponents();
        setupLayout();
        setupEventHandlers();
        installTemplateText();

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(640, 520);
        setMinimumSize(new Dimension(560, 460));
        setLocationRelativeTo(parent);
    }

    private void initializeComponents() {
        regionSetNameField.setFont(SimpleGenomeHubStyle.FONT_SANS_PLAIN_12);
        regionSetNameField.setPreferredSize(SimpleGenomeHubStyle.SIZE_FIELD_260_X_30);

        regionSetArea.setFont(SimpleGenomeHubStyle.FONT_MONOSPACED_PLAIN_12);
        regionSetArea.setLineWrap(false);
        regionSetArea.setWrapStyleWord(false);
        regionSetArea.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(SimpleGenomeHubUi.CARD_BORDER, 1),
            BorderFactory.createEmptyBorder(8, 8, 8, 8)
        ));

        createButton.setEnabled(false);
        createButton.setBackground(SimpleGenomeHubStyle.DIALOG_PRIMARY_BUTTON);
        createButton.setForeground(SimpleGenomeHubStyle.DIALOG_PRIMARY_BUTTON_TEXT);
        createButton.setFocusPainted(false);
        createButton.setPreferredSize(new Dimension(120, 38));

        noteButton.setEnabled(false);
        noteButton.setBackground(SimpleGenomeHubStyle.DIALOG_SECONDARY_BUTTON);
        noteButton.setForeground(SimpleGenomeHubStyle.DIALOG_SECONDARY_BUTTON_TEXT);
        noteButton.setFocusPainted(false);
        noteButton.setPreferredSize(new Dimension(120, 38));
        noteButton.setToolTipText(I18n.t("dialog.createRegionSet.tip.note"));
    }

    private void setupLayout() {
        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        root.setBackground(SimpleGenomeHubUi.DIALOG_BACKGROUND);

        JPanel formPanel = new JPanel(new BorderLayout(0, 10));
        formPanel.setOpaque(false);

        JPanel namePanel = new JPanel(new BorderLayout(0, 6));
        namePanel.setOpaque(false);
        JLabel nameLabel = new JLabel(I18n.t("dialog.createRegionSet.label.name"));
        nameLabel.setFont(SimpleGenomeHubStyle.FONT_SANS_BOLD_12);
        namePanel.add(nameLabel, BorderLayout.NORTH);
        namePanel.add(regionSetNameField, BorderLayout.CENTER);
        formPanel.add(namePanel, BorderLayout.NORTH);

        JPanel regionPanel = new JPanel(new BorderLayout(0, 6));
        regionPanel.setOpaque(false);
        JLabel regionLabel = new JLabel(I18n.t("dialog.createRegionSet.label.regionSet"));
        regionLabel.setFont(SimpleGenomeHubStyle.FONT_SANS_BOLD_12);
        JScrollPane scrollPane = new JScrollPane(regionSetArea);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        regionPanel.add(regionLabel, BorderLayout.NORTH);
        regionPanel.add(scrollPane, BorderLayout.CENTER);
        formPanel.add(regionPanel, BorderLayout.CENTER);

        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        actionPanel.setOpaque(false);
        actionPanel.add(noteButton);
        actionPanel.add(createButton);

        root.add(formPanel, BorderLayout.CENTER);
        root.add(actionPanel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void setupEventHandlers() {
        DocumentListener updateListener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateCreateButtonState();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateCreateButtonState();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                updateCreateButtonState();
            }
        };

        regionSetNameField.getDocument().addDocumentListener(updateListener);
        regionSetArea.getDocument().addDocumentListener(updateListener);
        regionSetArea.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (showingTemplate) {
                    regionSetArea.setText("");
                    regionSetArea.setForeground(STAT_TEXT_COLOR());
                    showingTemplate = false;
                }
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (regionSetArea.getText().trim().isEmpty()) {
                    installTemplateText();
                }
            }
        });
        createButton.addActionListener(e -> createRegionSet());
        noteButton.addActionListener(e -> editNotes());
    }

    private void installTemplateText() {
        showingTemplate = true;
        regionSetArea.setForeground(new Color(142, 150, 164));
        regionSetArea.setText(REGION_SET_TEMPLATE);
        regionSetArea.setCaretPosition(0);
        updateCreateButtonState();
    }

    private void updateCreateButtonState() {
        boolean hasName = !regionSetNameField.getText().trim().isEmpty();
        boolean hasContent = !showingTemplate && GeneSetFileSupport.hasRegionEntries(regionSetArea.getText());
        createButton.setEnabled(hasName && hasContent);
        noteButton.setEnabled(hasContent);
    }

    /**
     * Opens the note editor for the regions currently typed. The area is only parsed so the
     * cards can be labelled; nothing is validated here.
     */
    private void editNotes() {
        List<String> regionKeys = currentRegionKeys();
        if (regionKeys == null || regionKeys.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.noRegions"),
                I18n.t("dialog.createRegionSet.dialogTitle.noRegions"),
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String regionSetName = regionSetNameField.getText().trim();
        Map<String, SetNoteSupport.Note> editedNotes = SetNoteUiSupport.editNotes(
            this,
            I18n.t("dialog.createRegionSet.notesTitle", "name",
                regionSetName.isEmpty()
                    ? I18n.t("dialog.createRegionSet.name.defaultRegionSet")
                    : regionSetName),
            regionKeys,
            pendingNotes
        );
        if (editedNotes != null) {
            pendingNotes = editedNotes;
        }
    }

    /** {@code Chr:start-end} keys of the typed regions; null when the text is not usable yet. */
    private List<String> currentRegionKeys() {
        List<GeneSetFileSupport.RegionEntry> entries;
        try {
            entries = GeneSetFileSupport.parseRegionEntries(regionSetArea.getText());
        } catch (IllegalArgumentException ex) {
            return null;
        }
        return regionKeysOf(entries);
    }

    private List<String> regionKeysOf(List<GeneSetFileSupport.RegionEntry> entries) {
        List<String> keys = new ArrayList<>(entries.size());
        for (GeneSetFileSupport.RegionEntry entry : entries) {
            keys.add(SetNoteSupport.regionKey(entry.getChromosomeName(), entry.getStartPos(), entry.getEndPos()));
        }
        return keys;
    }

    private void createRegionSet() {
        String regionSetName = regionSetNameField.getText().trim();
        if (regionSetName.isEmpty() || showingTemplate) {
            return;
        }

        if (GeneSetFileSupport.containsInvalidFileNameChars(regionSetName)) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.invalidName"),
                I18n.t("dialog.createRegionSet.dialogTitle.invalidName"),
                JOptionPane.WARNING_MESSAGE);
            return;
        }

        List<GeneSetFileSupport.RegionEntry> regionEntries;
        try {
            regionEntries = GeneSetFileSupport.parseRegionEntries(regionSetArea.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this,
                ex.getMessage(),
                I18n.t("dialog.createRegionSet.dialogTitle.invalidRegionSet"),
                JOptionPane.WARNING_MESSAGE);
            return;
        }

        File geneSetDir = species.getGeneSetDir();
        if (geneSetDir == null && !species.createDirectoryStructure()) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.initDirectoryFailed"),
                I18n.t("dialog.createRegionSet.dialogTitle.directoryError"),
                JOptionPane.ERROR_MESSAGE);
            return;
        }

        geneSetDir = species.getGeneSetDir();
        if (geneSetDir == null) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.directoryUnavailable"),
                I18n.t("dialog.createRegionSet.dialogTitle.directoryError"),
                JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (!geneSetDir.exists() && !geneSetDir.mkdirs()) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.createDirectoryFailed",
                    "path", geneSetDir.getAbsolutePath()),
                I18n.t("dialog.createRegionSet.dialogTitle.directoryError"),
                JOptionPane.ERROR_MESSAGE);
            return;
        }

        File outputFile = new File(geneSetDir,
            GeneSetFileSupport.buildStandardFileName(regionSetName, GeneSetFileSupport.SetKind.REGION));
        if (outputFile.exists()) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.nameConflict"),
                I18n.t("dialog.createRegionSet.dialogTitle.nameConflict"),
                JOptionPane.WARNING_MESSAGE);
            return;
        }

        File statsFile = species.getStatsFile();
        if (statsFile == null || !statsFile.exists()) {
            JOptionPane.showMessageDialog(this,
                I18n.t("dialog.createRegionSet.message.statsMissing"),
                I18n.t("dialog.createRegionSet.dialogTitle.statsMissing"),
                JOptionPane.WARNING_MESSAGE);
            return;
        }

        final Map<String, SetNoteSupport.Note> notesSnapshot = new LinkedHashMap<>(pendingNotes);
        setControlsEnabled(false);

        HubWorker<List<String>, Void> worker = new HubWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() throws Exception {
                Map<String, Long> chromosomeSizes = GeneSetFileSupport.loadChromosomeSizesFromStats(statsFile);
                List<String> validationErrors = GeneSetFileSupport.validateRegionEntries(regionEntries, chromosomeSizes);
                if (validationErrors.isEmpty()) {
                    if (isCancelled()) throw new java.util.concurrent.CancellationException();
                    List<String> savedKeys = regionKeysOf(regionEntries);
                    GeneSetFileSupport.writeSetAndNotes(outputFile,
                        GeneSetFileSupport.formatRegionSetContent(regionEntries), savedKeys,
                        SetNoteUiSupport.alignToSavedIds(savedKeys, null, notesSnapshot, savedKeys), null);
                    regionSetCreated = true;
                }
                return validationErrors;
            }

            @Override
            protected void done() {
                try {
                    if (!isPresentationCurrent()) return;
                    if (!CreateRegionSetDialog.this.isDisplayable()) {
                        return;
                    }

                    try {
                        List<String> validationErrors = get();
                        if (!validationErrors.isEmpty()) {
                            JTextArea errorArea = new JTextArea(String.join("\n", validationErrors), 12, 42);
                            errorArea.setEditable(false);
                            errorArea.setFont(SimpleGenomeHubStyle.FONT_MONOSPACED_PLAIN_12);
                            JOptionPane.showMessageDialog(
                                CreateRegionSetDialog.this,
                                new JScrollPane(errorArea),
                                I18n.t("dialog.createRegionSet.dialogTitle.validationFailed"),
                                JOptionPane.WARNING_MESSAGE
                            );
                            return;
                        }

                        // The background task committed the validated file before completing.
                        regionSetCreated = true;
                        JOptionPane.showMessageDialog(CreateRegionSetDialog.this,
                            I18n.t("dialog.createRegionSet.message.created", "file", outputFile.getName()),
                            I18n.t("dialog.createRegionSet.dialogTitle.createComplete"),
                            JOptionPane.INFORMATION_MESSAGE);
                        dispose();
                        if (onCreateSuccess != null && isPresentationCurrent()) {
                            onCreateSuccess.run();
                        }
                    } catch (Exception ex) {
                        logger.warning("Failed to create region set: " + ex.getMessage());
                        JOptionPane.showMessageDialog(CreateRegionSetDialog.this,
                            I18n.t("dialog.createRegionSet.message.createFailed", "error", ex.getMessage()),
                            I18n.t("dialog.createRegionSet.dialogTitle.createFailed"),
                            JOptionPane.ERROR_MESSAGE);
                    }
                } finally {
                    setControlsEnabled(isPresentationCurrent());
                }
            }
        };

        simplegenomehub.runtime.HubSession.execute(this, worker);
    }

    private void setControlsEnabled(boolean enabled) {
        regionSetNameField.setEnabled(enabled);
        regionSetArea.setEnabled(enabled);
        boolean hasContent = !showingTemplate && GeneSetFileSupport.hasRegionEntries(regionSetArea.getText());
        createButton.setEnabled(enabled
            && !regionSetNameField.getText().trim().isEmpty()
            && hasContent);
        noteButton.setEnabled(enabled && hasContent);
    }

    private Color STAT_TEXT_COLOR() {
        return new Color(76, 84, 99);
    }

    boolean isRegionSetCreated() {
        return regionSetCreated;
    }
}
