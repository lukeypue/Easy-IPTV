package com.easyiptv.player;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.util.Clock;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.source.chunk.MediaChunk;
import androidx.media3.exoplayer.source.chunk.MediaChunkIterator;
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection;
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection.AdaptationCheckpoint;
import androidx.media3.exoplayer.upstream.BandwidthMeter;
import com.google.common.collect.ImmutableList;
import java.util.List;

/** Let the bandwidth estimate react immediately, with a second signal from playable reserve. */
@UnstableApi
final class BufferedLiveSelectionFactory extends AdaptiveTrackSelection.Factory {
    @Override
    protected AdaptiveTrackSelection createAdaptiveTrackSelection(
            TrackGroup group, int[] tracks, int type, BandwidthMeter meter,
            ImmutableList<AdaptationCheckpoint> checkpoints) {
        if (group.type != C.TRACK_TYPE_VIDEO) {
            return super.createAdaptiveTrackSelection(group, tracks, type, meter, checkpoints);
        }
        return new BufferedVideoSelection(group, tracks, type, meter, checkpoints);
    }

    private static final class BufferedVideoSelection extends AdaptiveTrackSelection {
        private long peakUs = -1;
        private long previousUs = -1;
        private long previousPositionUs = -1;
        private int fallingSamples;
        private int stableSamples;
        private int bitrateCeiling = Integer.MAX_VALUE;

        BufferedVideoSelection(TrackGroup group, int[] tracks, int type, BandwidthMeter meter,
                List<AdaptationCheckpoint> checkpoints) {
            super(group, tracks, type, meter, 10_000, 61_000, 25_000,
                    DEFAULT_MAX_WIDTH_TO_DISCARD, DEFAULT_MAX_HEIGHT_TO_DISCARD,
                    0.7f, DEFAULT_BUFFERED_FRACTION_TO_LIVE_EDGE_FOR_QUALITY_INCREASE,
                    checkpoints, Clock.DEFAULT);
        }

        @Override
        public void updateSelectedTrack(long positionUs, long bufferedUs, long availableUs,
                List<? extends MediaChunk> queue, MediaChunkIterator[] iterators) {
            if (previousUs >= 0 && positionUs > previousPositionUs) {
                // Compare at segment boundaries. Repeated loader polls at a paused
                // playhead and a single late segment must not force a downgrade.
                if (bufferedUs < previousUs - 100_000) {
                    fallingSamples++;
                    stableSamples = 0;
                    int bitrate = getSelectedFormat().bitrate;
                    if (fallingSamples >= 2 && peakUs - bufferedUs >= 2_000_000 && bitrate > 0) {
                        bitrateCeiling = Math.min(bitrateCeiling, bitrate - 1);
                        peakUs = bufferedUs;
                        fallingSamples = 0;
                    }
                } else {
                    fallingSamples = 0;
                    if (++stableSamples >= 3) {
                        peakUs = bufferedUs;
                        bitrateCeiling = Integer.MAX_VALUE;
                    }
                }
            }
            peakUs = Math.max(peakUs, bufferedUs);
            previousUs = bufferedUs;
            previousPositionUs = positionUs;
            super.updateSelectedTrack(positionUs, bufferedUs, availableUs, queue, iterators);
        }

        @Override
        protected boolean canSelectFormat(Format format, int bitrate, long effectiveBitrate) {
            return bitrate <= bitrateCeiling && super.canSelectFormat(format, bitrate, effectiveBitrate);
        }

        @Override
        public void onDiscontinuity() {
            super.onDiscontinuity();
            peakUs = previousUs = previousPositionUs = -1;
            fallingSamples = stableSamples = 0;
            bitrateCeiling = Integer.MAX_VALUE;
        }
    }
}
