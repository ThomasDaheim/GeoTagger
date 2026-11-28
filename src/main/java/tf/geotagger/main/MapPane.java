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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.DataFormat;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.web.WebView;
import tf.geo.LatLon;
import tf.geo.map.LeafletMapView;
import tf.geo.map.MapConfig;
import tf.geo.map.MapListener;
import tf.geo.map.MapMarker;
import tf.geo.map.MapPopup;
import tf.geo.map.TrackLine;
import tf.geotagger.edit.NearbyFiles;
import tf.geotagger.model.MediaFile;
import tf.geotagger.track.GpxTrack;

/**
 * The map of the main window: markers for the files, selection, moving markers - see spec, "Leaflet-Karte".
 */
public class MapPane extends StackPane {
    /**
     * Content of a drag from the file list - the dragged files are the selection.
     */
    static final DataFormat SELECTION_FORMAT = new DataFormat("application/x-geotagger-selection");

    private static final Logger LOGGER = Logger.getLogger(MapPane.class.getName());

    // created in start() - the WebView takes about two seconds, the window shall appear without waiting for it
    private LeafletMapView mapView;
    // calls before start(), executed there in order
    private final List<Consumer<LeafletMapView>> pending = new ArrayList<>();
    // files of the markers shown last - the map reports marker ids
    private final Map<String, MediaFile> filesById = new HashMap<>();
    // the file of the image info popup shown last - whether it's still open, the map knows (plan 11)
    private MediaFile popupFile;
    // what it showed, and where - refreshPopup() opens it again only if one of them changed
    private MapPopup shownPopup;
    private LatLon shownPopupPosition;
    private final ContextMenu contextMenu = new ContextMenu();
    private final MenuItem setPositionHere = new MenuItem();
    // plan 9: zoom, image info and select nearby
    private final MenuItem zoomToAllItem = menuItem("zoomToAllItem", "Zoom to all files");
    private final MenuItem zoomToSelectedItem = menuItem("zoomToSelectedItem", "Zoom to selected files");
    private final MenuItem showImageInfoItem = menuItem("showImageInfoItem", "Show image info");
    private final Menu selectNearbyMenu = new Menu("Select nearby");
    // plan 12: copying for the file of the marker at the right click - shown only there
    private final MenuItem copyCoordinatesItem = menuItem("mapCopyCoordinatesItem", "Copy coordinates");
    private final MenuItem copyImageDataItem = menuItem("mapCopyImageDataItem", "Copy image data");
    private final SeparatorMenuItem copySeparator = new SeparatorMenuItem();
    // manual check 28.11.2026: pasting for the selected files, like in the file list
    private final MenuItem pasteDataItem = menuItem("mapPasteDataItem", "Paste data");
    private MediaFile menuFile;
    private Consumer<MediaFile> onCopyCoordinates = file -> { };
    private Consumer<MediaFile> onCopyImageData = file -> { };
    private Runnable onPasteData = () -> { };
    private Runnable onZoomToAll = () -> { };
    private Function<MediaFile, MapPopup> popupContent = file -> new MapPopup(file.path().getFileName().toString(), List.of(), List.of());
    private BiConsumer<MediaFile, String> onPopupLink = (file, link) -> { };
    private BiConsumer<LatLon, Double> onSelectNearby = (position, meters) -> { };
    // position of the right click that opened the context menu
    private LatLon contextPosition;
    private BiConsumer<MediaFile, Boolean> onFileClicked = (file, shiftDown) -> { };
    private BiConsumer<MediaFile, LatLon> onFileMoved = (file, position) -> { };
    private Supplier<List<MediaFile>> selection = List::of;
    private BiConsumer<List<MediaFile>, LatLon> onSetPosition = (files, position) -> { };
    private BiConsumer<List<MediaFile>, Boolean> onAreaSelected = (files, shiftDown) -> { };

    public MapPane() {
        // the map follows in start()
    }

    /**
     * Creates the map - called once the window is shown. Calls made before are executed now.
     */
    void start() {
        if (mapView != null) {
            return;
        }
        mapView = new LeafletMapView();
        getChildren().add(mapView);
        initContextMenu();
        initDrop();
        mapView.setMapListener(new MapListener() {
            @Override
            public void markerClicked(String id, boolean shiftDown) {
                final MediaFile file = filesById.get(id);
                if (file != null) {
                    onFileClicked.accept(file, shiftDown);
                }
            }

            @Override
            public void markerMoved(String id, LatLon position) {
                final MediaFile file = filesById.get(id);
                if (file != null) {
                    onFileMoved.accept(file, position);
                }
            }

            @Override
            public void popupLinkClicked(String markerId, String linkId) {
                final MediaFile file = filesById.get(markerId);
                if (file != null) {
                    onPopupLink.accept(file, linkId);
                }
            }

            @Override
            public void areaSelected(LatLon southWest, LatLon northEast, boolean shiftDown) {
                final List<MediaFile> inside = filesById.values().stream()
                        .filter(file -> MapMarkers.position(file).filter(position -> isInside(position, southWest, northEast)).isPresent())
                        .toList();
                onAreaSelected.accept(inside, shiftDown);
            }
        });
        mapView.displayMap(MapConfig.defaults()).exceptionally(ex -> {
            LOGGER.log(Level.SEVERE, "Map can't be shown", ex);
            return null;
        });
        final List<Consumer<LeafletMapView>> calls = new ArrayList<>(pending);
        pending.clear();
        calls.forEach(call -> call.accept(mapView));
    }

    // now or once the map exists - LeafletMapView itself keeps calls until its page is loaded
    private void withMap(Consumer<LeafletMapView> call) {
        if (mapView != null) {
            call.accept(mapView);
        } else {
            pending.add(call);
        }
    }

    private static boolean isInside(LatLon position, LatLon southWest, LatLon northEast) {
        return position.latitude() >= southWest.latitude() && position.latitude() <= northEast.latitude()
                && position.longitude() >= southWest.longitude() && position.longitude() <= northEast.longitude();
    }

    private static MenuItem menuItem(String id, String text) {
        final MenuItem item = new MenuItem(text);
        item.setId(id);
        return item;
    }

    // right click: "Set position of n files here" for the selection, zoom, image info, select nearby (plan 9) - the
    // WebView's own menu is switched off
    private void initContextMenu() {
        setPositionHere.setId("setPositionHere");
        setPositionHere.setOnAction(event -> {
            final List<MediaFile> files = selection.get();
            if (contextPosition != null && !files.isEmpty()) {
                onSetPosition.accept(files, contextPosition);
            }
        });
        zoomToAllItem.setOnAction(event -> onZoomToAll.run());
        zoomToSelectedItem.setOnAction(event -> fitToFiles(selection.get()));
        showImageInfoItem.setOnAction(event -> {
            final List<MediaFile> files = selection.get();
            if (files.size() == 1 && files.get(0).hasCoordinates()) {
                showPopup(files.get(0), popupContent.apply(files.get(0)));
            }
        });
        selectNearbyMenu.setId("selectNearbyMapMenu");
        for (double meters : NearbyFiles.RADII) {
            final MenuItem item = menuItem("mapSelectNearby" + Math.round(meters), NearbyFiles.label(meters));
            item.setOnAction(event -> {
                if (contextPosition != null) {
                    onSelectNearby.accept(contextPosition, meters);
                }
            });
            selectNearbyMenu.getItems().add(item);
        }
        // plan 12: copying for the file of the marker, like in the file list
        copyCoordinatesItem.setOnAction(event -> {
            if (menuFile != null) {
                onCopyCoordinates.accept(menuFile);
            }
        });
        copyImageDataItem.setOnAction(event -> {
            if (menuFile != null) {
                onCopyImageData.accept(menuFile);
            }
        });
        pasteDataItem.setOnAction(event -> onPasteData.run());
        contextMenu.getItems().addAll(copyCoordinatesItem, copyImageDataItem, copySeparator, setPositionHere, pasteDataItem,
                new SeparatorMenuItem(), zoomToAllItem, zoomToSelectedItem, showImageInfoItem, selectNearbyMenu);
        final WebView webView = mapView.getWebView();
        webView.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.SECONDARY) {
                final MediaFile markerFile = mapView.markerIdAt(event.getX(), event.getY()).map(filesById::get).orElse(null);
                mapMenuFor(mapView.latLonAt(event.getX(), event.getY()).orElse(null), markerFile);
                contextMenu.show(webView, event.getScreenX(), event.getScreenY());
                event.consume();
            } else {
                contextMenu.hide();
            }
        });
    }

    /**
     * The context menu of the map, prepared for a position - what a right click there opens.
     *
     * @param position position of the right click, null if the map can't tell
     * @return the menu
     */
    // package private: UI tests fire its items without a right click
    ContextMenu mapMenuFor(LatLon position) {
        return mapMenuFor(position, null);
    }

    /**
     * The context menu of the map, prepared for a position and the file whose marker is there - "Copy coordinates" and
     * "Copy image data" only with such a file (plan 12).
     *
     * @param position position of the right click, null if the map can't tell
     * @param markerFile the file of the marker at the right click, null for the map itself or a cluster
     * @return the menu
     */
    // package private: UI tests fire its items without a right click
    ContextMenu mapMenuFor(LatLon position, MediaFile markerFile) {
        contextPosition = position;
        final List<MediaFile> selected = selection.get();
        final int count = selected.size();
        setPositionHere.setText("Set position of " + count + (count == 1 ? " file" : " files") + " here");
        setPositionHere.setDisable(count == 0 || position == null);
        pasteDataItem.setText("Paste data to " + count + (count == 1 ? " file" : " files"));
        pasteDataItem.setDisable(count == 0);
        zoomToSelectedItem.setDisable(selected.stream().noneMatch(MediaFile::hasCoordinates));
        showImageInfoItem.setDisable(count != 1 || !selected.get(0).hasCoordinates());
        selectNearbyMenu.setDisable(position == null);
        menuFile = markerFile;
        copyCoordinatesItem.setVisible(markerFile != null);
        copyImageDataItem.setVisible(markerFile != null);
        copySeparator.setVisible(markerFile != null);
        return contextMenu;
    }

    /**
     * @param handler "Copy coordinates" of the marker menu - called with the file of the marker (plan 12)
     */
    void setOnCopyCoordinates(Consumer<MediaFile> handler) {
        onCopyCoordinates = Objects.requireNonNull(handler);
    }

    /**
     * @param handler "Copy image data" of the marker menu - called with the file of the marker (plan 12)
     */
    void setOnCopyImageData(Consumer<MediaFile> handler) {
        onCopyImageData = Objects.requireNonNull(handler);
    }

    /**
     * @param handler "Paste data to n files" of the map menu - pastes the clipboard to the selected files, like the
     * file list does (manual check 28.11.2026)
     */
    void setOnPasteData(Runnable handler) {
        onPasteData = Objects.requireNonNull(handler);
    }

    /**
     * Opens a popup at the marker of a file - also while the marker is in a cluster.
     *
     * @param file a file with coordinates
     * @param popup what the popup shows
     */
    void showPopup(MediaFile file, MapPopup popup) {
        popupFile = file;
        shownPopup = popup;
        shownPopupPosition = MapMarkers.position(file).orElse(null);
        withMap(view -> view.showPopup(MapMarkers.id(file), popup));
    }

    /**
     * An open image info popup shows the current values of its file - e.g. after its marker was dragged or data was
     * pasted; a file that left the list or lost its coordinates closes it (plan 11). Call after showFiles().
     */
    void refreshPopup() {
        if (popupFile == null || mapView == null || !mapView.isPopupOpen()) {
            return;
        }
        if (filesById.containsValue(popupFile) && popupFile.hasCoordinates()) {
            // only if something of its file changed - opening it again pans the map to it (final review of plan 11)
            final MapPopup popup = popupContent.apply(popupFile);
            if (!popup.equals(shownPopup) || !Objects.equals(MapMarkers.position(popupFile).orElse(null), shownPopupPosition)) {
                showPopup(popupFile, popup);
            }
        } else {
            mapView.closePopup();
            popupFile = null;
        }
    }

    /**
     * An open image info popup follows the selection: one selected file with coordinates gets it, one without closes
     * it. Several or none leave it as it is - e.g. after its links selected the files nearby (manual check of plan 9).
     *
     * @param selected the selected files - call after their markers are shown
     */
    void popupFollows(List<MediaFile> selected) {
        if (selected.size() != 1 || mapView == null || !mapView.isPopupOpen()) {
            return;
        }
        final MediaFile file = selected.get(0);
        if (file.hasCoordinates()) {
            showPopup(file, popupContent.apply(file));
        } else {
            mapView.closePopup();
        }
    }

    /**
     * @param handler "Zoom to all files" - the files of the list are the controller's
     */
    void setOnZoomToAll(Runnable handler) {
        onZoomToAll = Objects.requireNonNull(handler);
    }

    /**
     * @param content builds the image info popup of a file
     */
    void setPopupContent(Function<MediaFile, MapPopup> content) {
        popupContent = Objects.requireNonNull(content);
    }

    /**
     * @param handler called with the file of the popup and the id of the clicked link
     */
    void setOnPopupLink(BiConsumer<MediaFile, String> handler) {
        onPopupLink = Objects.requireNonNull(handler);
    }

    /**
     * @param handler "Select nearby" of the map menu - called with the position of the right click and the radius in m
     */
    void setOnSelectNearby(BiConsumer<LatLon, Double> handler) {
        onSelectNearby = Objects.requireNonNull(handler);
    }

    // files dragged from the list get the position where they are dropped
    private void initDrop() {
        final WebView webView = mapView.getWebView();
        webView.setOnDragOver(event -> {
            if (event.getDragboard().hasContent(SELECTION_FORMAT)) {
                event.acceptTransferModes(TransferMode.LINK);
                event.consume();
            }
        });
        webView.setOnDragDropped(event -> {
            event.setDropCompleted(event.getDragboard().hasContent(SELECTION_FORMAT) && dropSelectionAt(event.getX(), event.getY()));
            event.consume();
        });
    }

    /**
     * The selected files get the position at this point of the map - what a drop from the file list does.
     *
     * @param x x relative to the WebView
     * @param y y relative to the WebView
     * @return true if positions were set - false without selection or while the map isn't ready
     */
    boolean dropSelectionAt(double x, double y) {
        final List<MediaFile> files = selection.get();
        final LatLon position = mapView == null ? null : mapView.latLonAt(x, y).orElse(null);
        if (position == null || files.isEmpty()) {
            return false;
        }
        onSetPosition.accept(files, position);
        return true;
    }

    /**
     * @return true once the map is created and its page is loaded
     */
    boolean isReady() {
        return mapView != null && mapView.isReady();
    }

    /**
     * Shows a marker for each file with coordinates - selected ones red and outside the clusters.
     *
     * @param files all files of the list
     * @param selected the selected files
     */
    void showFiles(List<MediaFile> files, List<MediaFile> selected) {
        filesById.clear();
        files.forEach(file -> filesById.put(MapMarkers.id(file), file));
        final List<MapMarker> markers = MapMarkers.of(files, selected);
        withMap(view -> view.showMarkers(markers));
    }

    /**
     * @param files files to show - those without coordinates are ignored
     */
    void fitToFiles(List<MediaFile> files) {
        final List<LatLon> positions = files.stream().map(MapMarkers::position).flatMap(Optional::stream).toList();
        withMap(view -> view.fitBounds(positions));
    }

    /**
     * @param file file to center on - nothing happens without coordinates
     */
    void panToFile(MediaFile file) {
        MapMarkers.position(file).ifPresent(this::panTo);
    }

    /**
     * @param position where to show a circle, e.g. at the selected track point - replaces the one shown before (plan 12)
     */
    void showPosition(LatLon position) {
        withMap(view -> view.showPosition(position));
    }

    /**
     * Removes the circle of showPosition(), if any.
     */
    void hidePosition() {
        withMap(LeafletMapView::hidePosition);
    }

    /**
     * @param position position to center the map on, e.g. a selected track point
     */
    void panTo(LatLon position) {
        withMap(view -> view.panTo(position));
    }

    /**
     * @param handler called with the file and "shift pressed" when the user clicks a marker
     */
    void setOnFileClicked(BiConsumer<MediaFile, Boolean> handler) {
        onFileClicked = Objects.requireNonNull(handler);
    }

    /**
     * @param handler called with the file and its new position when the user dragged a (selected) marker
     */
    void setOnFileMoved(BiConsumer<MediaFile, LatLon> handler) {
        onFileMoved = Objects.requireNonNull(handler);
    }

    /**
     * @param selection supplies the selected files - the context menu and drag &amp; drop set their position
     */
    void setSelectionSupplier(Supplier<List<MediaFile>> selection) {
        this.selection = Objects.requireNonNull(selection);
    }

    /**
     * @param handler called with the files and the position from the context menu or a drop on the map
     */
    void setOnSetPosition(BiConsumer<List<MediaFile>, LatLon> handler) {
        onSetPosition = Objects.requireNonNull(handler);
    }

    /**
     * @param handler called with the files with coordinates in the rectangle drawn with ctrl + drag, and "shift pressed"
     */
    void setOnAreaSelected(BiConsumer<List<MediaFile>, Boolean> handler) {
        onAreaSelected = Objects.requireNonNull(handler);
    }

    /**
     * Shows each segment of a loaded track as its own line - in the colour from the GPX file if it has one.
     *
     * @param track a loaded track
     * @param fallbackColor CSS colour for segments without colour in the file
     */
    void showTrack(GpxTrack track, String fallbackColor) {
        final List<TrackLine> lines = track.lines().stream()
                .map(line -> new TrackLine(line.positions(), line.color() != null ? line.color() : fallbackColor))
                .toList();
        withMap(view -> view.showTrack(track.id(), lines));
    }

    /**
     * @param track a track shown with showTrack()
     * @param visible false hides it, true shows it again
     */
    void setTrackVisible(GpxTrack track, boolean visible) {
        withMap(view -> view.setTrackVisible(track.id(), visible));
    }

    /**
     * @param track a track shown with showTrack()
     */
    void removeTrack(GpxTrack track) {
        withMap(view -> view.removeTrack(track.id()));
    }

    // for the UI tests - null before start()
    LeafletMapView mapView() {
        return mapView;
    }

    /**
     * Unloads the map - called when GeoTagger ends.
     */
    void dispose() {
        pending.clear();
        if (mapView != null) {
            mapView.dispose();
        }
    }
}