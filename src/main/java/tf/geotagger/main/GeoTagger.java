/*
 * Copyright (c) 2014ff Thomas Feuster
 * All rights reserved.
 * 
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * 1. Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in the
 *    documentation and/or other materials provided with the distribution.
 * 3. The name of the author may not be used to endorse or promote products
 *    derived from this software without specific prior written permission.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE AUTHOR ``AS IS'' AND ANY EXPRESS OR
 * IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY DIRECT, INDIRECT,
 * INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 * THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package tf.geotagger.main;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.MultipleSelectionModel;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.Node;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.TransferMode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import tf.exiftool.ExifTool;
import tf.exiftool.ExifToolException;
import tf.geo.LatLon;
import tf.geo.map.MapPopup;
import tf.geo.service.GeoServiceException;
import tf.geo.service.JdkFileDownload;
import tf.geo.service.NearbyPlace;
import tf.geo.service.Place;
import tf.geo.service.ReverseGeocoder;
import tf.geo.service.SrtmDownloader;
import tf.geo.service.SrtmElevationProvider;
import tf.geo.service.SrtmFormat;
import tf.geotagger.edit.ChangeFieldsAction;
import tf.geotagger.edit.ClipboardText;
import tf.geotagger.edit.FieldText;
import tf.geotagger.edit.InfoText;
import tf.geotagger.edit.NearbyFiles;
import tf.geotagger.enrich.AltitudeEnricher;
import tf.geotagger.enrich.AltitudeRun;
import tf.geotagger.enrich.AltitudeSource;
import tf.geotagger.enrich.AltitudeSummary;
import tf.geotagger.enrich.GridCell;
import tf.geotagger.enrich.PlaceChoices;
import tf.geotagger.enrich.PlaceEnricher;
import tf.geotagger.enrich.PlaceRun;
import tf.geotagger.enrich.PlaceSummary;
import tf.geotagger.enrich.PlaceValues;
import tf.geotagger.files.FolderScanner;
import tf.geotagger.metadata.ExifToolLocator;
import tf.geotagger.metadata.MetadataReader;
import tf.geotagger.metadata.MetadataWriter;
import tf.geotagger.metadata.SaveResult;
import tf.geotagger.metadata.SaveSummary;
import tf.geotagger.model.CaptureTime;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.FileFilter;
import tf.geotagger.model.FilterGroup;
import tf.geotagger.model.PhotoInfo;
import tf.geotagger.preview.Preview;
import tf.geotagger.preview.PreviewProvider;
import tf.geotagger.sync.FileScope;
import tf.geotagger.sync.SyncSummary;
import tf.geotagger.sync.TrackSync;
import tf.geotagger.track.GpxCache;
import tf.geotagger.track.GpxTrack;
import tf.geotagger.track.TrackPoint;
import tf.helper.doundo.DoUndoManager;
import tf.helper.general.NodePreferencesStore;
import tf.helper.javafx.ShowAlerts;
import tf.helper.javafx.TableViewPreferences;
import tf.helper.javafx.UsefulKeyCodes;

/**
 * Controller of the main window (GeoTagger.fxml): ExifTool start, folder loading, file list with filters, preview,
 * edit dialog, map / image info, tracks, undo / redo and saving.
 */
public class GeoTagger implements Initializable {
    // "2": the columns changed with plan 4c - TableViewPreferences would put the old widths on the new columns
    private static final String TABLE_PREFERENCES = "mediaTable2";
    private static final DateTimeFormatter CAPTURE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    // style class of cells with a changed, not yet saved value - see GeoTagger.css
    private static final String CHANGED_STYLE = "changed";
    // extracted previews of RAW / HEIC / videos - emptied when GeoTagger ends
    private static final Path PREVIEW_CACHE = Path.of(System.getProperty("java.io.tmpdir"), "GeoTagger", "preview");
    // ExifTool uses one CPU core - 4 processes read a folder about three times faster (777 files: 19.3 s -> 6.4 s)
    private static final int READ_PROCESSES = Math.min(4, Runtime.getRuntime().availableProcessors());
    // files whose maker notes are read for the camera zone of the sync dialog - reading maker notes is slow
    private static final int MAKER_ZONE_FILES = 20;

    @FXML
    private SplitMenuButton openFolderButton;
    @FXML
    private CheckBox includeSubfoldersCheck;
    @FXML
    private Button saveButton;
    @FXML
    private Button editButton;
    @FXML
    private Button findPlaceButton;
    @FXML
    private Button findAltitudeButton;
    @FXML
    private Button trackSyncButton;
    @FXML
    private Button undoButton;
    @FXML
    private Button redoButton;
    @FXML
    private Button preferencesButton;
    @FXML
    private SplitPane centralSplit;
    @FXML
    private SplitPane leftSplit;
    @FXML
    private SplitPane rightSplit;
    @FXML
    private SplitPane trackSplit;
    @FXML
    private HBox filterBox;
    @FXML
    private TableView<MediaFile> mediaTable;
    @FXML
    private TableColumn<MediaFile, String> nameColumn;
    @FXML
    private TableColumn<MediaFile, String> captureTimeColumn;
    @FXML
    private TableColumn<MediaFile, String> coordinatesColumn;
    @FXML
    private TableColumn<MediaFile, String> altitudeColumn;
    @FXML
    private TableColumn<MediaFile, String> countryCodeColumn;
    @FXML
    private TableColumn<MediaFile, String> countryColumn;
    @FXML
    private TableColumn<MediaFile, String> stateColumn;
    @FXML
    private TableColumn<MediaFile, String> cityColumn;
    @FXML
    private TableColumn<MediaFile, String> sublocationColumn;
    @FXML
    private TableColumn<MediaFile, String> timeOffsetColumn;
    @FXML
    private Label statusLabel;
    @FXML
    private ProgressBar progressBar;
    @FXML
    private PreviewPane previewPane;
    @FXML
    private Tab imageInfoTab;
    @FXML
    private ImageInfoPane imageInfoPane;
    @FXML
    private MapPane mapPane;
    @FXML
    private TrackListPane trackListPane;
    @FXML
    private TrackPointsPane trackPointsPane;

    private final ObservableList<MediaFile> files = FXCollections.observableArrayList();
    private final FilteredList<MediaFile> filteredFiles = new FilteredList<>(files);
    // combinable filters like GeoSetter's filter menu (plan 7) - one button per group
    private final Map<FilterGroup, Button> filterButtons = new EnumMap<>(FilterGroup.class);
    private FileFilter fileFilter = FileFilter.all();
    // "4 of 1150 files" - the result of all filter groups together
    private final Label filterResult = new Label();
    // one worker thread for loading and saving - ExifTool handles one command at a time anyway
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "GeoTagger-worker");
        thread.setDaemon(true);
        return thread;
    });

    private Stage stage;
    // folder the files were loaded from - names are shown relative to it
    private Path folder;
    // volatile: UI tests wait for it from their own thread
    private volatile boolean busy = false;
    // true while refreshFiles() restores the selection - the selection listeners ignore that
    private boolean restoringSelection = false;
    // false while the first file is selected automatically after loading - the map then shows all files
    private boolean panToSelection = true;
    // false until the user selects files after loading - the automatic selection of the first file is no selection
    // for "Find place" (user decision 15.11.2026)
    private boolean selectionByUser = false;
    // "Find place": the service from the preferences - UI tests set a fake
    private Callable<ReverseGeocoder> placeService = PlaceServiceFactory::create;
    // answers per service and language, for this session - filled in the worker thread
    private final Map<String, Map<GridCell, List<NearbyPlace>>> placeCaches = new ConcurrentHashMap<>();
    // "Find altitude": the sources from the preferences, the question before a download and the download itself - UI
    // tests set fakes
    private Callable<AltitudeEnricher> altitudeService = () -> AltitudeServiceFactory.enricher(Thread::sleep);
    private Predicate<AltitudeQuestions.Tiles> confirmDownload = this::confirmDownload;
    private SrtmDownloader srtmDownloader = new SrtmDownloader(new JdkFileDownload());
    // what SrtmDownloader reports for a tile a downloaded block doesn't contain
    private static final String NOT_IN_DOWNLOAD = ": not contained in the download";
    // "format|tile" of tiles a download of this session didn't bring - not asked for again
    private final Set<String> unavailableTiles = new HashSet<>();
    // GPX files the sync dialog read in this session - per file, read again when changed
    private final GpxCache gpxCache = new GpxCache();
    // counts loadFolder calls - results of an older one are dropped
    // volatile: the lens run reads it in the background to stop early (plan 11)
    private volatile int loadGeneration = 0;
    // DoUndoManager is a singleton - its listener is removed in stop(), otherwise it keeps this window alive
    private final ChangeListener<Number> undoListener = (observable, oldValue, newValue) -> updateButtons();
    private ExifTool exifTool;
    private MetadataReader reader;
    private MetadataWriter writer;
    private PreviewProvider previewProvider;
    // links of the image info popup (plan 9)
    private static final String COPY_LINK = "copy";
    private static final String RADIUS_LINK = "radius-";
    // context menu of the file list (plan 9) - one for all rows, prepared for the file of the right click
    private final ContextMenu fileMenu = new ContextMenu();
    private final MenuItem copyCoordinatesItem = menuItem("copyCoordinatesItem", "Copy coordinates");
    private final MenuItem copyImageDataItem = menuItem("copyImageDataItem", "Copy image data");
    private final MenuItem pasteDataItem = menuItem("pasteDataItem", "Paste data");
    private final MenuItem invertSelectionItem = menuItem("invertSelectionItem", "Invert selection");
    private final Menu selectNearbyMenu = new Menu("Select nearby");
    private final MenuItem showInExplorerItem = menuItem("showInExplorerItem", "Show in Explorer");
    private final MenuItem openFileItem = menuItem("openFileItem", "Open with default application");
    // the file of the right click
    private MediaFile menuFile;
    // "Show in Explorer" and "Open with default application" - UI tests set fakes
    private Consumer<Path> showInExplorer = GeoTagger::showInWindowsExplorer;
    private Consumer<Path> openFile = this::openWithDefaultApplication;
    private HostServices hostServices;
    // plan 13: web pages of the help button - UI tests set a fake
    private Consumer<String> openUrl = url -> HelpLinks.open(HelpLinks.DESKTOP, url, text -> ShowAlerts.getInstance()
            .showAlert(Alert.AlertType.INFORMATION, GeoTaggerManager.TITLE, "Online help", text));
    // shown in "About GeoTagger" - read when ExifTool starts, so that About never waits for it
    private String exifToolText = "ExifTool not found";
    // "Copy image data" reads all tags with ExifTool - in the background, one file at a time
    private final ExecutorService clipboardReader = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "GeoTagger-clipboard");
        thread.setDaemon(true);
        return thread;
    });
    // the hint after loading that files got values from their .xmp - null if none did (plan 11)
    private String xmpMessage;
    // warns after loading when .xmp files and files disagree (plan 11b) - UI tests collect the text instead
    private Consumer<String> xmpWarning = text -> ShowAlerts.getInstance().showAlert(Alert.AlertType.WARNING,
            GeoTaggerManager.TITLE, "Values of .xmp files", text);
    // lens names from the maker notes after loading - in the background, the window isn't busy meanwhile (plan 11)
    private final ExecutorService lensReader = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "GeoTagger-lens");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        initFileMenu();
        initTable();
        initFilters();
        initPreview();
        initDetails();
        initMap();
        updateRecentFolders();
        DoUndoManager.getInstance().changeCountProperty().addListener(undoListener);
    }

    /**
     * Called once the stage is shown: restores the layout, starts ExifTool and guards against losing changes.
     *
     * @param stage the main window
     */
    public void lateInitialize(Stage stage) {
        this.stage = stage;
        final Boolean includeSubfolders = GeoTaggerPreferences.INCLUDE_SUBFOLDERS.getAsType();
        includeSubfoldersCheck.setSelected(includeSubfolders);
        final Double centralDivider = GeoTaggerPreferences.RECENT_CENTRAL_DIVIDER_POS.getAsType();
        centralSplit.setDividerPositions(centralDivider);
        final Double leftDivider = GeoTaggerPreferences.RECENT_LEFT_DIVIDER_POS.getAsType();
        leftSplit.setDividerPositions(leftDivider);
        final Double rightDivider = GeoTaggerPreferences.RECENT_RIGHT_DIVIDER_POS.getAsType();
        rightSplit.setDividerPositions(rightDivider);
        final Double trackDivider = GeoTaggerPreferences.RECENT_TRACK_DIVIDER_POS.getAsType();
        trackSplit.setDividerPositions(trackDivider);
        restoreColumns(mediaTable, InfoColumns.create(), GeoTaggerPreferences.store());

        // like GPXEditor - text fields handle ctrl+z themselves, the rest of the window gets undo / redo
        stage.getScene().addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (UsefulKeyCodes.CNTRL_Z.match(event)) {
                undo();
            }
            if (UsefulKeyCodes.CNTRL_Y.match(event)) {
                redo();
            }
        });
        // shortcuts work everywhere in the window, also while typing in a field
        stage.getScene().getAccelerators().put(UsefulKeyCodes.CNTRL_S.getKeyCodeCombination(), () -> {
            if (!busy && writer != null) {
                save();
            }
        });
        stage.getScene().getAccelerators().put(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN), () -> {
            if (!openFolderButton.isDisabled()) {
                openFolder();
            }
        });
        stage.getScene().getAccelerators().put(new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN), this::editSelection);
        stage.setOnCloseRequest(event -> {
            if (busy) {
                // loading or saving - closing now could lose changes
                event.consume();
            } else if (hasUnsavedChanges()) {
                event.consume();
                confirmUnsavedChanges(stage::close);
            }
        });
        initExifTool();
        // the map takes about two seconds - the window is already shown meanwhile
        Platform.runLater(mapPane::start);
    }

    /**
     * Saves the layout and stops background work - called when GeoTagger ends.
     */
    public void stop() {
        GeoTaggerPreferences.RECENT_CENTRAL_DIVIDER_POS.put(centralSplit.getDividerPositions()[0]);
        GeoTaggerPreferences.RECENT_LEFT_DIVIDER_POS.put(leftSplit.getDividerPositions()[0]);
        GeoTaggerPreferences.RECENT_RIGHT_DIVIDER_POS.put(rightSplit.getDividerPositions()[0]);
        GeoTaggerPreferences.RECENT_TRACK_DIVIDER_POS.put(trackSplit.getDividerPositions()[0]);
        GeoTaggerPreferences.INCLUDE_SUBFOLDERS.put(includeSubfoldersCheck.isSelected());
        TableViewPreferences.saveTableViewPreferences(mediaTable, TABLE_PREFERENCES, GeoTaggerPreferences.store());
        DoUndoManager.getInstance().changeCountProperty().removeListener(undoListener);
        worker.shutdownNow();
        previewPane.dispose();
        trackListPane.dispose();
        mapPane.dispose();
        imageInfoPane.dispose();
        clipboardReader.shutdownNow();
        lensReader.shutdownNow();
        closeExifTool();
        if (previewProvider != null) {
            previewProvider.clearCache();
        }
    }

    /**
     * Adds the camera, exposure, file and image columns (hidden until the user shows them) and restores the saved
     * order, widths, visibility and sorting of all columns (plan 10). TableViewPreferences sets width and visibility
     * by position: settings saved before plan 10 know only the columns of the FXML - they are loaded onto those first,
     * and the new columns come after them.
     *
     * @param table the file list with the columns of the FXML
     * @param infoColumns the columns to add
     * @param store where the settings of the table are saved
     */
    // package private: UI tests check both kinds of saved settings
    static void restoreColumns(TableView<MediaFile> table, List<TableColumn<MediaFile, MediaFile>> infoColumns,
            NodePreferencesStore store) {
        final String firstNewColumnKey = TABLE_PREFERENCES + "-ColumnOrder-" + table.getColumns().size();
        final boolean settingsBeforePlan10 = store.get(firstNewColumnKey, "").isEmpty();
        if (!settingsBeforePlan10) {
            table.getColumns().addAll(infoColumns);
        }
        TableViewPreferences.loadTableViewPreferences(table, TABLE_PREFERENCES, store);
        if (settingsBeforePlan10) {
            table.getColumns().addAll(infoColumns);
        }
    }

    private void initTable() {
        final SortedList<MediaFile> sortedFiles = new SortedList<>(filteredFiles);
        sortedFiles.comparatorProperty().bind(mediaTable.comparatorProperty());
        mediaTable.setItems(sortedFiles);
        mediaTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        // columns can be hidden via the menu button in the header - saved with the table preferences
        mediaTable.setTableMenuButtonVisible(true);

        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(displayName(cell.getValue())));
        captureTimeColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(captureTime(cell.getValue())));
        // the values themselves, like GeoSetter - not editable here, see the edit dialog
        valueColumn(coordinatesColumn, file -> FieldText.formatCoordinates(file.latitude(), file.longitude()),
                Field.LATITUDE, Field.LONGITUDE);
        valueColumn(altitudeColumn, file -> FieldText.formatAltitude(file.altitude()), Field.ALTITUDE);
        valueColumn(countryCodeColumn, file -> FieldText.format(Field.COUNTRY_CODE, file.value(Field.COUNTRY_CODE)), Field.COUNTRY_CODE);
        valueColumn(countryColumn, file -> FieldText.format(Field.COUNTRY, file.value(Field.COUNTRY)), Field.COUNTRY);
        valueColumn(stateColumn, file -> FieldText.format(Field.STATE, file.value(Field.STATE)), Field.STATE);
        valueColumn(cityColumn, file -> FieldText.format(Field.CITY, file.value(Field.CITY)), Field.CITY);
        valueColumn(sublocationColumn, file -> FieldText.format(Field.SUBLOCATION, file.value(Field.SUBLOCATION)), Field.SUBLOCATION);
        valueColumn(timeOffsetColumn, file -> FieldText.format(Field.TIME_OFFSET, file.value(Field.TIME_OFFSET)), Field.TIME_OFFSET);
        // sorted by value, not by text - empty cells first
        altitudeColumn.setComparator(Comparator.comparing(GeoTagger::altitudeValue, Comparator.nullsFirst(Comparator.naturalOrder())));
        coordinatesColumn.setComparator(Comparator.comparing(GeoTagger::latitudeValue, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(GeoTagger::longitudeValue, Comparator.nullsFirst(Comparator.naturalOrder())));
    }

    // "512.4 m" -> 512.4, null for an empty cell
    private static Double altitudeValue(String text) {
        return text == null || text.isBlank() ? null : (Double) FieldText.parse(Field.ALTITUDE, text.replace(" m", ""));
    }

    // first part of "N46°40'48.05"; E11°5'28.61"", null for an empty cell
    private static Double latitudeValue(String text) {
        return text == null || text.isBlank() ? null : (Double) FieldText.parse(Field.LATITUDE, text.split("; ")[0]);
    }

    private static Double longitudeValue(String text) {
        return text == null || text.isBlank() ? null : (Double) FieldText.parse(Field.LONGITUDE, text.split("; ")[1]);
    }

    // a column showing a value - its cell is marked when one of the fields has a pending change
    private static void valueColumn(TableColumn<MediaFile, String> column, Function<MediaFile, String> text, Field... fields) {
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
        column.setCellFactory(unused -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                final MediaFile file = empty || getTableRow() == null ? null : getTableRow().getItem();
                final boolean changed = file != null && Arrays.stream(fields).anyMatch(file.pendingChanges()::containsKey);
                getStyleClass().remove(CHANGED_STYLE);
                if (changed) {
                    getStyleClass().add(CHANGED_STYLE);
                }
            }
        });
    }

    // e.g. "777 files (464 with coordinates) - 1 selected" like GeoSetter - while loading / saving the progress is shown
    private void updateStatus() {
        if (statusLabel.textProperty().isBound()) {
            return;
        }
        final long withCoordinates = files.stream().filter(MediaFile::hasCoordinates).count();
        statusLabel.setText(files.size() + " files (" + withCoordinates + " with coordinates) - " + selectedFiles().size()
                + " selected");
    }

    // one button per group, a click switches to its next value; "Reset" shows all files - restored at the next start
    private void initFilters() {
        for (FilterGroup group : FilterGroup.values()) {
            final Button button = new Button();
            // UI tests find the buttons by ID, e.g. #filter-coordinates
            button.setId("filter-" + group.key());
            button.setTooltip(new Tooltip("Click to switch: " + group.choices().stream()
                    .map(value -> value.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(" / "))));
            button.setOnAction(event -> setFileFilter(group.next(fileFilter)));
            filterButtons.put(group, button);
            filterBox.getChildren().add(button);
        }
        final Button reset = new Button("Reset");
        reset.setId("filterReset");
        reset.setOnAction(event -> setFileFilter(FileFilter.all()));
        filterBox.getChildren().add(reset);
        // one number for the result of all groups - a count per button didn't match the list (user feedback 21.11.2026)
        filterResult.setId("filterResult");
        filterResult.setPadding(new Insets(0, 0, 0, 8));
        filterResult.setMaxHeight(Double.MAX_VALUE);
        filterResult.setAlignment(Pos.CENTER_LEFT);
        filterBox.getChildren().add(filterResult);
        // at start: no files, no selection yet - map and preview aren't set up here
        fileFilter = FilterSettings.load();
        filteredFiles.setPredicate(fileFilter);
        updateFilterCounts();
    }

    // a click on a filter - the selection of the files still listed stays (checked in the final review of plan 7)
    private void setFileFilter(FileFilter filter) {
        fileFilter = filter;
        FilterSettings.store(filter);
        filteredFiles.setPredicate(filter);
        updateFilterCounts();
        // the listed files decide what "Find place" can do
        updateButtons();
    }

    private void updateFilterCounts() {
        filterResult.setText(FileFilter.resultText(filteredFiles.size(), files.size(), !fileFilter.isAll()));
        filterButtons.forEach((group, button) -> {
            button.setText(group.text(fileFilter));
            button.getStyleClass().remove("filter-active");
            if (group.isActive(fileFilter)) {
                button.getStyleClass().add("filter-active");
            }
        });
    }

    private void initPreview() {
        mediaTable.getSelectionModel().selectedItemProperty().addListener((observable, oldFile, newFile) -> {
            if (!restoringSelection) {
                showPreview(newFile);
            }
        });
        previewPane.getFirstButton().setOnAction(event -> select(0));
        previewPane.getPreviousButton().setOnAction(event -> select(mediaTable.getSelectionModel().getSelectedIndex() - 1));
        previewPane.getNextButton().setOnAction(event -> select(mediaTable.getSelectionModel().getSelectedIndex() + 1));
        previewPane.getLastButton().setOnAction(event -> select(mediaTable.getItems().size() - 1));
    }

    private void showPreview(MediaFile file) {
        if (file == null) {
            previewPane.clear();
            return;
        }
        final List<MediaFile> items = mediaTable.getItems();
        final int index = items.indexOf(file);
        final List<MediaFile> neighbours = new ArrayList<>();
        if (index > 0) {
            neighbours.add(items.get(index - 1));
        }
        if (index >= 0 && index + 1 < items.size()) {
            neighbours.add(items.get(index + 1));
        }
        previewPane.show(file, neighbours);
    }

    private void initDetails() {
        mediaTable.getSelectionModel().getSelectedItems().addListener((ListChangeListener<MediaFile>) change -> {
            if (!restoringSelection) {
                // panToSelection is false only while GeoTagger selects the first file after loading
                if (panToSelection) {
                    selectionByUser = true;
                }
                selectionChanged();
            }
        });
        imageInfoTab.setOnSelectionChanged(event -> showImageInfo());
        // double click on a file: edit it, like in GeoSetter
        mediaTable.setRowFactory(table -> {
            final TableRow<MediaFile> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !row.isEmpty()) {
                    editSelection();
                }
            });
            // right click: the context menu for the file of this row (plan 9) - a filter, so that the menu is prepared
            // before the row shows it
            row.itemProperty().addListener((observable, oldItem, item) -> row.setContextMenu(item == null ? null : fileMenu));
            row.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> {
                if (!row.isEmpty()) {
                    fileMenuFor(row.getItem());
                }
            });
            return row;
        });
        // Shift+F10 or the menu key: the table has the focus, not a row - the menu of the focused file at its row
        // (plan 11)
        mediaTable.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> {
            final MediaFile focused = mediaTable.getFocusModel().getFocusedItem();
            if (!event.isKeyboardTrigger() || focused == null) {
                return;
            }
            final int index = mediaTable.getItems().indexOf(focused);
            final Point2D at = mediaTable.lookupAll(".table-row-cell").stream()
                    .filter(node -> node instanceof TableRow<?> row && row.getIndex() == index)
                    .findFirst()
                    .map(row -> row.localToScreen(20, row.getBoundsInLocal().getHeight()))
                    .orElse(new Point2D(event.getScreenX(), event.getScreenY()));
            fileMenuFor(focused).show(mediaTable, at.getX(), at.getY());
            event.consume();
        });
    }

    private static MenuItem menuItem(String id, String text) {
        final MenuItem item = new MenuItem(text);
        item.setId(id);
        return item;
    }

    private void initFileMenu() {
        copyCoordinatesItem.setOnAction(event -> copyCoordinates(menuFile));
        copyImageDataItem.setOnAction(event -> copyImageData(menuFile));
        pasteDataItem.setOnAction(event -> pasteData());
        invertSelectionItem.setOnAction(event -> invertSelection());
        showInExplorerItem.setOnAction(event -> showInExplorer.accept(menuFile.path()));
        // explorer.exe exists on Windows only
        showInExplorerItem.setVisible(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
        openFileItem.setOnAction(event -> openFile.accept(menuFile.path()));
        selectNearbyMenu.setId("selectNearbyMenu");
        for (double meters : NearbyFiles.RADII) {
            final MenuItem item = menuItem("selectNearby" + Math.round(meters), NearbyFiles.label(meters));
            item.setOnAction(event -> selectNearby(new LatLon(menuFile.latitude(), menuFile.longitude()), meters));
            selectNearbyMenu.getItems().add(item);
        }
        fileMenu.getItems().addAll(copyCoordinatesItem, copyImageDataItem, pasteDataItem, new SeparatorMenuItem(),
                invertSelectionItem, selectNearbyMenu, new SeparatorMenuItem(), showInExplorerItem, openFileItem);
    }

    /**
     * The context menu of the file list, prepared for a file - what a right click on its row opens.
     *
     * @param file the file of the right click
     * @return the menu
     */
    // package private: UI tests fire its items without a right click
    ContextMenu fileMenuFor(MediaFile file) {
        menuFile = file;
        copyCoordinatesItem.setDisable(!file.hasCoordinates());
        selectNearbyMenu.setDisable(!file.hasCoordinates());
        final int selected = selectedFiles().size();
        pasteDataItem.setText("Paste data to " + selected + (selected == 1 ? " file" : " files"));
        pasteDataItem.setDisable(busy || folder == null || selected == 0);
        return fileMenu;
    }

    /**
     * @param warning shows the warning about the values of .xmp files after loading - for UI tests, the default is a
     * dialog (plan 11b)
     */
    void setXmpWarning(Consumer<String> warning) {
        xmpWarning = Objects.requireNonNull(warning);
    }

    /**
     * @param writer replaces the writer of the current ExifTool - for UI tests of failed saves (plan 11)
     */
    void setWriter(MetadataWriter writer) {
        this.writer = writer;
    }

    /**
     * @param showInExplorer replaces "Show in Explorer" - for UI tests
     * @param open replaces "Open with default application" - for UI tests
     */
    void setDesktopActions(Consumer<Path> showInExplorer, Consumer<Path> open) {
        this.showInExplorer = Objects.requireNonNull(showInExplorer);
        this.openFile = Objects.requireNonNull(open);
    }

    /**
     * @param hostServices opens files with their default application
     */
    void setHostServices(HostServices hostServices) {
        this.hostServices = hostServices;
    }

    /**
     * @param openUrl replaces opening a web page of the help button in the browser - for UI tests
     */
    void setOpenUrl(Consumer<String> openUrl) {
        this.openUrl = Objects.requireNonNull(openUrl);
    }

    // Help -> Online help, F1 (plan 13)
    @FXML
    private void showOnlineHelp() {
        openUrl.accept(HelpLinks.WIKI_URL);
    }

    // Help -> About GeoTagger (plan 13)
    @FXML
    private void showAbout() {
        AboutDialog.show(stage, exifToolText, url -> openUrl.accept(url));
    }

    private void copyCoordinates(MediaFile file) {
        if (file.hasCoordinates()) {
            putOnClipboard(ClipboardText.coordinates(file.latitude(), file.longitude()));
            showStatus("Coordinates of " + displayName(file) + " copied");
        }
    }

    /**
     * @return completes once the reads of "Copy image data" requested so far are done - for UI tests
     */
    Future<?> clipboardReaderIdle() {
        return clipboardReader.submit(() -> { });
    }

    /**
     * @return done once the lens names of the last loading are read and shown (plan 11) - for UI tests
     */
    Future<?> lensRunIdle() {
        return lensReader.submit(() -> { });
    }

    /**
     * Lens names from the maker notes for the files without one - in the background, the user can go on working; the
     * list is updated once at the end (plan 11, user decision 24.11.2026).
     *
     * @param generation the loading these files belong to - another loading drops the result
     * @param scope the files just read - e.g. only the new ones of the subfolders (plan 12)
     */
    private void startLensRun(int generation, List<MediaFile> scope) {
        final MetadataReader lensSource = reader;
        final List<MediaFile> withoutLens = scope.stream().filter(file -> file.info().lens() == null).toList();
        if (lensSource == null || withoutLens.isEmpty()) {
            return;
        }
        final int total = withoutLens.size();
        lensReader.submit(() -> {
            Map<Path, String> lenses;
            try {
                lenses = lensSource.makerLenses(withoutLens.stream().map(MediaFile::path).toList(), done -> Platform.runLater(() -> {
                    if (generation == loadGeneration) {
                        showStatus("Reading lens names: " + done + " / " + total);
                    }
                }), () -> generation != loadGeneration);
            } catch (RuntimeException ex) {
                // ExifTool problems - the lens cells stay empty
                lenses = Map.of();
            }
            final Map<Path, String> read = lenses;
            Platform.runLater(() -> {
                if (generation != loadGeneration) {
                    return;
                }
                withoutLens.forEach(file -> {
                    if (read.containsKey(file.path())) {
                        file.setLens(read.get(file.path()));
                    }
                });
                mediaTable.refresh();
                // the hint at the values from the .xmp matters more - it comes back after the progress
                if (read.isEmpty()) {
                    if (xmpMessage != null) {
                        showStatus(xmpMessage);
                    } else {
                        updateStatus();
                    }
                } else {
                    showStatus("Lens names read: " + read.size() + " of " + total + " files"
                            + (xmpMessage != null ? " - " + xmpMessage : ""));
                }
            });
        });
    }

    // the block with the current values right away, the tags of the saved file read in the background
    private void copyImageData(MediaFile file) {
        // the block at once: a paste right after the copy mustn't take the old clipboard (final review of plan 9)
        final String block = ClipboardText.imageData(file, Map.of());
        putOnClipboard(block);
        final ExifTool tool = exifTool;
        if (tool == null) {
            showStatus("Image data of " + displayName(file) + " copied (without ExifTool tags)");
            return;
        }
        showStatus("Image data of " + displayName(file) + " copied");
        clipboardReader.submit(() -> {
            Map<String, String> tags;
            try {
                tags = tool.readAllTags(file.path());
            } catch (RuntimeException ex) {
                // ExifTool problems - the block alone is still worth copying
                tags = Map.of();
            }
            final Map<String, String> read = tags;
            Platform.runLater(() -> {
                // something the user copied meanwhile stays
                if (block.equals(Clipboard.getSystemClipboard().getString())) {
                    putOnClipboard(ClipboardText.imageData(file, read));
                }
            });
        });
    }

    // coordinates or image data from the clipboard for the selected files - one undo step
    private void pasteData() {
        final List<MediaFile> targets = selectedFiles();
        if (busy || folder == null || targets.isEmpty()) {
            return;
        }
        final String text = Clipboard.getSystemClipboard().getString();
        final Optional<Map<Field, Object>> values = ClipboardText.parse(text);
        if (values.isEmpty()) {
            showStatus("Nothing to paste - " + ClipboardText.problem(text));
            return;
        }
        final Map<MediaFile, Map<Field, Object>> changes = new LinkedHashMap<>();
        targets.forEach(file -> changes.put(file, values.get()));
        perform(new ChangeFieldsAction("Paste", changes));
        // manual check of plan 9: the map shows where the files are now
        mapPane.panTo(new LatLon((Double) values.get().get(Field.LATITUDE), (Double) values.get().get(Field.LONGITUDE)));
        showStatus("Data pasted to " + targets.size() + (targets.size() == 1 ? " file" : " files"));
    }

    private void invertSelection() {
        final Set<MediaFile> selected = new HashSet<>(selectedFiles());
        selectInTable(mediaTable.getItems().stream().filter(file -> !selected.contains(file)).toList(), false);
    }

    // the listed files within the radius - like GeoSetter's links in its map popup
    private void selectNearby(LatLon center, double meters) {
        selectInTable(NearbyFiles.within(List.copyOf(mediaTable.getItems()), center, meters), false);
    }

    /**
     * Selects files in the table - files hidden by the filter can't be selected.
     *
     * @param toSelect the files to select
     * @param add true adds them to the selection, false replaces it
     */
    private void selectInTable(List<MediaFile> toSelect, boolean add) {
        // in the order of the table
        final int[] indices = toSelect.stream().mapToInt(mediaTable.getItems()::indexOf).filter(index -> index >= 0)
                .sorted().toArray();
        final MultipleSelectionModel<MediaFile> selection = mediaTable.getSelectionModel();
        if (!add) {
            selection.clearSelection();
        }
        // all at once: one change for the listeners - not a refresh and a pan to a single file per file
        if (indices.length > 0) {
            selection.selectIndices(indices[0], Arrays.copyOfRange(indices, 1, indices.length));
            // the list shows the first of them
            mediaTable.scrollTo(indices[0]);
        }
    }

    /**
     * The image info popup of the map - like GeoSetter's: name, capture time, coordinates, altitude, place (plan 9),
     * camera, lens, exposure, focal length (plan 10), and links to copy the image data and to select the files nearby.
     *
     * @param file a file with coordinates
     * @return the content of its popup
     */
    MapPopup imagePopup(MediaFile file) {
        final List<MapPopup.Row> rows = new ArrayList<>();
        addRow(rows, "Capture time", captureTime(file));
        addRow(rows, "Coordinates", FieldText.formatCoordinates(file.latitude(), file.longitude()));
        addRow(rows, "Altitude", FieldText.formatAltitude(file.altitude()));
        final String city = joinNonBlank(" / ", file.text(Field.CITY), file.text(Field.SUBLOCATION));
        addRow(rows, "Place", joinNonBlank(", ", city, file.text(Field.STATE), file.text(Field.COUNTRY)));
        // plan 10: camera and exposure
        final PhotoInfo info = file.info();
        addRow(rows, "Camera", InfoText.camera(info.make(), info.model()));
        addRow(rows, "Lens", info.lens());
        addRow(rows, "Exposure", InfoText.exposure(info));
        addRow(rows, "Focal length", InfoText.focalLengths(info));
        final List<MapPopup.Link> radii = NearbyFiles.RADII.stream()
                .map(meters -> new MapPopup.Link(RADIUS_LINK + Math.round(meters), NearbyFiles.label(meters)))
                .toList();
        return new MapPopup(displayName(file), rows, List.of(
                new MapPopup.LinkLine("", List.of(new MapPopup.Link(COPY_LINK, "Copy image data"))),
                new MapPopup.LinkLine("Select nearby:", radii)));
    }

    private static void addRow(List<MapPopup.Row> rows, String label, String value) {
        if (value != null && !value.isBlank()) {
            rows.add(new MapPopup.Row(label, value));
        }
    }

    private static String joinNonBlank(String separator, String... parts) {
        return Arrays.stream(parts).filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(separator));
    }

    private static void putOnClipboard(String text) {
        final ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    // the status line shows the progress of a running task - then the message is dropped
    private void showStatus(String text) {
        if (!statusLabel.textProperty().isBound()) {
            statusLabel.setText(text);
        }
    }

    private static void showInWindowsExplorer(Path path) {
        try {
            new ProcessBuilder("explorer.exe", "/select," + path.toAbsolutePath()).start();
        } catch (IOException ex) {
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Explorer can't be started",
                    String.valueOf(ex.getMessage()));
        }
    }

    private void openWithDefaultApplication(Path path) {
        if (hostServices != null) {
            hostServices.showDocument(path.toUri().toString());
        }
    }

    /**
     * Opens the edit dialog for the selected files - the changes become one undo step.
     */
    @FXML
    private void editSelection() {
        final List<MediaFile> selected = selectedFiles();
        if (busy || folder == null || selected.isEmpty()) {
            return;
        }
        EditDialog.show(stage, selected).ifPresent(changes -> {
            final Map<MediaFile, Map<Field, Object>> values = new LinkedHashMap<>();
            selected.forEach(file -> values.put(file, changes));
            perform(new ChangeFieldsAction("Edit", values));
        });
    }

    /**
     * "Find place": country, state, city and sublocation from the coordinates - for the files the user selected
     * (overwriting their place), or for all listed files without place. The first file GeoTagger selects after loading
     * doesn't count as selection. One undo step for the whole run.
     */
    @FXML
    private void findPlaces() {
        if (busy || folder == null) {
            return;
        }
        final List<MediaFile> scope = placeScope(selectionByUser ? selectedFiles() : List.of(), mediaTable.getItems());
        if (scope.isEmpty()) {
            statusLabel.setText("No files to look up - they need coordinates (and no place, if nothing is selected)");
            return;
        }
        final ReverseGeocoder geocoder;
        try {
            geocoder = placeService.call();
        } catch (Exception ex) {
            // e.g. no GeoNames user in the preferences
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Can't find places", ex.getMessage());
            return;
        }
        final Map<GridCell, List<NearbyPlace>> cache = placeCaches.computeIfAbsent(PlaceServiceFactory.cacheKey(),
                key -> new ConcurrentHashMap<>());
        final String language = PlaceServiceFactory.language();
        final Double choiceRadiusKm = GeoTaggerPreferences.PLACE_CHOICE_RADIUS_KM.getAsType();
        final Task<PlaceRun> task = new Task<>() {
            @Override
            protected PlaceRun call() throws InterruptedException {
                updateMessage("Finding places with " + geocoder.name() + " ...");
                return new PlaceEnricher(geocoder, cache, Thread::sleep, choiceRadiusKm).run(scope, (done, total) -> {
                    updateProgress(done, total);
                    updateMessage("Finding places: " + done + " / " + total);
                });
            }
        };
        task.setOnSucceeded(event -> {
            finishTask();
            // several places nearby: the user chooses, cancelled files stay as they are
            final PlaceRun found = task.getValue();
            final Set<MediaFile> chosen = new HashSet<>();
            final Map<MediaFile, Place> places = choosePlaces(found, chosen);
            if (places == null) {
                refreshFiles();
                statusLabel.setText("Find place cancelled - no file changed");
                return;
            }
            final PlaceRun run = new PlaceRun(places, found.notFound(), found.failed(), found.problem());
            applyPlaces(run, language, chosen);
            final String summary = PlaceSummary.text(run);
            statusLabel.setText(summary);
            if (PlaceSummary.hasProblems(run)) {
                ShowAlerts.getInstance().showAlert(Alert.AlertType.WARNING, GeoTaggerManager.TITLE, "Not all places were found",
                        summary + "\n" + Objects.requireNonNullElse(run.problem(), ""));
            }
        });
        task.setOnFailed(event -> {
            finishTask();
            refreshFiles();
            statusLabel.setText("Finding places failed");
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Finding places failed",
                    String.valueOf(task.getException().getMessage()));
        });
        runTask(task);
    }

    /**
     * Files "Find place" asks for - see spec "Hauptfenster".
     *
     * @param selected the selected files
     * @param listed the files of the list (filtered)
     * @return with a selection its files with coordinates, otherwise the listed files with coordinates and without place
     */
    static List<MediaFile> placeScope(List<MediaFile> selected, List<MediaFile> listed) {
        if (!selected.isEmpty()) {
            return selected.stream().filter(MediaFile::hasCoordinates).toList();
        }
        return listed.stream().filter(MediaFile::hasCoordinates).filter(file -> !file.hasPlace()).toList();
    }

    /**
     * One dialog per group of files with the same places nearby (like GeoSetter's "Ortsdaten auswählen"). "Use for all"
     * gives the values of the dialog to all files of the run not decided in an earlier dialog, whatever places they have
     * nearby and also to the files that needed no dialog (user decision 27.11.2026); "Nearest for all" leaves this and
     * the remaining groups with their best answer, as without dialog (plan 7); "Cancel" leaves the group unchanged,
     * "Cancel all" the whole run.
     *
     * @param run result of the lookup
     * @param chosen filled with the files whose place the user chose (in a dialog or with "Use for all")
     * @return the place per file after the choices - cancelled files left out; null after "Cancel all"
     */
    private Map<MediaFile, Place> choosePlaces(PlaceRun run, Set<MediaFile> chosen) {
        final Map<MediaFile, Place> places = new LinkedHashMap<>(run.places());
        final List<List<MediaFile>> groups = PlaceChoices.groups(run.choices());
        for (int i = 0; i < groups.size(); i++) {
            final List<MediaFile> group = groups.get(i);
            final List<NearbyPlace> candidates = run.choices().get(group.get(0));
            final Set<PlaceChoiceDialog.Scope> offered = EnumSet.noneOf(PlaceChoiceDialog.Scope.class);
            if (places.keySet().stream().anyMatch(file -> !group.contains(file) && !chosen.contains(file))) {
                // other files would get the values
                offered.add(PlaceChoiceDialog.Scope.FOR_ALL);
            }
            if (i < groups.size() - 1) {
                offered.add(PlaceChoiceDialog.Scope.NEAREST_FOR_ALL);
            }
            if (places.keySet().stream().anyMatch(file -> !group.contains(file))) {
                // other files would change
                offered.add(PlaceChoiceDialog.Scope.CANCEL_ALL);
            }
            final Optional<PlaceChoiceDialog.Choice> choice = PlaceChoiceDialog.show(stage, group, candidates,
                    previewOf(group.get(0)), offered);
            if (choice.isEmpty()) {
                group.forEach(places::remove);
                continue;
            }
            final Place place = choice.get().place();
            switch (choice.get().scope()) {
                case CANCEL_ALL -> {
                    chosen.clear();
                    return null;
                }
                case NEAREST_FOR_ALL -> {
                    // the best answers are in places already - not counted as chosen, like a run without dialog
                    return places;
                }
                case FOR_ALL -> {
                    places.replaceAll((file, found) -> chosen.contains(file) ? found : place);
                    chosen.addAll(places.keySet());
                    return places;
                }
                case THIS -> {
                    group.forEach(file -> places.put(file, place));
                    chosen.addAll(group);
                }
            }
        }
        return places;
    }

    // read in the worker thread - for RAW files ExifTool extracts the embedded JPEG
    private CompletableFuture<Optional<Preview>> previewOf(MediaFile file) {
        final PreviewProvider provider = previewProvider;
        if (provider == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                return provider.preview(file.path());
            } catch (RuntimeException ex) {
                // no preview - the dialog works without
                return Optional.<Preview>empty();
            }
        }, worker);
    }

    // a found place sets the place fields - see PlaceValues for the country name and the sublocation; a place the user
    // chose sets the sublocation as chosen
    private void applyPlaces(PlaceRun run, String language, Set<MediaFile> chosen) {
        final Map<MediaFile, Map<Field, Object>> values = new LinkedHashMap<>();
        run.places().forEach((file, place) -> values.put(file, PlaceValues.of(place, language, file, chosen.contains(file))));
        if (values.isEmpty()) {
            refreshFiles();
        } else {
            perform(new ChangeFieldsAction("Find place", values));
        }
    }

    /**
     * "Find altitude": the altitude from the coordinates - for the files the user selected (overwriting their
     * altitude), or for all listed files without altitude. Missing SRTM tiles are downloaded if the user agrees. One
     * undo step for the whole run.
     */
    @FXML
    private void findAltitudes() {
        if (busy || folder == null) {
            return;
        }
        final List<MediaFile> scope = altitudeScope(selectionByUser ? selectedFiles() : List.of(), mediaTable.getItems());
        if (scope.isEmpty()) {
            statusLabel.setText("No files to look up - they need coordinates (and no altitude, if nothing is selected)");
            return;
        }
        final AltitudeSource source = GeoTaggerPreferences.ALTITUDE_SOURCE.getAsType();
        final SrtmFormat format = GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.getAsType();
        final Set<String> notAtEsa = notAtEsa(format);
        List<String> missing = List.of();
        List<String> upgrades = List.of();
        if (source.usesSrtm()) {
            try {
                final SrtmElevationProvider srtm = AltitudeServiceFactory.srtm();
                final List<LatLon> positions = scope.stream().map(file -> new LatLon(file.latitude(), file.longitude())).toList();
                missing = srtm.missingTiles(positions);
                // SRTM3 is too coarse on steep slopes - with SRTM1 set, SRTM3 tiles are offered too (plan 7); not those
                // ESA has no SRTM1 file of (plan 8)
                upgrades = srtm.upgradableTiles(positions, format).stream().filter(tile -> !notAtEsa.contains(tile)).toList();
            } catch (GeoServiceException ex) {
                // e.g. no SRTM folder in the preferences
                ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Can't find altitudes", ex.getMessage());
                return;
            }
        }
        // tiles a download of this session didn't bring (e.g. sea tiles, a failed upgrade) - asking again would only
        // repeat it
        // and tiles not even their SRTM3 block had within the last 30 days, e.g. on the open sea (plan 11)
        final Set<String> notInSrtm3 = EsaMissingTiles.load(SrtmFormat.SRTM3, LocalDate.now());
        final Predicate<String> notTried = tile -> !unavailableTiles.contains(format + "|" + tile) && !notInSrtm3.contains(tile);
        final AltitudeQuestions.Tiles toDownload = new AltitudeQuestions.Tiles(missing.stream().filter(notTried).toList(),
                upgrades.stream().filter(notTried).toList());
        if (toDownload.isEmpty()) {
            lookUpAltitudes(scope, List.of());
        } else if (confirmDownload.test(toDownload)) {
            downloadTiles(toDownload, format, notAtEsa, scope);
        } else {
            // "No" to an upgrade: the SRTM3 tiles are good enough for this session - not asked again (final review of
            // plan 7); missing tiles are asked again, without them there is no altitude from SRTM
            toDownload.upgrades().forEach(tile -> unavailableTiles.add(format + "|" + tile));
            lookUpAltitudes(scope, List.of());
        }
    }

    // the tiles ESA has no SRTM1 file of - only of interest with SRTM1 set
    private static Set<String> notAtEsa(SrtmFormat format) {
        return format == SrtmFormat.SRTM1 ? EsaMissingTiles.load(LocalDate.now()) : Set.of();
    }

    /**
     * @param tile name like N46E011
     * @param format the format set in the preferences
     * @param notAtEsa the tiles ESA has no SRTM1 file of
     * @return the format the tile is downloaded in - SRTM3 outside 60° N - 56° S and where ESA has no SRTM1 file
     */
    private static SrtmFormat downloadFormat(String tile, SrtmFormat format, Set<String> notAtEsa) {
        return notAtEsa.contains(tile) ? SrtmFormat.SRTM3 : format.forTile(tile);
    }

    // in the background with progress - afterwards the lookup runs, also if the download failed (with the tiles there);
    // its problems are shown with the result of the lookup. Tiles ESA has no SRTM1 file of come as SRTM3 (plan 8) - a
    // missing one also right after ESA's first 404 (final review of plan 8).
    private void downloadTiles(AltitudeQuestions.Tiles tiles, SrtmFormat format, Set<String> notAtEsa, List<MediaFile> scope) {
        final Path srtmFolder = Path.of(GeoTaggerPreferences.SRTM_FOLDER.getAsString().trim());
        final SrtmDownloader downloader = srtmDownloader;
        final List<String> all = tiles.all();
        final List<String> srtm1 = all.stream().filter(tile -> downloadFormat(tile, format, notAtEsa) == SrtmFormat.SRTM1).toList();
        final List<String> srtm3 = all.stream().filter(tile -> downloadFormat(tile, format, notAtEsa) == SrtmFormat.SRTM3).toList();
        final int srtm1Files = downloader.sources(srtm1, SrtmFormat.SRTM1).size();
        final int plannedFiles = srtm1Files + downloader.sources(srtm3, SrtmFormat.SRTM3).size();
        // filled in the background, read when the task succeeded
        final List<String> notInSrtm3 = Collections.synchronizedList(new ArrayList<>());
        final Task<SrtmDownloader.Result> task = new Task<>() {
            @Override
            protected SrtmDownloader.Result call() throws IOException {
                updateMessage("Downloading SRTM tiles ...");
                final List<String> present = new ArrayList<>();
                final List<String> missing = new ArrayList<>();
                final List<String> problems = new ArrayList<>();
                final List<String> notOnServer = new ArrayList<>();
                final List<String> asSrtm3 = new ArrayList<>(srtm3);
                if (!srtm1.isEmpty()) {
                    final SrtmDownloader.Result result = downloader.download(srtm1, SrtmFormat.SRTM1, srtmFolder,
                            (done, total) -> progress(done, plannedFiles));
                    present.addAll(result.present());
                    problems.addAll(result.problems());
                    // only ESA's 404 counts - viewfinderpanoramas has its blocks
                    notOnServer.addAll(result.notOnServer());
                    for (String tile : result.missing()) {
                        if (result.notOnServer().contains(tile) && tiles.missing().contains(tile)) {
                            // not in the folder at all: SRTM3 is better than nothing
                            asSrtm3.add(tile);
                        } else {
                            missing.add(tile);
                        }
                    }
                }
                if (!asSrtm3.isEmpty()) {
                    final int files = srtm1Files + downloader.sources(asSrtm3, SrtmFormat.SRTM3).size();
                    final SrtmDownloader.Result result = downloader.download(asSrtm3, SrtmFormat.SRTM3, srtmFolder,
                            (done, total) -> progress(srtm1Files + done, files));
                    present.addAll(result.present());
                    missing.addAll(result.missing());
                    problems.addAll(result.problems());
                    // the block came, but without the tile - or there is no block: nothing to fetch there (plan 11);
                    // a failed download isn't remembered
                    for (String tile : result.missing()) {
                        if (result.notOnServer().contains(tile) || result.problems().contains(tile + NOT_IN_DOWNLOAD)) {
                            notInSrtm3.add(tile);
                        }
                    }
                }
                // ESA's 404 for a tile that came as SRTM3 is nothing to warn about
                problems.removeIf(problem -> present.stream().anyMatch(problem::contains));
                return new SrtmDownloader.Result(present, missing, problems, notOnServer);
            }

            private void progress(int done, int total) {
                updateProgress(done, total);
                updateMessage("Downloading SRTM tiles: " + done + " / " + total);
            }
        };
        // stays busy until the lookup is done - nothing may slip in between
        task.setOnSucceeded(event -> {
            unbindTask();
            final SrtmDownloader.Result result = task.getValue();
            result.missing().forEach(tile -> unavailableTiles.add(format + "|" + tile));
            if (!result.notOnServer().isEmpty()) {
                // not asked again for 30 days, a missing one comes as SRTM3 (plan 8)
                EsaMissingTiles.add(result.notOnServer(), LocalDate.now());
            }
            if (!notInSrtm3.isEmpty()) {
                // not downloaded again for 30 days (plan 11)
                EsaMissingTiles.add(SrtmFormat.SRTM3, notInSrtm3, LocalDate.now());
            }
            lookUpAltitudes(scope, result.problems());
        });
        task.setOnFailed(event -> {
            // e.g. the SRTM folder can't be created
            unbindTask();
            lookUpAltitudes(scope, List.of(String.valueOf(task.getException().getMessage())));
        });
        runTask(task);
    }

    // downloadProblems: what went wrong with the download of the SRTM tiles before
    private void lookUpAltitudes(List<MediaFile> scope, List<String> downloadProblems) {
        final AltitudeEnricher enricher;
        try {
            enricher = altitudeService.call();
        } catch (Exception ex) {
            // e.g. no openrouteservice key in the preferences - busy after a download
            finishTask();
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Can't find altitudes", ex.getMessage());
            return;
        }
        final Task<AltitudeRun> task = new Task<>() {
            @Override
            protected AltitudeRun call() throws InterruptedException {
                updateMessage("Finding altitudes ...");
                return enricher.run(scope, (done, total) -> {
                    updateProgress(done, total);
                    updateMessage("Finding altitudes: " + done + " / " + total);
                });
            }
        };
        task.setOnSucceeded(event -> {
            finishTask();
            final AltitudeRun run = task.getValue();
            final Map<MediaFile, Map<Field, Object>> values = new LinkedHashMap<>();
            run.altitudes().forEach((file, altitude) -> values.put(file, Map.of(Field.ALTITUDE, altitude)));
            if (values.isEmpty()) {
                refreshFiles();
            } else {
                perform(new ChangeFieldsAction("Find altitude", values));
            }
            final String summary = AltitudeSummary.text(run);
            statusLabel.setText(summary);
            if (AltitudeSummary.hasProblems(run) || !downloadProblems.isEmpty()) {
                final StringBuilder text = new StringBuilder(summary);
                if (run.problem() != null) {
                    text.append('\n').append(run.problem());
                }
                if (!downloadProblems.isEmpty()) {
                    text.append("\n\nDownload of SRTM tiles:\n").append(String.join("\n", downloadProblems));
                }
                ShowAlerts.getInstance().showAlert(Alert.AlertType.WARNING, GeoTaggerManager.TITLE,
                        AltitudeSummary.hasProblems(run) ? "Not all altitudes were found" : "Not all SRTM tiles were downloaded",
                        text.toString());
            }
        });
        task.setOnFailed(event -> {
            finishTask();
            refreshFiles();
            statusLabel.setText("Finding altitudes failed");
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Finding altitudes failed",
                    String.valueOf(task.getException().getMessage()));
        });
        runTask(task);
    }

    // asks before a download - the user may prefer openrouteservice or no altitude
    private boolean confirmDownload(AltitudeQuestions.Tiles tiles) {
        final SrtmFormat format = GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.getAsType();
        final Set<String> notAtEsa = notAtEsa(format);
        // SRTM1 one zip per tile, SRTM3 blocks with several tiles - outside 60° N - 56° S and where ESA has no SRTM1
        // file SRTM3 anyway
        final List<String> srtm1 = tiles.all().stream().filter(tile -> downloadFormat(tile, format, notAtEsa) == SrtmFormat.SRTM1).toList();
        final List<String> srtm3 = tiles.all().stream().filter(tile -> downloadFormat(tile, format, notAtEsa) == SrtmFormat.SRTM3).toList();
        final String question = AltitudeQuestions.download(tiles.missing(), tiles.upgrades(), srtm1.size(),
                srtmDownloader.sources(srtm3, SrtmFormat.SRTM3).size());
        final Optional<ButtonType> answer = ShowAlerts.getInstance().showAlert(Alert.AlertType.CONFIRMATION, GeoTaggerManager.TITLE,
                tiles.missing().isEmpty() ? "Better SRTM tiles available" : "SRTM tiles missing", question, ButtonType.YES, ButtonType.NO);
        return answer.isPresent() && answer.get() == ButtonType.YES;
    }

    /**
     * Files "Find altitude" asks for - like placeScope.
     *
     * @param selected the selected files
     * @param listed the files of the list (filtered)
     * @return with a selection its files with coordinates, otherwise the listed files with coordinates and without
     * altitude
     */
    static List<MediaFile> altitudeScope(List<MediaFile> selected, List<MediaFile> listed) {
        if (!selected.isEmpty()) {
            return selected.stream().filter(MediaFile::hasCoordinates).toList();
        }
        return listed.stream().filter(MediaFile::hasCoordinates).filter(file -> file.altitude() == null).toList();
    }

    /**
     * "Track sync...": positions from GPX tracks by the capture time, see spec "Track-Sync-Dialog" and plan 6. Before
     * the dialog opens the zones of the maker notes are read for some camera files of its scope (images without
     * OffsetTimeOriginal) - loading skips the maker notes. The result is one undo step; the map shows the files with
     * their new positions afterwards.
     */
    @FXML
    private void trackSync() {
        if (busy || folder == null || mediaTable.getItems().isEmpty()) {
            return;
        }
        final List<MediaFile> listed = List.copyOf(mediaTable.getItems());
        final List<MediaFile> selected = selectionByUser ? List.copyOf(selectedFiles()) : List.of();
        // the camera files the dialog starts with - not the first listed files, those may all be phone photos (plan 8)
        final List<MediaFile> initialScope = TrackSync.scope(listed, selected,
                selected.isEmpty() ? FileScope.WITHOUT_COORDINATES : FileScope.SELECTION, SyncSettings.load().overwrite());
        final List<Path> withoutOffset = TrackSync.cameraFiles(initialScope).stream()
                .limit(MAKER_ZONE_FILES)
                .map(MediaFile::path)
                .toList();
        final MetadataReader zoneReader = reader;
        if (zoneReader == null || withoutOffset.isEmpty()) {
            openSyncDialog(listed, selected, List.of());
            return;
        }
        final Task<Collection<ZoneOffset>> task = new Task<>() {
            @Override
            protected Collection<ZoneOffset> call() {
                updateMessage("Reading the camera time zone ...");
                return List.copyOf(zoneReader.makerZones(withoutOffset).values());
            }
        };
        task.setOnSucceeded(event -> {
            finishTask();
            openSyncDialog(listed, selected, task.getValue());
        });
        task.setOnFailed(event -> {
            // without the zone of the maker notes the dialog suggests the system zone
            finishTask();
            openSyncDialog(listed, selected, List.of());
        });
        runTask(task);
    }

    private void openSyncDialog(List<MediaFile> listed, List<MediaFile> selected, Collection<ZoneOffset> makerZones) {
        final List<GpxTrack> loaded = trackListPane.loadedTracks();
        final List<TrackPoint> points = loaded.stream().flatMap(track -> track.points().stream()).toList();
        SyncDialog.show(stage, new SyncDialog.SyncInput(folder, listed, selected, points, loaded.size(), makerZones, gpxCache))
                .ifPresentOrElse(outcome -> {
                    final Map<MediaFile, Map<Field, Object>> changes = TrackSync.changes(outcome.results(), outcome.parameters());
                    if (!changes.isEmpty()) {
                        perform(new ChangeFieldsAction("Track sync", changes));
                        // the files with their new positions may be off the current map section (plan 8)
                        mapPane.fitToFiles(List.copyOf(changes.keySet()));
                    }
                    statusLabel.setText(SyncSummary.applied(changes.size()));
                }, this::updateStatus); // "Cancel": "Reading the camera time zone ..." mustn't stay (plan 7)
    }

    /**
     * @param service supplies the enricher for "Find altitude" - default from the preferences
     * @param confirm asked with the missing SRTM tiles and those there as SRTM3 only - true downloads them
     * @param downloader downloads the SRTM tiles
     */
    void setAltitudeServices(Callable<AltitudeEnricher> service, Predicate<AltitudeQuestions.Tiles> confirm, SrtmDownloader downloader) {
        altitudeService = Objects.requireNonNull(service);
        confirmDownload = Objects.requireNonNull(confirm);
        srtmDownloader = Objects.requireNonNull(downloader);
    }

    /**
     * @param service supplies the reverse geocoder for "Find place" - for UI tests, default from the preferences
     */
    void setPlaceService(Callable<ReverseGeocoder> service) {
        placeService = Objects.requireNonNull(service);
    }

    private void selectionChanged() {
        final List<MediaFile> selected = selectedFiles();
        updateButtons();
        showImageInfo();
        mapPane.showFiles(files, selected);
        // several files: the user picks them - the map stays where it is
        if (selected.size() == 1 && panToSelection) {
            mapPane.panToFile(selected.get(0));
        }
        mapPane.popupFollows(selected);
        updateStatus();
    }

    private void initMap() {
        mapPane.setOnFileClicked((file, shiftDown) -> {
            final int index = mediaTable.getItems().indexOf(file);
            if (index < 0) {
                // hidden by the filter
                return;
            }
            if (shiftDown) {
                mediaTable.getSelectionModel().select(index);
            } else {
                mediaTable.getSelectionModel().clearAndSelect(index);
            }
            mediaTable.scrollTo(index);
        });
        mapPane.setOnFileMoved((file, position) -> {
            if (busy) {
                // ignored while loading, saving or finding places - the marker goes back to the file's position:
                // removed and added again, the map only sends differences
                mapPane.showFiles(files.stream().filter(other -> other != file).toList(), selectedFiles());
                mapPane.showFiles(files, selectedFiles());
                return;
            }
            setPosition(List.of(file), position, "Set position");
        });
        trackListPane.setMap(mapPane);
        trackListPane.setOnSelectionChanged(trackPointsPane::showTracks);
        // the selected point is centered and marked with a circle, without a selection the circle goes (plan 12)
        trackPointsPane.setOnPointSelected(position -> {
            if (position == null) {
                mapPane.hidePosition();
            } else {
                mapPane.panTo(position);
                mapPane.showPosition(position);
            }
        });
        mapPane.setSelectionSupplier(this::selectedFiles);
        mapPane.setOnSetPosition((selected, position) -> setPosition(selected, position, "Set position"));
        // ctrl + drag on the map: the files in the rectangle - with shift added to the selection
        mapPane.setOnAreaSelected((inside, shiftDown) -> selectInTable(inside, shiftDown));
        // plan 9: map menu and image info popup
        mapPane.setOnZoomToAll(() -> mapPane.fitToFiles(List.copyOf(mediaTable.getItems())));
        mapPane.setOnSelectNearby(this::selectNearby);
        // plan 12: the marker menu copies like the menu of the file list
        mapPane.setOnCopyCoordinates(this::copyCoordinates);
        mapPane.setOnCopyImageData(this::copyImageData);
        mapPane.setOnPasteData(this::pasteData);
        mapPane.setPopupContent(this::imagePopup);
        mapPane.setOnPopupLink((file, link) -> {
            if (COPY_LINK.equals(link)) {
                copyImageData(file);
            } else if (link.startsWith(RADIUS_LINK) && file.hasCoordinates()) {
                selectNearby(new LatLon(file.latitude(), file.longitude()), Double.parseDouble(link.substring(RADIUS_LINK.length())));
            }
        });
        // drag the selected files onto the map
        mediaTable.setOnDragDetected(event -> {
            final List<MediaFile> selected = selectedFiles();
            // only from a file - dragging in the header resizes or moves columns, the scroll bar scrolls
            if (!selected.isEmpty() && startsOnARow(event.getPickResult().getIntersectedNode())) {
                final Dragboard dragboard = mediaTable.startDragAndDrop(TransferMode.LINK);
                final ClipboardContent content = new ClipboardContent();
                content.put(MapPane.SELECTION_FORMAT, selected.size());
                dragboard.setContent(content);
                event.consume();
            }
        });
    }

    /**
     * Drag &amp; drop of the selection starts only on a file - in the header a drag resizes or moves the columns.
     *
     * @param node node where the drag started
     * @return true if the node is part of a row with a file
     */
    boolean startsOnARow(Node node) {
        for (Node current = node; current != null && current != mediaTable; current = current.getParent()) {
            if (current instanceof TableRow<?> row) {
                return !row.isEmpty();
            }
        }
        return false;
    }

    /**
     * Sets the coordinates of files as one undo / redo step.
     *
     * @param changed files to move
     * @param position their new position
     * @param description text of the undo step
     */
    void setPosition(List<MediaFile> changed, LatLon position, String description) {
        // while loading, saving or finding places the files are read in the background - no changes meanwhile
        if (busy || changed.isEmpty()) {
            return;
        }
        final Map<MediaFile, Map<Field, Object>> values = new LinkedHashMap<>();
        for (MediaFile file : changed) {
            final Map<Field, Object> fileValues = new EnumMap<>(Field.class);
            fileValues.put(Field.LATITUDE, position.latitude());
            fileValues.put(Field.LONGITUDE, position.longitude());
            values.put(file, fileValues);
        }
        perform(new ChangeFieldsAction(description, values));
    }

    // for the UI tests
    MapPane mapPane() {
        return mapPane;
    }

    private void showImageInfo() {
        // reading all tags takes a moment - only while the tab is visible
        if (imageInfoTab.isSelected()) {
            final MediaFile file = mediaTable.getSelectionModel().getSelectedItem();
            imageInfoPane.show(file == null ? null : file.path());
        }
    }

    private List<MediaFile> selectedFiles() {
        return mediaTable.getSelectionModel().getSelectedItems().stream().filter(Objects::nonNull).toList();
    }

    /**
     * Executes a change as one undo / redo step and shows its result.
     *
     * @param action change of pending values - not done yet
     */
    private void perform(ChangeFieldsAction action) {
        if (folder == null) {
            return;
        }
        action.doAction();
        DoUndoManager.getInstance().addDoneAction(action, undoKey());
        refreshFiles();
    }

    @FXML
    private void undo() {
        if (!busy && folder != null && DoUndoManager.getInstance().canUndo(undoKey())) {
            DoUndoManager.getInstance().singleUndo(undoKey());
            refreshFiles();
        }
    }

    @FXML
    private void redo() {
        if (!busy && folder != null && DoUndoManager.getInstance().canDo(undoKey())) {
            DoUndoManager.getInstance().singleDo(undoKey());
            refreshFiles();
        }
    }

    private String undoKey() {
        return "GeoTagger:" + folder;
    }

    // MediaFile has no change events: after each change re-apply the filter, redraw the rows, update counts and
    // buttons - and keep the selection
    private void refreshFiles() {
        final MultipleSelectionModel<MediaFile> selection = mediaTable.getSelectionModel();
        final List<MediaFile> selected = selectedFiles();
        final MediaFile focused = selection.getSelectedItem();

        // the selection only flickers here - preview and image info must not clear and load the same file again
        restoringSelection = true;
        try {
            final Predicate<? super MediaFile> predicate = filteredFiles.getPredicate();
            filteredFiles.setPredicate(null);
            filteredFiles.setPredicate(predicate);

            final List<MediaFile> items = mediaTable.getItems();
            selection.clearSelection();
            for (MediaFile file : selected) {
                if (file != focused && items.contains(file)) {
                    selection.select(file);
                }
            }
            // select the focused file last - it stays the one shown in preview and image info
            if (focused != null && items.contains(focused)) {
                selection.select(focused);
            }
        } finally {
            restoringSelection = false;
        }
        // same file: nothing happens, a file gone from the filtered list: cleared
        showPreview(selection.getSelectedItem());
        showImageInfo();

        mediaTable.refresh();
        updateFilterCounts();
        updateButtons();
        mapPane.showFiles(files, selectedFiles());
        mapPane.refreshPopup();
        updateStatus();
    }

    private boolean hasUnsavedChanges() {
        return files.stream().anyMatch(MediaFile::isChanged);
    }

    private void updateButtons() {
        final long changed = files.stream().filter(MediaFile::isChanged).count();
        saveButton.setText(changed == 0 ? "Save" : "Save (" + changed + ")");
        // without a usable ExifTool nothing can be written - the changes stay pending
        saveButton.setDisable(busy || changed == 0 || writer == null);
        editButton.setDisable(busy || folder == null || selectedFiles().isEmpty());
        // nothing to look up (e.g. a file without coordinates selected): no use (user feedback 16.11.2026)
        findPlaceButton.setDisable(busy || folder == null
                || placeScope(selectionByUser ? selectedFiles() : List.of(), mediaTable.getItems()).isEmpty());
        findAltitudeButton.setDisable(busy || folder == null
                || altitudeScope(selectionByUser ? selectedFiles() : List.of(), mediaTable.getItems()).isEmpty());
        trackSyncButton.setDisable(busy || folder == null || mediaTable.getItems().isEmpty());
        undoButton.setDisable(busy || folder == null || !DoUndoManager.getInstance().canUndo(undoKey()));
        redoButton.setDisable(busy || folder == null || !DoUndoManager.getInstance().canDo(undoKey()));
    }

    private void initExifTool() {
        if (GeoTaggerPreferences.EXIFTOOL_PATH.getAsString().isBlank()) {
            ExifToolLocator.findOnPath().ifPresent(found -> GeoTaggerPreferences.EXIFTOOL_PATH.put(found.toString()));
        }
        if (!applyExifTool()) {
            ShowAlerts.getInstance().showAlert(Alert.AlertType.WARNING, GeoTaggerManager.TITLE, "ExifTool not found",
                    "GeoTagger reads and writes metadata with ExifTool. Please select the ExifTool executable.");
            showPreferences();
        }
    }

    /**
     * (Re)starts ExifTool with the executable from the preferences.
     *
     * @return true if ExifTool is usable - otherwise no folder can be opened
     */
    // package private: UI tests switch to an unusable ExifTool this way, without the preferences dialog
    boolean applyExifTool() {
        closeExifTool();
        final String configured = GeoTaggerPreferences.EXIFTOOL_PATH.getAsString();
        try {
            final Path executable = Path.of(configured);
            final String version = ExifToolLocator.version(executable);
            exifTool = new ExifTool(executable);
            // a folder is read with several ExifTool processes - they exist only while reading
            reader = new MetadataReader(exifTool, () -> new ExifTool(executable), READ_PROCESSES);
            writer = new MetadataWriter(exifTool, reader);
            previewProvider = new PreviewProvider(exifTool, PREVIEW_CACHE);
            previewPane.setPreviewProvider(previewProvider);
            imageInfoPane.setExifTool(exifTool);
            openFolderButton.setDisable(false);
            exifToolText = "ExifTool " + version + " - " + executable;
            statusLabel.setText(exifToolText);
            updateButtons();
            return true;
        } catch (ExifToolException | InvalidPathException ex) {
            exifToolText = "ExifTool not found";
            previewPane.setPreviewProvider(null);
            imageInfoPane.setExifTool(null);
            openFolderButton.setDisable(true);
            statusLabel.setText("ExifTool not usable - please check the preferences");
            updateButtons();
            return false;
        }
    }

    private void closeExifTool() {
        if (exifTool != null) {
            exifTool.close();
            exifTool = null;
            reader = null;
            writer = null;
        }
    }

    @FXML
    private void showPreferences() {
        if (PreferenceEditor.getInstance().editPreferences()) {
            applyExifTool();
        }
    }

    @FXML
    private void openFolder() {
        confirmUnsavedChanges(() -> {
            final DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Open folder");
            final File recent = new File(GeoTaggerPreferences.RECENT_FOLDER.getAsString());
            if (recent.isDirectory()) {
                chooser.setInitialDirectory(recent);
            }
            final File selected = chooser.showDialog(stage);
            if (selected != null) {
                loadAndRemember(selected.toPath());
            }
        });
    }

    // "Include subfolders" without reading the folder again (plan 12, user idea 24.11.2026): on - only the files not
    // listed yet are read, without new ones nothing; off - the files of the subfolders leave the list
    @FXML
    private void includeSubfoldersChanged() {
        final Path openFolder = folder;
        if (openFolder == null || busy) {
            return;
        }
        if (includeSubfoldersCheck.isSelected()) {
            addSubfolderFiles(openFolder);
        } else {
            removeSubfolderFiles(openFolder);
        }
    }

    // reads the files of the subfolders that aren't listed yet - changes and undo of the listed ones stay
    private void addSubfolderFiles(Path openFolder) {
        final MetadataReader folderReader = reader;
        final int generation = loadGeneration;
        final Set<Path> listed = files.stream().map(MediaFile::path).collect(Collectors.toSet());
        final AtomicReference<List<Path>> gpxFiles = new AtomicReference<>(List.of());
        final Task<List<MediaFile>> task = new Task<>() {
            @Override
            protected List<MediaFile> call() throws IOException {
                updateMessage("Searching the subfolders of " + openFolder + " ...");
                final FolderScanner.ScanResult scan = FolderScanner.scan(openFolder, true);
                gpxFiles.set(scan.gpxFiles());
                final List<Path> newFiles = scan.mediaFiles().stream().filter(file -> !listed.contains(file)).toList();
                final int total = newFiles.size();
                final AtomicInteger done = new AtomicInteger();
                return folderReader.readChunked(newFiles, chunk -> {
                    updateProgress(done.addAndGet(chunk.size()), total);
                    updateMessage("Reading new files: " + done.get() + " / " + total);
                });
            }
        };
        task.setOnSucceeded(event -> {
            if (generation != loadGeneration) {
                return;
            }
            finishTask();
            GeoTaggerPreferences.INCLUDE_SUBFOLDERS.put(true);
            final List<MediaFile> added = task.getValue();
            files.addAll(added);
            refreshFiles();
            trackListPane.addFolderTracks(gpxFiles.get());
            if (added.isEmpty()) {
                showStatus("No further files in the subfolders");
            } else {
                takeXmpValues(added);
                startLensRun(generation, added);
            }
        });
        task.setOnFailed(event -> {
            if (generation != loadGeneration) {
                return;
            }
            finishTask();
            includeSubfoldersCheck.setSelected(false);
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Can't read the subfolders",
                    String.valueOf(task.getException().getMessage()));
        });
        runTask(task);
    }

    // the files of the subfolders leave the list without reading anything - asked first if one of them has changes;
    // "Cancel" or a failed save set the check box back
    private void removeSubfolderFiles(Path openFolder) {
        final List<MediaFile> inSubfolders = files.stream().filter(file -> !openFolder.equals(file.path().getParent())).toList();
        if (inSubfolders.isEmpty()) {
            // nothing leaves the list - the undo steps stay (final review of plan 12)
            GeoTaggerPreferences.INCLUDE_SUBFOLDERS.put(false);
            trackListPane.removeFolderTracks(gpx -> !openFolder.equals(gpx.getParent()));
            return;
        }
        final Runnable remove = () -> {
            GeoTaggerPreferences.INCLUDE_SUBFOLDERS.put(false);
            files.removeAll(inSubfolders);
            // their undo steps would change files that aren't listed anymore - like reading the folder again did
            DoUndoManager.getInstance().clear(undoKey());
            refreshFiles();
            trackListPane.removeFolderTracks(gpx -> !openFolder.equals(gpx.getParent()));
            updateStatus();
        };
        final long changed = inSubfolders.stream().filter(MediaFile::isChanged).count();
        if (changed == 0) {
            remove.run();
        } else {
            confirmUnsavedChanges(changed, remove, () -> includeSubfoldersCheck.setSelected(true));
        }
    }

    private void loadAndRemember(Path newFolder) {
        GeoTaggerPreferences.RECENT_FOLDER.put(newFolder.toString());
        GeoTaggerPreferences.INCLUDE_SUBFOLDERS.put(includeSubfoldersCheck.isSelected());
        loadFolder(newFolder, includeSubfoldersCheck.isSelected());
    }

    // the drop down of "Open folder..." lists the recently opened folders, most recent first
    private void updateRecentFolders() {
        openFolderButton.getItems().clear();
        for (String recent : GeoTaggerPreferences.getRecentFolders().getRecentFiles()) {
            final MenuItem item = new MenuItem(recent);
            // the text is a path - no mnemonics
            item.setMnemonicParsing(false);
            item.setOnAction(event -> confirmUnsavedChanges(() -> loadAndRemember(Path.of(recent))));
            openFolderButton.getItems().add(item);
        }
        if (openFolderButton.getItems().isEmpty()) {
            final MenuItem none = new MenuItem("No recent folders");
            none.setDisable(true);
            openFolderButton.getItems().add(none);
        }
    }

    // UI tests load folders this way instead of through the native folder dialog
    void loadFolder(Path newFolder, boolean includeSubfolders) {
        final MetadataReader folderReader = reader;
        // a newer loadFolder makes the results of this one obsolete - e.g. chunks still on their way
        final int generation = ++loadGeneration;
        // the old folder is saved or discarded by now (asked before) - the list fills with the new one while reading
        DoUndoManager.getInstance().clear(undoKey());
        folder = newFolder;
        DoUndoManager.getInstance().clear(undoKey());
        files.clear();
        refreshFiles();
        // found in the background, shown in the track list when loading succeeded
        final AtomicReference<List<Path>> gpxFiles = new AtomicReference<>(List.of());
        final Task<List<MediaFile>> task = new Task<>() {
            @Override
            protected List<MediaFile> call() throws IOException {
                updateMessage("Searching " + newFolder + " ...");
                final FolderScanner.ScanResult scan = FolderScanner.scan(newFolder, includeSubfolders);
                gpxFiles.set(scan.gpxFiles());
                final List<Path> mediaFiles = scan.mediaFiles();
                final int total = mediaFiles.size();
                updateProgress(0, total);
                final AtomicInteger done = new AtomicInteger();
                return folderReader.readChunked(mediaFiles, chunk -> {
                    updateProgress(done.addAndGet(chunk.size()), total);
                    updateMessage("Reading metadata: " + done.get() + " / " + total);
                    // shown right away - like GeoSetter
                    Platform.runLater(() -> {
                        if (generation == loadGeneration) {
                            files.addAll(chunk);
                            refreshFiles();
                        }
                    });
                });
            }
        };
        task.setOnSucceeded(event -> {
            if (generation != loadGeneration) {
                // another folder was opened meanwhile
                return;
            }
            finishTask();
            // the chunks are all shown already - set again in case one is still on its way
            files.setAll(task.getValue());
            refreshFiles();
            mapPane.fitToFiles(files);
            trackListPane.setTracks(gpxFiles.get());
            stage.setTitle(GeoTaggerManager.TITLE + " - " + newFolder);
            GeoTaggerPreferences.getRecentFolders().addRecentFile(newFolder.toString());
            updateRecentFolders();
            // the first file for the preview - the map stays fitted to all files (user decision 15.11.2026)
            panToSelection = false;
            selectionByUser = false;
            try {
                select(0);
            } finally {
                panToSelection = true;
            }
            takeXmpValues(files);
            startLensRun(generation, List.copyOf(files));
        });
        task.setOnFailed(event -> {
            if (generation != loadGeneration) {
                return;
            }
            finishTask();
            // no half folder
            files.clear();
            refreshFiles();
            statusLabel.setText("Loading " + newFolder + " failed");
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Can't load " + newFolder,
                    String.valueOf(task.getException().getMessage()));
        });
        runTask(task);
    }

    // plan 11: what the .xmp of a file has and the file itself doesn't - offered as changes in one undo step, "Save"
    // writes them into the files (user decision 24.11.2026)
    private void takeXmpValues(List<MediaFile> scope) {
        xmpMessage = null;
        final Map<MediaFile, Map<Field, Object>> changes = new LinkedHashMap<>();
        scope.stream().filter(file -> !file.original().xmpValues().isEmpty())
                .forEach(file -> changes.put(file, file.original().xmpValues()));
        if (!changes.isEmpty()) {
            perform(new ChangeFieldsAction("Values from .xmp", changes));
            xmpMessage = changes.size() + " files got values from their .xmp - save to write them into the files";
            showStatus(xmpMessage);
        }
        final List<MediaFile> conflicting = scope.stream().filter(file -> !file.original().xmpConflicts().isEmpty()).toList();
        if (!changes.isEmpty() || !conflicting.isEmpty()) {
            xmpWarning.accept(xmpWarningText(List.copyOf(changes.keySet()), conflicting));
        }
    }

    // plan 11b (I4 of the review of plan 11): file and .xmp disagree - values deleted in GeoTagger come back from the
    // .xmp, or the .xmp has other values; not without a word. Writing or deleting the .xmp is decided later
    private String xmpWarningText(List<MediaFile> taken, List<MediaFile> conflicting) {
        final StringBuilder text = new StringBuilder();
        if (!taken.isEmpty()) {
            text.append(taken.size()).append(" files get values from their .xmp that the files themselves don't have - ")
                    .append("they are unsaved changes now: \"Save\" writes them into the files, Ctrl+Z takes them back. ")
                    .append("If you deleted these values in GeoTagger before, the .xmp still has them.\n")
                    .append(fileNames(taken)).append('\n');
        }
        if (!conflicting.isEmpty()) {
            text.append(conflicting.size()).append(" files have other values in their .xmp than in the file - the values ")
                    .append("of the files are kept.\n").append(fileNames(conflicting));
        }
        return text.toString().strip();
    }

    // up to 10 names, one per line
    private String fileNames(List<MediaFile> list) {
        final String names = list.stream().limit(10).map(file -> "  " + displayName(file)).collect(Collectors.joining("\n"));
        return list.size() > 10 ? names + "\n  ... and " + (list.size() - 10) + " more" : names;
    }

    @FXML
    private void save() {
        saveChanges(null, null);
    }

    /**
     * Writes all pending changes in the background.
     *
     * @param afterSuccess what to do once everything is saved (e.g. close the window), may be null - not called if a
     * file couldn't be saved
     * @param afterFailure what to do if a file couldn't be saved (e.g. undo what led to saving), may be null
     */
    private void saveChanges(Runnable afterSuccess, Runnable afterFailure) {
        final Runnable failed = afterFailure == null ? () -> { } : afterFailure;
        final List<MediaFile> changed = files.stream().filter(MediaFile::isChanged).toList();
        if (changed.isEmpty()) {
            if (afterSuccess != null) {
                afterSuccess.run();
            }
            return;
        }
        if (writer == null) {
            // "Save" was chosen - closing or switching the folder now would silently lose the changes
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Nothing saved",
                    "ExifTool isn't usable - please check the preferences. Your changes are kept.");
            failed.run();
            return;
        }
        final MetadataWriter fileWriter = writer;
        final Task<SaveResult> task = new Task<>() {
            @Override
            protected SaveResult call() {
                final int total = changed.size();
                updateMessage("Saving " + total + " files ...");
                updateProgress(0, total);
                return fileWriter.save(changed, done -> {
                    updateProgress(done, total);
                    updateMessage("Saving: " + done + " / " + total);
                });
            }
        };
        task.setOnSucceeded(event -> {
            finishTask();
            final SaveResult result = task.getValue();
            // the saved values are the new originals - an undo of older steps would only confuse now
            DoUndoManager.getInstance().clear(undoKey());
            refreshFiles();
            imageInfoPane.reload();
            final String summary = SaveSummary.text(result);
            statusLabel.setText(summary.lines().findFirst().orElse(""));
            if (SaveSummary.hasProblems(result)) {
                ShowAlerts.getInstance().showAlert(Alert.AlertType.WARNING, GeoTaggerManager.TITLE,
                        "Not all files were saved", summary);
                failed.run();
            } else if (afterSuccess != null) {
                afterSuccess.run();
            }
        });
        task.setOnFailed(event -> {
            finishTask();
            refreshFiles();
            statusLabel.setText("Saving failed");
            ShowAlerts.getInstance().showAlert(Alert.AlertType.ERROR, GeoTaggerManager.TITLE, "Saving failed",
                    String.valueOf(task.getException().getMessage()));
            failed.run();
        });
        runTask(task);
    }

    /**
     * Asks what to do with unsaved changes before they would get lost - see spec, section "Fehlerbehandlung".
     *
     * @param proceed what to do afterwards (e.g. open another folder) - not called on "Cancel" or if saving failed
     */
    private void confirmUnsavedChanges(Runnable proceed) {
        confirmUnsavedChanges(proceed, () -> { });
    }

    /**
     * Asks what to do with unsaved changes before they would get lost - see spec, section "Fehlerbehandlung".
     *
     * @param proceed what to do afterwards (e.g. open another folder) - not called on "Cancel" or if saving failed
     * @param notProceeded what to do instead on "Cancel" or if saving failed, e.g. set a check box back (plan 8)
     */
    private void confirmUnsavedChanges(Runnable proceed, Runnable notProceeded) {
        confirmUnsavedChanges(files.stream().filter(MediaFile::isChanged).count(), proceed, notProceeded);
    }

    /**
     * Asks what to do with unsaved changes of some files before they would get lost - "Save" saves all changes.
     *
     * @param changed how many files would lose their changes, e.g. those in the subfolders (plan 12)
     * @param proceed what to do afterwards - not called on "Cancel" or if saving failed
     * @param notProceeded what to do instead on "Cancel" or if saving failed
     */
    private void confirmUnsavedChanges(long changed, Runnable proceed, Runnable notProceeded) {
        if (changed == 0) {
            proceed.run();
            return;
        }
        final ButtonType saveChanges = new ButtonType("Save", ButtonBar.ButtonData.YES);
        final ButtonType discard = new ButtonType("Discard", ButtonBar.ButtonData.NO);
        final Optional<ButtonType> answer = ShowAlerts.getInstance().showAlert(Alert.AlertType.CONFIRMATION,
                GeoTaggerManager.TITLE, changed + " files have unsaved changes", "Save them before continuing?",
                saveChanges, discard, ButtonType.CANCEL);
        if (answer.isEmpty() || answer.get() == ButtonType.CANCEL) {
            notProceeded.run();
            return;
        }
        if (answer.get() == saveChanges) {
            saveChanges(proceed, notProceeded);
        } else {
            proceed.run();
        }
    }

    private void runTask(Task<?> task) {
        statusLabel.textProperty().bind(task.messageProperty());
        progressBar.progressProperty().bind(task.progressProperty());
        progressBar.setVisible(true);
        setBusy(true);
        worker.submit(task);
    }

    private void finishTask() {
        unbindTask();
        setBusy(false);
    }

    // status and progress free again - the window stays busy, e.g. for a task that follows right away
    private void unbindTask() {
        statusLabel.textProperty().unbind();
        progressBar.progressProperty().unbind();
        progressBar.setVisible(false);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        openFolderButton.setDisable(busy);
        includeSubfoldersCheck.setDisable(busy);
        preferencesButton.setDisable(busy);
        // the files are changed in the background while saving - no edits meanwhile
        mediaTable.setDisable(busy);
        updateButtons();
    }

    // for UI tests: loading or saving still running
    boolean isBusy() {
        return busy;
    }

    private void select(int index) {
        if (index >= 0 && index < mediaTable.getItems().size()) {
            mediaTable.getSelectionModel().clearAndSelect(index);
            mediaTable.scrollTo(index);
        }
    }

    private String displayName(MediaFile file) {
        // with sub folders the path below the opened folder tells the files apart
        return folder == null ? file.path().getFileName().toString() : folder.relativize(file.path()).toString();
    }

    private static String captureTime(MediaFile file) {
        final CaptureTime time = file.captureTime();
        if (time == null) {
            return "";
        }
        return CAPTURE_TIME.format(time.dateTime()) + (time.utc() ? " UTC" : "");
    }

}
