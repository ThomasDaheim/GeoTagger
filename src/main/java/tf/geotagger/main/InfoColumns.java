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

import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import tf.geotagger.edit.InfoText;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.PhotoInfo;

/**
 * The optional columns of the file list (plan 10): camera and lens, exposure, file and image - a chosen list, not
 * every tag. They start hidden; the menu button in the header shows them. Id, header, text and sort value of each
 * column are defined here in one place.
 */
final class InfoColumns {
    /**
     * One column: the text of its cells and the order when sorting by it - by value, empty cells first.
     *
     * @param id id of the column - also the key of its saved settings
     * @param header text of the column header
     * @param width preferred width in pixels
     * @param text text of the cell of a file
     * @param order order of the files when sorting by this column
     */
    private record Definition(String id, String header, double width, Function<MediaFile, String> text,
            Comparator<MediaFile> order) {
    }

    private static final List<Definition> DEFINITIONS = List.of(
            new Definition("makeColumn", "Make", 80, file -> orEmpty(file.info().make()), by(file -> file.info().make())),
            new Definition("modelColumn", "Model", 120, file -> orEmpty(file.info().model()), by(file -> file.info().model())),
            new Definition("lensColumn", "Lens", 180, file -> orEmpty(file.info().lens()), by(file -> file.info().lens())),
            new Definition("apertureColumn", "Aperture", 70, file -> InfoText.aperture(file.info().aperture()),
                    by(file -> file.info().aperture())),
            new Definition("exposureTimeColumn", "Exposure time", 90, file -> InfoText.exposureTime(file.info().exposureTime()),
                    by(file -> file.info().exposureTime())),
            new Definition("isoColumn", "ISO", 60, file -> InfoText.iso(file.info().iso()), by(file -> file.info().iso())),
            new Definition("focalLengthColumn", "Focal length", 80, file -> InfoText.focalLength(file.info().focalLength()),
                    by(file -> file.info().focalLength())),
            new Definition("focalLength35Column", "Focal length (35 mm)", 120,
                    file -> InfoText.focalLength(file.info().focalLength35()), by(file -> file.info().focalLength35())),
            new Definition("fileSizeColumn", "File size", 80, file -> InfoText.fileSize(file.info().fileSize()),
                    by(file -> file.info().fileSize())),
            new Definition("fileDateColumn", "File date", 150,
                    file -> InfoText.fileDate(file.original().lastModified(), ZoneId.systemDefault()),
                    by(file -> file.original().lastModified())),
            new Definition("imageSizeColumn", "Image size", 100,
                    file -> InfoText.imageSize(file.info().width(), file.info().height()), by(InfoColumns::pixels)),
            new Definition("ratingColumn", "Rating", 70, file -> InfoText.rating(file.info().rating()),
                    by(InfoColumns::shownRating)));

    private InfoColumns() {
    }

    private static <T extends Comparable<? super T>> Comparator<MediaFile> by(Function<MediaFile, T> value) {
        return Comparator.comparing(value, Comparator.nullsFirst(Comparator.naturalOrder()));
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

    // image size sorts by the number of pixels
    private static Long pixels(MediaFile file) {
        final PhotoInfo info = file.info();
        return info.width() == null || info.height() == null ? null : (long) info.width() * info.height();
    }

    // a rating with a text - 0 (not rated, written by Lightroom and Windows) sorts with the empty cells (final review
    // of plan 10)
    private static Integer shownRating(MediaFile file) {
        final Integer rating = file.info().rating();
        return InfoText.rating(rating).isEmpty() ? null : rating;
    }

    /**
     * @return the twelve columns, hidden - the value of a cell is the file itself
     */
    static List<TableColumn<MediaFile, MediaFile>> create() {
        return DEFINITIONS.stream().map(InfoColumns::column).toList();
    }

    private static TableColumn<MediaFile, MediaFile> column(Definition definition) {
        final TableColumn<MediaFile, MediaFile> column = new TableColumn<>(definition.header());
        column.setId(definition.id());
        column.setPrefWidth(definition.width());
        column.setVisible(false);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        column.setCellFactory(unused -> new TableCell<>() {
            @Override
            protected void updateItem(MediaFile file, boolean empty) {
                super.updateItem(file, empty);
                setText(empty || file == null ? null : definition.text().apply(file));
            }
        });
        column.setComparator(definition.order());
        return column;
    }

    /**
     * @param columnId id of one of the columns, e.g. "isoColumn"
     * @param file a file
     * @return the text of its cell in this column
     * @throws IllegalArgumentException for an unknown id
     */
    // package private: UI tests read the cells this way
    static String text(String columnId, MediaFile file) {
        return DEFINITIONS.stream().filter(definition -> definition.id().equals(columnId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No column " + columnId)).text().apply(file);
    }
}
