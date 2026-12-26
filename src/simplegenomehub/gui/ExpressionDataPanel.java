/*
 * Expression Data Management Panel
 * Displays and manages imported expression experiments
 */
package simplegenomehub.gui;

import simplegenomehub.i18n.I18n;
import simplegenomehub.model.*;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Panel for managing expression experiments and data
 * 
 * @author SimpleGenomeHub
 */
public class ExpressionDataPanel extends JDialog {
    
    private static final Logger logger = Logger.getLogger(ExpressionDataPanel.class.getName());
    
    private SpeciesInfo targetSpecies;
    private List<ExpressionExperiment> experiments;
    
    // UI Components
    private JTable experimentsTable;
    private ExperimentTableModel tableModel;
    private JTextArea detailsArea;
    private JButton deleteButton;
    private JButton exportButton;
    private JButton browseMatrixButton;
    private JButton filterGenesButton;
    private JButton dataTypeButton;
    private JButton refreshButton;
    private JPanel tablePanel;
    private ExpressionExperimentLoader.LoadResult loadResult;
    private boolean loading;
    private long loadGeneration;
    
    /**
     * Constructor
     */
    public ExpressionDataPanel(Window parent, SpeciesInfo species) {
        super(parent, I18n.t("dialog.expressionData.title", "name", species.getSpeciesName()), ModalityType.MODELESS);
        this.targetSpecies = species;
        simplegenomehub.runtime.HubSession.attach(this, simplegenomehub.runtime.HubSession.forDataPath(species.getSpeciesDir()));
        this.experiments = new ArrayList<>();
        
        initializeComponents();
        setupLayout();
        setupEventHandlers();
        
        setSize(800, 600);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        loadExpressionExperiments();
    }
    
    /**
     * Load expression experiments from species directory
     */
    private void loadExpressionExperiments() {
        final long generation = ++loadGeneration;
        loading = true;
        updateButtons();
        detailsArea.setText(I18n.t("dialog.expressionData.status.loading"));
        simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void> worker =
            new simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void>() {
                @Override protected ExpressionExperimentLoader.LoadResult doInBackground() {
                    return ExpressionExperimentLoader.load(targetSpecies);
                }
                @Override protected void done() {
                    if (!isPresentationCurrent() || generation != loadGeneration) return;
                    try { applyLoadedExperiments(get()); }
                    catch (Exception failure) { detailsArea.setText(I18n.t("dialog.expressionData.status.loadFailed", "error", failure.getMessage())); }
                    finally { loading = false; updateButtons(); }
                }
            };
        simplegenomehub.runtime.HubSession.execute(this, worker);
    }

    private void applyLoadedExperiments(ExpressionExperimentLoader.LoadResult loaded) {
        loadResult = loaded;
        experiments = new ArrayList<>(loaded.getExperiments());
        tableModel.fireTableDataChanged();
        SimpleGenomeHubUi.setTitledBorderTitle(tablePanel, "Expression Experiments (" + experiments.size() + ")");
        refreshDetailsArea();
        updateButtons();
        logger.info(loaded.getSummary());
    }
    
    /**
     * Initialize components
     */
    private void initializeComponents() {
        // Create table model and table
        tableModel = new ExperimentTableModel();
        experimentsTable = new JTable(tableModel);
        experimentsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        experimentsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                refreshDetailsArea();
                updateButtons();
            }
        });
        
        // Set up table appearance
        experimentsTable.setRowHeight(25);
        experimentsTable.getColumnModel().getColumn(0).setPreferredWidth(200); // Name
        experimentsTable.getColumnModel().getColumn(1).setPreferredWidth(100); // Type
        experimentsTable.getColumnModel().getColumn(2).setPreferredWidth(80);  // Genes
        experimentsTable.getColumnModel().getColumn(3).setPreferredWidth(80);  // Samples
        experimentsTable.getColumnModel().getColumn(4).setPreferredWidth(120); // Import Date
        
        // Details area
        detailsArea = new JTextArea(8, 50);
        detailsArea.setEditable(false);
        detailsArea.setFont(SimpleGenomeHubStyle.FONT_MONOSPACED_PLAIN_12);
        detailsArea.setBorder(BorderFactory.createLoweredBevelBorder());
        
        // Action buttons
        dataTypeButton = new JButton(I18n.t("dialog.expressionData.button.setDataType"));
        dataTypeButton.setEnabled(false);
        dataTypeButton.addActionListener(e -> chooseLegacyDataType());
        deleteButton = new JButton(I18n.t("dialog.expressionData.button.deleteExperiment"));
        exportButton = new JButton(I18n.t("dialog.expressionData.button.exportData"));
        browseMatrixButton = new JButton(I18n.t("dialog.expressionData.button.browseMatrix"));
        filterGenesButton = new JButton(I18n.t("dialog.expressionData.button.exploreGeneExpression"));
        refreshButton = new JButton(I18n.t("common.refresh"));
        refreshButton.addActionListener(e -> {
            ExpressionExperimentLoader.invalidate(targetSpecies);
            loadExpressionExperiments();
        });

        // Initially disable buttons that require selection
        deleteButton.setEnabled(false);
        exportButton.setEnabled(false);
        browseMatrixButton.setEnabled(false);
        filterGenesButton.setEnabled(false);
    }
    
    /**
     * Setup layout
     */
    private void setupLayout() {
        setLayout(new BorderLayout(10, 10));
        
        // Top: Instructions
        JLabel instructionLabel = new JLabel(I18n.t("dialog.expressionData.instructions"));
        instructionLabel.setBorder(BorderFactory.createEmptyBorder(10, 10, 5, 10));
        add(instructionLabel, BorderLayout.NORTH);
        
        // Center: Split pane with table and details
        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        SimpleGenomeHubUi.styleSplitPane(splitPane);
        
        // Top of split: Experiments table
        tablePanel = new JPanel(new BorderLayout());
        tablePanel.setBorder(new TitledBorder(I18n.t("dialog.expressionData.section.experiments", "count", experiments.size())));
        
        JScrollPane tableScrollPane = new JScrollPane(experimentsTable);
        tableScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        tablePanel.add(tableScrollPane, BorderLayout.CENTER);
        
        splitPane.setTopComponent(tablePanel);
        
        // Bottom of split: Details area
        JPanel detailsPanel = new JPanel(new BorderLayout());
        detailsPanel.setBorder(new TitledBorder(I18n.t("dialog.expressionData.section.details")));
        
        JScrollPane detailsScrollPane = new JScrollPane(detailsArea);
        detailsScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        detailsPanel.add(detailsScrollPane, BorderLayout.CENTER);
        
        splitPane.setBottomComponent(detailsPanel);
        splitPane.setDividerLocation(300);
        splitPane.setResizeWeight(0.6);
        
        add(splitPane, BorderLayout.CENTER);
        
        // Bottom: Action buttons
        JPanel buttonPanel = new JPanel(new GridLayout(2, 1));
        JPanel matrixButtons = new JPanel(new FlowLayout());
        matrixButtons.add(dataTypeButton);
        matrixButtons.add(browseMatrixButton);
        matrixButtons.add(filterGenesButton);
        JPanel fileButtons = new JPanel(new FlowLayout());
        fileButtons.add(refreshButton);
        fileButtons.add(exportButton);
        fileButtons.add(deleteButton);
        buttonPanel.add(matrixButtons);
        buttonPanel.add(fileButtons);

        add(buttonPanel, BorderLayout.SOUTH);
    }
    
    /**
     * Setup event handlers
     */
    private void setupEventHandlers() {
        deleteButton.addActionListener(e -> deleteSelectedExperiment());
        exportButton.addActionListener(e -> exportSelectedExperiment());
        browseMatrixButton.addActionListener(e -> browseMatrix());
        filterGenesButton.addActionListener(e -> filterGenes());
    }
    
    /**
     * Update details area with selected experiment info
     */
    private void updateDetailsArea() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            StringBuilder details = new StringBuilder();

            details.append(I18n.t("dialog.expressionData.details.heading")).append("\n");
            details.append("==================\n\n");
            details.append(I18n.t("dialog.expressionData.details.id",
                "value", experiment.getExperimentId())).append("\n");
            details.append(I18n.t("dialog.expressionData.details.name",
                "value", experiment.getTitle())).append("\n");
            details.append(I18n.t("dialog.expressionData.details.type",
                "value", experiment.getExperimentType())).append("\n");
            details.append(I18n.t("dialog.expressionData.details.description",
                "value", experiment.getDescription() != null
                    ? experiment.getDescription()
                    : I18n.t("dialog.expressionData.details.noDescription"))).append("\n");
            details.append(I18n.t("dialog.expressionData.details.importTime",
                "value", experiment.getImportTime().format(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))).append("\n\n");

            details.append(I18n.t("dialog.expressionData.details.matricesHeading")).append("\n");
            details.append("=============\n");
            List<ExpressionMatrix> matrices = experiment.getMatrices();
            if (matrices.isEmpty()) {
                details.append(I18n.t("dialog.expressionData.details.noMatrices")).append("\n");
            } else {
                for (ExpressionMatrix matrix : matrices) {
                    details.append("• ").append(matrix.getName())
                           .append(" (").append(matrix.getDataType().getShortName()).append(")\n");
                    details.append(I18n.t("dialog.expressionData.details.genes",
                        "count", matrix.getGeneCount())).append("\n");
                    details.append(I18n.t("dialog.expressionData.details.samples",
                        "count", matrix.getSampleCount())).append("\n");
                    details.append(I18n.t("dialog.expressionData.details.source",
                        "value", matrix.getSourceFile() != null
                            ? matrix.getSourceFile().getName()
                            : I18n.t("dialog.expressionData.details.unknown"))).append("\n");
                    if (matrix.getNotes() != null && !matrix.getNotes().trim().isEmpty()) {
                        details.append(I18n.t("dialog.expressionData.details.notes",
                            "value", matrix.getNotes())).append("\n");
                    }
                    details.append("\n");
                }
            }

            details.append(I18n.t("dialog.expressionData.details.sampleHeading")).append("\n");
            details.append("==================\n");
            List<String> sampleNames = experiment.getSampleNames();
            if (sampleNames.isEmpty()) {
                details.append(I18n.t("dialog.expressionData.details.noSamples")).append("\n");
            } else {
                details.append(I18n.t("dialog.expressionData.details.totalSamples",
                    "count", sampleNames.size())).append("\n");
                details.append(I18n.t("dialog.expressionData.details.sampleNames",
                    "value", sampleNames.size() <= 10
                        ? String.join(", ", sampleNames)
                        : String.join(", ", sampleNames.subList(0, 10))
                            + I18n.t("dialog.expressionData.details.more",
                                "count", sampleNames.size() - 10))).append("\n");
            }

            detailsArea.setText(details.toString());
            detailsArea.setCaretPosition(0); // Scroll to top
        } else {
            detailsArea.setText(I18n.t("dialog.expressionData.placeholder.noSelection"));
        }
    }
    
    /**
     * Update button states based on selection
     */
    private void updateButtons() {
        int selected = experimentsTable.getSelectedRow();
        boolean hasSelection = !loading && selected >= 0 && selected < experiments.size();
        boolean hasMatrix = hasSelection && !experiments.get(selected).getMatrices().isEmpty();
        dataTypeButton.setEnabled(hasSelection && selected < experiments.size()
            && experiments.get(selected).getStoredDataType() == null);
        deleteButton.setEnabled(hasSelection);
        exportButton.setEnabled(hasMatrix);
        browseMatrixButton.setEnabled(hasMatrix);
        filterGenesButton.setEnabled(hasMatrix);
        refreshButton.setEnabled(!loading);
        experimentsTable.setEnabled(!loading);
    }
    
    /**
     * Delete selected experiment
     */
    private void deleteSelectedExperiment() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            
            int result = JOptionPane.showConfirmDialog(this,
                I18n.t("dialog.expressionData.message.confirmDelete", "name", experiment.getTitle()),
                I18n.t("dialog.expressionData.dialogTitle.confirmDelete"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            
            if (result == JOptionPane.YES_OPTION) {
                loading = true;
                updateButtons();
                simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void> worker =
                    new simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void>() {
                    @Override protected ExpressionExperimentLoader.LoadResult doInBackground() throws Exception {
                        File expressionDir = targetSpecies.getExpressionDir();
                        String id = experiment.getExperimentId();
                        simplegenomehub.util.fileio.FileSetTransaction.commit(java.util.Collections.emptyMap(),
                            java.util.Arrays.asList(new File(expressionDir, id + ".metadata.json").toPath(),
                                new File(expressionDir, id + ".matrix.tsv").toPath()));
                        targetSpecies.removeExpressionExperiment(id);
                        ExpressionExperimentLoader.invalidate(targetSpecies);
                        return ExpressionExperimentLoader.load(targetSpecies);
                    }
                    @Override protected void done() {
                        try {
                            if (!isPresentationCurrent()) return;
                            applyLoadedExperiments(get());
                            JOptionPane.showMessageDialog(ExpressionDataPanel.this,
                                I18n.t("dialog.expressionData.message.deleteSuccess"),
                                I18n.t("dialog.expressionData.dialogTitle.deleteComplete"), JOptionPane.INFORMATION_MESSAGE);
                        } catch (Exception failure) {
                            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                            JOptionPane.showMessageDialog(ExpressionDataPanel.this,
                                I18n.t("dialog.expressionData.message.deleteError", "error", cause.getMessage()),
                                I18n.t("dialog.expressionData.dialogTitle.deleteError"), JOptionPane.ERROR_MESSAGE);
                        } finally { loading = false; updateButtons(); }
                    }
                };
                simplegenomehub.runtime.HubSession.execute(this, worker);
            }
        }
    }
    
    /**
     * Export selected experiment data
     */
    private void exportSelectedExperiment() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            
            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle(I18n.t("dialog.expressionData.dialogTitle.exportExpressionData"));
            fileChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            
            if (fileChooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                File targetDir = fileChooser.getSelectedFile();
                
                try {
                    // Export matrices
                    List<ExpressionMatrix> matrices = experiment.getMatrices();
                    int exportCount = 0;
                    
                    for (ExpressionMatrix matrix : matrices) {
                        String filename = experiment.getExperimentId() + "_" + 
                                        matrix.getDataType().getShortName().toLowerCase() + ".tsv";
                        File exportFile = new File(targetDir, filename);
                        
                        if (matrix.saveToFile(exportFile)) {
                            exportCount++;
                        }
                    }
                    
                    // Export metadata
                    File metadataExportFile = new File(targetDir, experiment.getExperimentId() + "_metadata.json");
                    experiment.saveMetadata(metadataExportFile);
                    
                    JOptionPane.showMessageDialog(this,
                        I18n.t("dialog.expressionData.message.exportSuccess", "count", exportCount, "path", targetDir.getAbsolutePath()),
                        I18n.t("dialog.expressionData.dialogTitle.exportComplete"), JOptionPane.INFORMATION_MESSAGE);
                    
                } catch (Exception e) {
                    logger.warning("Error exporting experiment: " + e.getMessage());
                    JOptionPane.showMessageDialog(this,
                        I18n.t("dialog.expressionData.message.exportError", "error", e.getMessage()),
                        I18n.t("dialog.expressionData.dialogTitle.exportError"), JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    }
    
    /**
     * Browse matrix data in table format
     */
    private void browseMatrix() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            List<ExpressionMatrix> matrices = experiment.getMatrices();
            
            if (matrices.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                    I18n.t("dialog.expressionData.message.noMatrixData"),
                    I18n.t("dialog.expressionData.dialogTitle.noMatrixData"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            // Use the first matrix for browsing
            ExpressionMatrix matrix = matrices.get(0);
            MatrixBrowserDialog browserDialog = new MatrixBrowserDialog(this, matrix);
            browserDialog.setVisible(true);
        }
    }
    
    /**
     * Filter genes using batch gene ID input
     */
    private void filterGenes() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            List<ExpressionMatrix> matrices = experiment.getMatrices();
            
            if (matrices.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                    I18n.t("dialog.expressionData.message.noMatrixData"),
                    I18n.t("dialog.expressionData.dialogTitle.noMatrixData"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            // Use the first matrix for filtering
            ExpressionMatrix matrix = matrices.get(0);
            GeneFilterDialog filterDialog = new GeneFilterDialog(this, targetSpecies, matrix);
            filterDialog.setVisible(true);
        }
    }

    private void chooseLegacyDataType() {
        int row = experimentsTable.getSelectedRow();
        if (row < 0 || row >= experiments.size()) return;
        final ExpressionExperiment experiment = experiments.get(row);
        if (experiment.getStoredDataType() != null) return;
        Object selected = JOptionPane.showInputDialog(this,
            I18n.t("dialog.expressionData.message.legacyTypePrompt"),
            I18n.t("dialog.expressionData.dialogTitle.setDataType"), JOptionPane.QUESTION_MESSAGE, null,
            ExpressionMatrix.DataType.values(), null);
        if (!(selected instanceof ExpressionMatrix.DataType)) return;
        loading = true;
        updateButtons();
        simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void> worker =
            new simplegenomehub.runtime.HubWorker<ExpressionExperimentLoader.LoadResult, Void>() {
            private volatile boolean dataTypeSaved;

            @Override protected ExpressionExperimentLoader.LoadResult doInBackground() throws Exception {
                experiment.saveExplicitDataType((ExpressionMatrix.DataType) selected);
                dataTypeSaved = true;
                ExpressionExperimentLoader.invalidate(targetSpecies);
                return ExpressionExperimentLoader.load(targetSpecies);
            }
            @Override protected void done() {
                try {
                    if (!isPresentationCurrent()) return;
                    applyLoadedExperiments(get());
                } catch (Exception failure) {
                    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                    logger.log(Level.WARNING, dataTypeSaved
                        ? "Expression data type saved, but refreshing experiments failed"
                        : "Unable to save expression data type", failure);
                    if (dataTypeSaved) {
                        JOptionPane.showMessageDialog(ExpressionDataPanel.this,
                            I18n.t("dialog.expressionData.message.dataTypeSavedRefreshFailed",
                                "error", cause.getMessage()),
                            I18n.t("dialog.expressionData.dialogTitle.dataTypeSavedRefreshFailed"),
                            JOptionPane.WARNING_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(ExpressionDataPanel.this, cause.getMessage(),
                            I18n.t("dialog.expressionData.dialogTitle.unableToSaveDataType"),
                            JOptionPane.ERROR_MESSAGE);
                    }
                } finally { loading = false; updateButtons(); }
            }
        };
        simplegenomehub.runtime.HubSession.execute(this, worker);
    }

    /**
     * Selects an experiment by id so its details are visible immediately after an import.
     * Called by {@link ImportWorkspaceLauncher}; an unknown or missing id leaves the table
     * unselected instead of failing.
     */
    public void selectExperiment(String experimentId) {
        if (experimentId == null) {
            return;
        }
        for (int row = 0; row < experiments.size(); row++) {
            if (experimentId.equals(experiments.get(row).getExperimentId())) {
                experimentsTable.setRowSelectionInterval(row, row);
                experimentsTable.scrollRectToVisible(experimentsTable.getCellRect(row, 0, true));
                experimentsTable.requestFocusInWindow();
                return;
            }
        }
        logger.warning("Imported experiment " + experimentId + " was not found in the experiment list");
    }

    private void refreshDetailsArea() {
        int selectedRow = experimentsTable.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < experiments.size()) {
            ExpressionExperiment experiment = experiments.get(selectedRow);
            String details = ExpressionExperimentDisplaySupport.buildExperimentDetailsText(experiment);
            if (loadResult != null && !loadResult.getIssues().isEmpty()) details += "\nLOADING DETAILS\n" + loadResult.getDetails();
            detailsArea.setText(details);
            detailsArea.setCaretPosition(0);
        } else {
            detailsArea.setText(loadResult != null ? loadResult.getDetails()
                : I18n.t("dialog.expressionData.placeholder.noSelection"));
        }
    }
    
    /**
     * Table model for experiments
     */
    private class ExperimentTableModel extends AbstractTableModel {
        private final String[] columnNames = {"Experiment Name", "Type", "Genes", "Samples", "Import Date"};
        
        @Override
        public int getRowCount() {
            return experiments.size();
        }
        
        @Override
        public int getColumnCount() {
            return columnNames.length;
        }
        
        @Override
        public String getColumnName(int column) {
            return columnNames[column];
        }
        
        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            if (rowIndex >= experiments.size()) return null;
            
            ExpressionExperiment experiment = experiments.get(rowIndex);
            
            switch (columnIndex) {
                case 0: return experiment.getTitle();
                case 1: {
                    // Display matrix data types instead of experiment type
                    List<ExpressionMatrix> matrices = experiment.getMatrices();
                    if (matrices.isEmpty()) {
                        return "N/A";
                    } else if (matrices.size() == 1) {
                        return matrices.get(0).getDataType().getShortName();
                    } else {
                        // Multiple matrices, show all types
                        Set<String> types = new HashSet<>();
                        for (ExpressionMatrix matrix : matrices) {
                            types.add(matrix.getDataType().getShortName());
                        }
                        return String.join(", ", types);
                    }
                }
                case 2: {
                    int totalGenes = experiment.getMatrices().stream()
                        .mapToInt(ExpressionMatrix::getGeneCount)
                        .max().orElse(0);
                    return totalGenes > 0 ? String.valueOf(totalGenes) : "N/A";
                }
                case 3: return String.valueOf(experiment.getSampleNames().size());
                case 4: return experiment.getImportTime().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"));
                default: return null;
            }
        }
        
        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return String.class;
        }
    }
}
