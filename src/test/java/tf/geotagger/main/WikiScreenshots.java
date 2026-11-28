/*
 *  Copyright (c) 2014ff Thomas Feuster
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions
 *  are met:
 *  1. Redistributions of source code must retain the above copyright
 *     notice, this list of conditions and the following disclaimer.
 *  2. Redistributions in binary form must reproduce the above copyright
 *     notice, this list of conditions and the following disclaimer in the
 *     documentation and/or other materials provided with the distribution.
 *  3. The name of the author may not be used to endorse or promote products
 *     derived from this software without specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE AUTHOR ``AS IS'' AND ANY EXPRESS OR
 *  IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 *  OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 *  IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY DIRECT, INDIRECT,
 *  INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 *  NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 *  DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 *  THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 *  (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 *  THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package tf.geotagger.main;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.web.WebView;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.framework.junit5.Stop;
import org.testfx.util.WaitForAsyncUtils;
import tf.exiftool.ExifTool;
import tf.geo.LatLon;
import tf.geo.service.NearbyPlace;
import tf.geo.service.Place;
import tf.geotagger.enrich.FakeGeocoder;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.model.MediaFile;
import tf.geotagger.track.GpxTrack;

/**
 * Screenshots for the wiki (plan 13) - NOT a test: "gradlew wikiScreenshots" runs it on the screen. It creates a sample
 * folder with painted pictures in Barcelona (no private photos), opens it in GeoTagger and saves the main window, the
 * menus and the dialogs as PNG under build/wiki-screenshots/images. The map needs the internet for its tiles; "Find
 * place" uses a fake service.
 */
@Tag("Screenshots")
@ExtendWith(ApplicationExtension.class)
class WikiScreenshots {
    private static final Path OUT = Path.of(System.getProperty("geotagger.wikiScreenshots.dir", "build/wiki-screenshots"));
    private static final Path PHOTOS = OUT.resolve("photos");
    private static final Path IMAGES = OUT.resolve("images");
    private static final LocalDateTime START = LocalDateTime.of(2025, 5, 10, 9, 0);
    private static final DateTimeFormatter EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss");
    // the track is in UTC, the camera shows the local time of Barcelona in May (UTC+2)
    private static final DateTimeFormatter GPX_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final Duration SUMMER_TIME = Duration.ofHours(2);
    // shown instead of the real ExifTool - no private paths in the wiki
    private static final String SAMPLE_EXIFTOOL = "C:\\Tools\\exiftool.exe";

    // the sample photos: name, position (null: none), sublocation (null: no place)
    private record Sample(String name, LatLon position, String sublocation) {
    }

    private static final List<Sample> SAMPLES = List.of(
            new Sample("IMG_0001.jpg", new LatLon(41.40363, 2.17436), "Sagrada Família"),
            new Sample("IMG_0002.jpg", new LatLon(41.41449, 2.15269), "Park Güell"),
            new Sample("IMG_0003.jpg", new LatLon(41.39164, 2.16494), "Passeig de Gràcia"),
            new Sample("IMG_0004.jpg", new LatLon(41.38700, 2.17010), "Plaça de Catalunya"),
            new Sample("IMG_0005.jpg", new LatLon(41.38182, 2.17164), "La Rambla"),
            new Sample("IMG_0006.jpg", new LatLon(41.38395, 2.17615), null),
            new Sample("IMG_0007.jpg", new LatLon(41.37839, 2.19255), null),
            new Sample("IMG_0008.jpg", new LatLon(41.36360, 2.16590), null),
            new Sample("IMG_0009.jpg", null, null),
            new Sample("IMG_0010.jpg", null, null),
            new Sample("IMG_0011.jpg", null, null),
            new Sample("IMG_0012.jpg", null, null));
    // one photo every 25 minutes
    private static final Duration STEP = Duration.ofMinutes(25);

    private static Path exifTool;

    private Stage stage;
    private GeoTaggerManager manager;
    private GeoTagger controller;

    @BeforeAll
    static void createSampleFolder() throws IOException {
        exifTool = ExifToolTestSupport.require();
        if (Files.exists(OUT)) {
            try (Stream<Path> paths = Files.walk(OUT)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        Files.createDirectories(PHOTOS);
        Files.createDirectories(IMAGES);
        try (ExifTool tool = new ExifTool(exifTool)) {
            for (int i = 0; i < SAMPLES.size(); i++) {
                final Sample sample = SAMPLES.get(i);
                final Path file = PHOTOS.resolve(sample.name());
                paintPhoto(file, i);
                tool.execute(exifArguments(sample, i, file));
            }
        }
        Files.writeString(PHOTOS.resolve("Barcelona.gpx"), gpx());
    }

    // a landscape in changing colours - sky, sun, mountains, ground
    private static void paintPhoto(Path file, int index) throws IOException {
        final int width = 1600;
        final int height = 1200;
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        final Color sky = Color.getHSBColor(0.55f + 0.02f * (index % 4), 0.45f, 0.95f);
        graphics.setPaint(new GradientPaint(0, 0, sky.darker(), 0, 750, sky.brighter()));
        graphics.fillRect(0, 0, width, 800);
        graphics.setColor(new Color(0xF6C343));
        graphics.fillOval(150 + 100 * index, 120 + 15 * (index % 3), 170, 170);
        graphics.setColor(Color.getHSBColor(0.62f, 0.25f, 0.55f + 0.03f * (index % 4)));
        graphics.fillPolygon(new Polygon(new int[] {0, 350 + 20 * index, 700, 1000, 1300 - 15 * index, 1600, 1600, 0},
                new int[] {700, 300, 600, 380, 250 + 10 * index, 650, 900, 900}, 8));
        graphics.setColor(Color.getHSBColor(0.28f + 0.01f * index, 0.55f, 0.55f));
        graphics.fillPolygon(new Polygon(new int[] {0, 400, 800 + 30 * index, 1200, 1600, 1600, 0},
                new int[] {850, 650, 780, 620, 800, 1200, 1200}, 7));
        graphics.setColor(Color.getHSBColor(0.12f, 0.35f, 0.85f));
        graphics.fillRect(0, 1050, width, 150);
        graphics.dispose();
        ImageIO.write(image, "jpg", file.toFile());
    }

    private static List<String> exifArguments(Sample sample, int index, Path file) {
        final List<String> arguments = new ArrayList<>(List.of("-overwrite_original",
                "-ExifIFD:DateTimeOriginal=" + EXIF_TIME.format(START.plus(STEP.multipliedBy(index))),
                "-IFD0:Make=GeoTagger", "-IFD0:Model=Demo Camera",
                "-ExifIFD:LensModel=Demo 24-70mm F2.8",
                "-ExifIFD:FNumber=" + (index % 2 == 0 ? "4" : "8"),
                "-ExifIFD:ExposureTime=1/" + (125 * (1 + index % 3)),
                "-ExifIFD:ISO=" + (100 * (1 + index % 2)),
                "-ExifIFD:FocalLength=" + (24 + 4 * index),
                "-XMP-xmp:Rating=" + (index % 6)));
        if (sample.position() != null) {
            arguments.addAll(List.of("-GPS:GPSLatitude#=" + sample.position().latitude(), "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=" + sample.position().longitude(), "-GPS:GPSLongitudeRef#=E",
                    "-GPS:GPSAltitude#=" + (20 + 7 * index), "-GPS:GPSAltitudeRef#=0"));
        }
        if (sample.sublocation() != null) {
            arguments.addAll(List.of("-XMP-iptcCore:CountryCode=ES", "-XMP-photoshop:Country=Spain",
                    "-XMP-photoshop:State=Catalonia", "-XMP-photoshop:City=Barcelona",
                    "-XMP-iptcCore:Location=" + sample.sublocation()));
        }
        arguments.add(file.toString());
        return arguments;
    }

    // a walk through the photo positions, one point per minute - it passes each photo at its capture time and comes
    // back from the castle afterwards, where the photos without coordinates were taken
    private static String gpx() {
        final List<LatLon> via = new ArrayList<>();
        final List<LocalDateTime> at = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            via.add(SAMPLES.get(i).position());
            at.add(START.plus(STEP.multipliedBy(i)));
        }
        for (int i : new int[] {6, 5, 4, 3}) {
            via.add(SAMPLES.get(i).position());
            at.add(at.get(at.size() - 1).plusMinutes(30));
        }
        final StringBuilder points = new StringBuilder();
        for (int leg = 0; leg < via.size() - 1; leg++) {
            final long minutes = Duration.between(at.get(leg), at.get(leg + 1)).toMinutes();
            for (int minute = 0; minute < minutes; minute++) {
                final double share = (double) minute / minutes;
                final double lat = via.get(leg).latitude() + share * (via.get(leg + 1).latitude() - via.get(leg).latitude());
                final double lon = via.get(leg).longitude() + share * (via.get(leg + 1).longitude() - via.get(leg).longitude());
                points.append(String.format(Locale.ROOT, "      <trkpt lat=\"%.6f\" lon=\"%.6f\"><ele>%d</ele><time>%sZ</time></trkpt>%n",
                        lat, lon, 20 + leg * 5, GPX_TIME.format(at.get(leg).plusMinutes(minute).minus(SUMMER_TIME))));
            }
        }
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <gpx version="1.1" creator="GeoTagger wiki screenshots" xmlns="http://www.topografix.com/GPX/1/1">
                  <trk>
                    <name>Barcelona walk</name>
                    <trkseg>
                """ + points + """
                    </trkseg>
                  </trk>
                </gpx>
                """;
    }

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        UiTestSupport.preparePreferences(exifTool);
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
        // the wiki pages show the help button, not a browser
        controller.setOpenUrl(url -> { });
        stage.setX(20);
        stage.setY(20);
        stage.setWidth(1500);
        stage.setHeight(900);
    }

    @Stop
    void stop() {
        manager.stop();
    }

    @Test
    void takeScreenshots(FxRobot robot) throws IOException, TimeoutException, InterruptedException {
        robot.interact(() -> controller.loadFolder(PHOTOS, false));
        UiTestSupport.waitUntilIdle(controller);
        UiTestSupport.waitUntilMapReady(controller);
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        final MediaFile first = fileNamed(table, "IMG_0001.jpg");

        // main window: the walk shown, the first photo selected with its image info on the map
        robot.interact(() -> {
            final javafx.scene.control.ListView<GpxTrack> tracks = robot.lookup("#trackList").queryListView();
            tracks.getItems().forEach(track -> track.shownProperty().set(true));
            // its points in the list at the bottom right
            tracks.getSelectionModel().select(0);
        });
        selectOnly(robot, table, first);
        robot.interact(() -> controller.mapPane().fitToFiles(List.copyOf(table.getItems())));
        waitForTiles();
        robot.interact(() -> find(controller.mapPane().mapMenuFor(position(first)).getItems(), "showImageInfoItem").fire());
        pause(2000);
        save(snapshot(stage.getScene()), "main-window.png");

        // filters: "Coordinates" twice - the first click gives "Without coordinates", the second "With coordinates", so
        // that the file of the open popup stays in the list
        final ButtonBase firstFilter = (ButtonBase) robot.lookup("#filterBox").queryAs(HBox.class).getChildren().get(0);
        robot.interact(firstFilter::fire);
        robot.interact(firstFilter::fire);
        pause(500);
        save(crop(snapshot(stage.getScene()), 0, 0, 1500, 360), "filters.png");
        UiTestSupport.fireButton(robot, "#filterReset");

        // context menu of the file list, two files selected
        selectOnly(robot, table, first, fileNamed(table, "IMG_0002.jpg"));
        final Node row = robot.lookup("#mediaTable .table-row-cell").query();
        final Point2D rowCorner = row.localToScreen(220, row.getBoundsInLocal().getHeight());
        final ContextMenu fileMenu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.fileMenuFor(first)));
        robot.interact(() -> fileMenu.show(table, rowCorner.getX(), rowCorner.getY()));
        pause(500);
        save(withPopup(fileMenu), "file-menu.png");
        robot.interact(fileMenu::hide);

        // context menu of the map, on the marker of the first photo
        final WebView webView = controller.mapPane().mapView().getWebView();
        final ContextMenu mapMenu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapMenuFor(position(first), first)));
        final Point2D mapCenter = webView.localToScreen(webView.getWidth() / 2, webView.getHeight() / 3);
        robot.interact(() -> mapMenu.show(webView, mapCenter.getX(), mapCenter.getY()));
        pause(500);
        save(withPopup(mapMenu), "map-menu.png");
        robot.interact(mapMenu::hide);

        // image info tab
        final TabPane tabs = robot.lookup("#infoTabs").queryAs(TabPane.class);
        selectOnly(robot, table, first);
        robot.interact(() -> tabs.getSelectionModel().select(1));
        pause(2000);
        // from the camera on - the rows above show the folder of the sample
        robot.interact(() -> robot.lookup("#imageInfoPane .table-view").queryAll().stream()
                .map(node -> (TableView<?>) node).findFirst().ifPresent(info -> {
                    for (int index = 0; index < info.getItems().size(); index++) {
                        if (String.valueOf(info.getItems().get(index)).contains("Make")) {
                            info.scrollTo(index);
                            break;
                        }
                    }
                }));
        pause(500);
        save(snapshot(stage.getScene()), "image-info.png");
        robot.interact(() -> tabs.getSelectionModel().select(0));

        // edit dialog
        UiTestSupport.openEditDialogWithButton(robot);
        pause(500);
        final Window edit = robot.lookup("#editOk").query().getScene().getWindow();
        save(snapshot(edit.getScene()), "edit-dialog.png");
        robot.interact(() -> ((Stage) edit).close());

        // choose place - a fake service with three places near the cathedral
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, List.of(
                new NearbyPlace(new Place("ES", "Spain", "Catalonia", "Barcelona", "Barri Gòtic"), 0.12),
                new NearbyPlace(new Place("ES", "Spain", "Catalonia", "Barcelona", "El Born"), 0.48),
                new NearbyPlace(new Place("ES", "Spain", "Catalonia", "Barcelona", null), 0.9)))));
        selectOnly(robot, table, fileNamed(table, "IMG_0006.jpg"));
        UiTestSupport.fireButton(robot, "#findPlaceButton");
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> robot.lookup("#placeChoiceUse").tryQuery().map(Node::isVisible).orElse(false));
        pause(1500);
        final Node use = robot.lookup("#placeChoiceUse").query();
        save(snapshot(use.getScene()), "choose-place.png");
        UiTestSupport.fireButton(robot, "#placeChoiceCancel");
        UiTestSupport.waitUntilIdle(controller);

        // track sync
        selectOnly(robot, table);
        final Button sync = robot.lookup("#trackSyncButton").queryButton();
        WaitForAsyncUtils.asyncFx(sync::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> robot.lookup("#syncCancel").tryQuery().map(Node::isVisible).orElse(false));
        pause(1500);
        save(snapshot(robot.lookup("#syncCancel").query().getScene()), "track-sync.png");
        UiTestSupport.fireButton(robot, "#syncCancel");
        UiTestSupport.waitUntilIdle(controller);

        // preferences
        // a Stage - created on the JavaFX thread
        final PreferenceEditor preferences = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(PreferenceEditor::getInstance));
        final String realExifTool = GeoTaggerPreferences.EXIFTOOL_PATH.getAsString();
        GeoTaggerPreferences.EXIFTOOL_PATH.put(SAMPLE_EXIFTOOL);
        try {
            WaitForAsyncUtils.asyncFx(preferences::editPreferences);
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, preferences::isShowing);
            pause(500);
            save(snapshot(preferences.getScene()), "preferences.png");
            robot.interact(preferences::close);
        } finally {
            GeoTaggerPreferences.EXIFTOOL_PATH.put(realExifTool);
        }

        // help menu and About
        final MenuButton help = robot.lookup("#helpButton").queryAs(MenuButton.class);
        robot.interact(help::show);
        pause(500);
        final ContextMenu helpPopup = Window.getWindows().stream()
                .filter(window -> window instanceof ContextMenu && window.isShowing())
                .map(ContextMenu.class::cast).findFirst().orElseThrow();
        final BufferedImage withHelp = withPopup(helpPopup);
        save(crop(withHelp, withHelp.getWidth() - 500, 0, 500, 110), "help-menu.png");
        robot.interact(help::hide);
        // the dialog of "About GeoTagger" - with the sample path of ExifTool
        final String exifToolVersion;
        try (ExifTool tool = new ExifTool(exifTool)) {
            exifToolVersion = tool.version();
        }
        final Stage about = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> AboutDialog.show(stage, "ExifTool " + exifToolVersion + " - " + SAMPLE_EXIFTOOL, url -> { })));
        pause(500);
        save(snapshot(about.getScene()), "about.png");
        robot.interact(about::close);
    }

    private static MediaFile fileNamed(TableView<MediaFile> table, String name) {
        return table.getItems().stream().filter(file -> file.path().getFileName().toString().equals(name))
                .findFirst().orElseThrow();
    }

    private static void selectOnly(FxRobot robot, TableView<MediaFile> table, MediaFile... files) {
        robot.interact(() -> {
            table.getSelectionModel().clearSelection();
            for (MediaFile file : files) {
                table.getSelectionModel().select(file);
            }
        });
    }

    private static LatLon position(MediaFile file) {
        return new LatLon(file.latitude(), file.longitude());
    }

    private static MenuItem find(List<MenuItem> items, String id) {
        return items.stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
    }

    private Object js(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
    }

    // until all tiles of OpenStreetMap are there - at most 30 seconds
    private void waitForTiles() throws InterruptedException {
        try {
            WaitForAsyncUtils.waitFor(30, TimeUnit.SECONDS, () -> Boolean.TRUE.equals(js(
                    "document.querySelectorAll('.leaflet-tile').length > 0"
                    + " && document.querySelectorAll('.leaflet-tile:not(.leaflet-tile-loaded)').length == 0")));
        } catch (TimeoutException ex) {
            System.err.println("Not all map tiles loaded - the screenshots show the map as it is");
        }
        pause(1000);
    }

    private static void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static BufferedImage snapshot(Scene scene) {
        final WritableImage image = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> scene.snapshot(null)));
        final int width = (int) image.getWidth();
        final int height = (int) image.getHeight();
        final int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, width, height, pixels, 0, width);
        return result;
    }

    // the main window with the popup drawn where it is on the screen - larger if the popup reaches beyond the window,
    // the space around the window transparent
    private BufferedImage withPopup(PopupWindow popup) {
        final BufferedImage window = snapshot(stage.getScene());
        final BufferedImage menu = snapshot(popup.getScene());
        final int x = (int) Math.round(popup.getX() - stage.getX() - stage.getScene().getX());
        final int y = (int) Math.round(popup.getY() - stage.getY() - stage.getScene().getY());
        final BufferedImage result = new BufferedImage(Math.max(window.getWidth(), x + menu.getWidth()),
                Math.max(window.getHeight(), y + menu.getHeight()), BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = result.createGraphics();
        graphics.drawImage(window, 0, 0, null);
        graphics.drawImage(menu, x, y, null);
        graphics.dispose();
        return result;
    }

    private static BufferedImage crop(BufferedImage image, int x, int y, int width, int height) {
        final int left = Math.max(0, Math.min(x, image.getWidth() - 1));
        final int top = Math.max(0, Math.min(y, image.getHeight() - 1));
        return image.getSubimage(left, top, Math.min(width, image.getWidth() - left), Math.min(height, image.getHeight() - top));
    }

    private static void save(BufferedImage image, String name) throws IOException {
        ImageIO.write(image, "png", IMAGES.resolve(name).toFile());
    }
}
