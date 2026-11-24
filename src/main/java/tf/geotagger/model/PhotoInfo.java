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
package tf.geotagger.model;

/**
 * Camera, exposure and image data of a file - only read, never written (plan 10). Every value may be null.
 *
 * @param make maker of the camera, e.g. "Canon"
 * @param model model of the camera, e.g. "Canon EOS 70D"
 * @param lens the lens, e.g. "TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028"
 * @param aperture f-number, e.g. 7.1
 * @param exposureTime exposure time in seconds
 * @param iso ISO speed
 * @param focalLength focal length in mm
 * @param focalLength35 focal length in mm for 35 mm film - null if the crop factor isn't known
 * @param width image width in pixels
 * @param height image height in pixels
 * @param rating -1 (rejected) to 5, 0 = not rated
 * @param fileSize size of the file in bytes
 */
public record PhotoInfo(String make, String model, String lens, Double aperture, Double exposureTime, Integer iso,
        Double focalLength, Double focalLength35, Integer width, Integer height, Integer rating, Long fileSize) {
    /**
     * Nothing known - e.g. a file ExifTool can't read.
     */
    public static final PhotoInfo NONE = new PhotoInfo(null, null, null, null, null, null, null, null, null, null, null, null);

    /**
     * The values of another source for what is missing here - e.g. of the .xmp another program wrote (plan 11).
     *
     * @param other the other source
     * @return a copy with the missing values of other - a rating of 0 (not rated) counts as missing; the file size
     * stays, the one of another file never fits
     */
    public PhotoInfo withGapsFrom(PhotoInfo other) {
        return new PhotoInfo(first(make, other.make), first(model, other.model), first(lens, other.lens),
                first(aperture, other.aperture), first(exposureTime, other.exposureTime), first(iso, other.iso),
                first(focalLength, other.focalLength), first(focalLength35, other.focalLength35), first(width, other.width),
                first(height, other.height), rating == null || rating == 0 ? first(other.rating, rating) : rating,
                fileSize);
    }

    private static <T> T first(T value, T fallback) {
        return value != null ? value : fallback;
    }

    /**
     * @param newLens the lens to use instead, e.g. the one of the maker notes (plan 11)
     * @return a copy with this lens
     */
    public PhotoInfo withLens(String newLens) {
        return new PhotoInfo(make, model, newLens, aperture, exposureTime, iso, focalLength, focalLength35, width, height,
                rating, fileSize);
    }

    /**
     * @param newRating the rating to use instead, e.g. the one of a sidecar file
     * @return a copy with this rating
     */
    public PhotoInfo withRating(Integer newRating) {
        return new PhotoInfo(make, model, lens, aperture, exposureTime, iso, focalLength, focalLength35, width, height,
                newRating, fileSize);
    }
}
