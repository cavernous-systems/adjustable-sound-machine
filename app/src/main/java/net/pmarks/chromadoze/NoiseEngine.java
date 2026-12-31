package net.pmarks.chromadoze;

// Added for Adjustable Sound Machine: the only public entry point to the ChromaDoze sound engine.
//
// One NoiseEngine plays one sound on its own AudioTrack.  Adjustable Sound Machine runs two of
// them side by side while it blends from one sound to the next.
public final class NoiseEngine {
    public static final int BAND_COUNT = SpectrumData.BAND_COUNT;

    private final SampleShuffler mShuffler;
    private final SampleGenerator mGenerator;

    public NoiseEngine() {
        AudioParams params = new AudioParams();
        mShuffler = new SampleShuffler(params);
        mGenerator = new SampleGenerator(params, mShuffler);
    }

    // bars: BAND_COUNT values from 0 to 1.
    // minVol: the quietest point of the volume swell, from 0 to 1.
    // Playback starts as soon as the first block of sound is ready.
    public void setSound(float[] bars, float minVol, float periodSeconds) {
        mShuffler.setAmpWave(minVol, periodSeconds);
        // SpectrumData converts the array in place, so hand it a copy.
        mGenerator.updateSpectrum(new SpectrumData(bars.clone()));
    }

    // Range: [0, 1]
    public void setVolume(float volume) {
        mShuffler.getVolumeListener().setVolumeLevel(volume);
    }

    // Blocks for up to one audio buffer.  The engine can't be reused afterwards.
    public void release() {
        mGenerator.stopThread();
        mShuffler.stopThread();
    }
}
