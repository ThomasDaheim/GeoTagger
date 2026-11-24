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
package tf.geotagger.edit;

import java.util.List;
import tf.geo.LatLon;
import tf.geotagger.model.MediaFile;

/**
 * "Select nearby" like GeoSetter's links in its map popup: same position, &lt; 10 m ... &lt; 1000 m (plan 9).
 */
public final class NearbyFiles {
    /**
     * The radii offered in meters - 1 m stands for "same position".
     */
    public static final List<Double> RADII = List.of(1.0, 10.0, 50.0, 100.0, 500.0, 1000.0);

    private NearbyFiles() {
    }

    /**
     * @param files files to choose from, e.g. the listed ones
     * @param center position to measure from
     * @param meters radius, inclusive
     * @return the files with coordinates within the radius, in their order
     */
    public static List<MediaFile> within(List<MediaFile> files, LatLon center, double meters) {
        return files.stream()
                .filter(MediaFile::hasCoordinates)
                .filter(file -> center.distanceTo(new LatLon(file.latitude(), file.longitude())) <= meters)
                .toList();
    }

    /**
     * @param meters one of RADII
     * @return the text of the menu item or link, e.g. "Same position" or "≤ 10 m" - within() includes the radius
     * (plan 11)
     */
    public static String label(double meters) {
        return meters <= 1 ? "Same position" : "≤ " + Math.round(meters) + " m";
    }
}
