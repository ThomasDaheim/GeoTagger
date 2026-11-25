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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import tf.geotagger.track.GpxReader;
import tf.geotagger.track.GpxTrack;
import tf.geotagger.track.GpxContent;

/**
 * The track list: GPX files of the folder with a check box to load and show them on the map, "+ GPX" for more
 * - see spec, "Track-Liste".
 */
public class TrackListPane extends VBox {
    // one colour per track, in this order
    private static final List<String> COLORS = List.of("#e6194b", "#3cb44b", "#4363d8", "#f58231", "#911eb4", "#42d4f4");

    // the list updates its cells when the state of a track changes
    private final ObservableList<GpxTrack> tracks = FXCollections.observableArrayList(track -> new Observable[] {track.stateProperty()});
    private final ListView<GpxTrack> trackList = new ListView<>(tracks);
    private final Map<GpxTrack, String> colors = new HashMap<>();
    // added with "+ GPX" - they stay when another folder is opened
    private final Set<Path> addedFiles = new HashSet<>();
    // GPX files are read in the background - one at a time
    private final ExecutorService loader = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "GeoTagger-gpx");
        thread.setDaemon(true);
        return thread;
    });
    private final Label count = new Label();
    private final SplitMenuButton addGpxButton = new SplitMenuButton();
    private MapPane map;
    private int nextColor = 0;
    private Consumer<List<GpxTrack>> onSelectionChanged = selected -> {};

    /**
     * Creates the empty list.
     */
    public TrackListPane() {
        setSpacing(4);
        setPadding(new Insets(4));
        trackList.setId("trackList");
        trackList.setPlaceholder(new Label("No GPX files"));
        trackList.setCellFactory(list -> new TrackCell());
        trackList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        trackList.getSelectionModel().getSelectedItems().addListener((ListChangeListener<GpxTrack>) change -> selectionChanged());
        // a track finished loading - its points can be shown now
        tracks.addListener((ListChangeListener<GpxTrack>) change -> updateCount());
        VBox.setVgrow(trackList, Priority.ALWAYS);
        // a click on the button chooses files, its arrow lists the recently added ones (plan 12)
        addGpxButton.setText("+ GPX");
        addGpxButton.setId("addGpxButton");
        addGpxButton.setOnAction(event -> chooseGpxFiles());
        addGpxButton.setOnShowing(event -> updateRecentGpxFiles());
        updateRecentGpxFiles();
        count.setId("trackCount");
        final HBox bottom = new HBox(8, addGpxButton, count);
        bottom.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(trackList, bottom);
        updateCount();
    }

    /**
     * @param handler called with the loaded tracks among the selected ones whenever they change
     */
    void setOnSelectionChanged(Consumer<List<GpxTrack>> handler) {
        onSelectionChanged = Objects.requireNonNull(handler);
    }

    private void selectionChanged() {
        // the points of a selected track are shown - load it if needed, without showing it on the map
        trackList.getSelectionModel().getSelectedItems().stream()
                .filter(track -> track != null && track.state() == GpxTrack.State.NOT_LOADED)
                .toList()
                .forEach(this::load);
        onSelectionChanged.accept(trackList.getSelectionModel().getSelectedItems().stream()
                .filter(Objects::nonNull)
                .filter(track -> track.state() == GpxTrack.State.LOADED)
                .toList());
    }

    private void updateCount() {
        count.setText(tracks.size() + " GPX files (" + loadedTracks().size() + " loaded)");
    }

    /**
     * @param map the map that shows the tracks
     */
    void setMap(MapPane map) {
        this.map = map;
    }

    /**
     * Replaces the GPX files of the old folder with those of a newly opened one - they leave the map. Files added with
     * "+ GPX" stay (user feedback 16.11.2026).
     *
     * @param gpxFiles GPX files of the folder, not loaded yet
     */
    void setTracks(List<Path> gpxFiles) {
        final List<GpxTrack> kept = tracks.stream()
                .filter(track -> addedFiles.contains(track.file()) && !gpxFiles.contains(track.file()))
                .toList();
        for (GpxTrack track : tracks) {
            if (!kept.contains(track) && track.state() == GpxTrack.State.LOADED && map != null) {
                map.removeTrack(track);
            }
        }
        // the kept tracks keep their colour
        colors.keySet().retainAll(kept);
        final List<GpxTrack> newTracks = new ArrayList<>(kept);
        gpxFiles.stream().map(this::newTrack).forEach(newTracks::add);
        tracks.setAll(newTracks);
    }

    /**
     * Adds GPX files and shows them right away - files already in the list are skipped.
     *
     * @param gpxFiles GPX files to add
     */
    void addTracks(List<Path> gpxFiles) {
        for (Path file : gpxFiles) {
            addedFiles.add(file);
            if (tracks.stream().noneMatch(track -> track.file().equals(file))) {
                final GpxTrack track = newTrack(file);
                tracks.add(track);
                track.shownProperty().set(true);
            }
        }
    }

    /**
     * Adds GPX files of the open folder, e.g. of its subfolders when they are included - not loaded, not shown, they go
     * with the folder (plan 12). Files already listed are skipped.
     *
     * @param gpxFiles GPX files of the folder
     */
    void addFolderTracks(List<Path> gpxFiles) {
        gpxFiles.stream()
                .filter(file -> tracks.stream().noneMatch(track -> track.file().equals(file)))
                .map(this::newTrack)
                .forEach(tracks::add);
    }

    /**
     * Removes GPX files of the open folder, e.g. of its subfolders when they are left out - they leave the map. Files
     * added with "+ GPX" stay (plan 12).
     *
     * @param remove which files to remove
     */
    void removeFolderTracks(Predicate<Path> remove) {
        final List<GpxTrack> removed = tracks.stream()
                .filter(track -> !addedFiles.contains(track.file()) && remove.test(track.file()))
                .toList();
        for (GpxTrack track : removed) {
            if (track.state() == GpxTrack.State.LOADED && map != null) {
                map.removeTrack(track);
            }
            colors.remove(track);
        }
        tracks.removeAll(removed);
    }

    /**
     * Adds GPX files like "+ GPX" does and remembers them for its drop down (plan 12).
     *
     * @param gpxFiles GPX files to add
     */
    void addGpxFiles(List<Path> gpxFiles) {
        addTracks(gpxFiles);
        gpxFiles.forEach(file -> GeoTaggerPreferences.getRecentGpxFiles().addRecentFile(file.toString()));
        updateRecentGpxFiles();
    }

    /**
     * Fills the drop down of "+ GPX" with the recently added GPX files that still exist (plan 12).
     */
    void updateRecentGpxFiles() {
        addGpxButton.getItems().clear();
        int number = 0;
        for (String recent : GeoTaggerPreferences.getRecentGpxFiles().getRecentFiles()) {
            final Path file = Path.of(recent);
            if (Files.isRegularFile(file)) {
                final MenuItem item = new MenuItem(recent);
                item.setId("recentGpx" + number++);
                // the text is a path - no mnemonics
                item.setMnemonicParsing(false);
                item.setOnAction(event -> addGpxFiles(List.of(file)));
                addGpxButton.getItems().add(item);
            }
        }
        if (addGpxButton.getItems().isEmpty()) {
            final MenuItem none = new MenuItem("No recent GPX files");
            none.setDisable(true);
            addGpxButton.getItems().add(none);
        }
    }

    /**
     * @return all tracks of the list
     */
    List<GpxTrack> tracks() {
        return List.copyOf(tracks);
    }

    /**
     * @return the tracks loaded so far - e.g. for the track sync
     */
    List<GpxTrack> loadedTracks() {
        return tracks.stream().filter(track -> track.state() == GpxTrack.State.LOADED).toList();
    }

    /**
     * Stops the background thread - called when GeoTagger ends.
     */
    void dispose() {
        loader.shutdownNow();
    }

    private GpxTrack newTrack(Path file) {
        final GpxTrack track = new GpxTrack(file);
        track.shownProperty().addListener((observable, wasShown, shown) -> shownChanged(track, shown));
        return track;
    }

    private void shownChanged(GpxTrack track, boolean shown) {
        switch (track.state()) {
            case NOT_LOADED -> {
                if (shown) {
                    load(track);
                }
            }
            case LOADED -> {
                if (map != null) {
                    map.setTrackVisible(track, shown);
                }
            }
            case FAILED -> {
                // an unreadable file can't be shown - uncheck again after this change is done
                if (shown) {
                    Platform.runLater(() -> track.shownProperty().set(false));
                }
            }
            case LOADING -> {
                // applied once it is loaded
            }
        }
    }

    private void load(GpxTrack track) {
        track.loading();
        final Path file = track.file();
        loader.submit(() -> {
            GpxContent content = null;
            String failure = null;
            try {
                content = GpxReader.readContent(file);
            } catch (IOException | RuntimeException ex) {
                failure = String.valueOf(ex.getMessage());
            }
            final GpxContent result = content;
            final String error = failure;
            Platform.runLater(() -> loaded(track, result, error));
        });
    }

    private void loaded(GpxTrack track, GpxContent content, String failure) {
        if (!tracks.contains(track)) {
            // another folder was opened meanwhile
            return;
        }
        if (content != null) {
            track.loaded(content);
        } else {
            track.failed(failure);
        }
        if (trackList.getSelectionModel().getSelectedItems().contains(track)) {
            selectionChanged();
        }
        if (track.state() != GpxTrack.State.LOADED) {
            track.shownProperty().set(false);
            return;
        }
        if (map != null) {
            // colours of the file first - the colour of the list only for lines without
            map.showTrack(track, colors.computeIfAbsent(track, key -> COLORS.get(nextColor++ % COLORS.size())));
            // unchecked while loading
            map.setTrackVisible(track, track.shownProperty().get());
        }
    }

    private void chooseGpxFiles() {
        final FileChooser chooser = new FileChooser();
        chooser.setTitle("Add GPX files");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("GPX files", "*.gpx"));
        final File recent = new File(GeoTaggerPreferences.RECENT_FOLDER.getAsString());
        if (recent.isDirectory()) {
            chooser.setInitialDirectory(recent);
        }
        final List<File> selected = chooser.showOpenMultipleDialog(getScene() == null ? null : getScene().getWindow());
        if (selected != null) {
            addGpxFiles(selected.stream().map(File::toPath).toList());
        }
    }

    // check box bound to "shown", name in red with "(unreadable)" if the file can't be read
    private static final class TrackCell extends ListCell<GpxTrack> {
        private final CheckBox check = new CheckBox();
        private GpxTrack bound;

        TrackCell() {
            // checking a track selects it as well, so that its points are shown - with ctrl added to the selection
            check.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (getListView() != null && !isEmpty()) {
                    if (event.isShortcutDown()) {
                        getListView().getSelectionModel().select(getIndex());
                    } else {
                        getListView().getSelectionModel().clearAndSelect(getIndex());
                    }
                }
            });
        }

        @Override
        protected void updateItem(GpxTrack track, boolean empty) {
            super.updateItem(track, empty);
            if (bound != null) {
                check.selectedProperty().unbindBidirectional(bound.shownProperty());
                bound = null;
            }
            if (empty || track == null) {
                setText(null);
                setGraphic(null);
                setTooltip(null);
                setStyle("");
                return;
            }
            bound = track;
            check.selectedProperty().bindBidirectional(track.shownProperty());
            final boolean failed = track.state() == GpxTrack.State.FAILED;
            setText(track.file().getFileName() + (failed ? " (unreadable)" : ""));
            setStyle(failed ? "-fx-text-fill: red;" : "");
            setTooltip(failed ? errorTooltip(track.failure()) : null);
            setGraphic(check);
        }

        // JavaFX waits a second by default - too long
        private static Tooltip errorTooltip(String text) {
            final Tooltip tooltip = new Tooltip(text);
            tooltip.setShowDelay(Duration.millis(300));
            return tooltip;
        }
    }
}
