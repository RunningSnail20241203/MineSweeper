package com.local.minesweeper;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;

final class GameAudio {
    enum Effect { BUTTON, CELL_TAP, REVEAL, FLAG, MINE }

    private static final int REVEAL_SOUND_MILLIS = 48;
    private static final int REVEAL_SPACING_MILLIS = 35;
    private static final int MUSIC_FADE_MILLIS = 650;
    private static final int MUSIC_FADE_STEP_MILLIS = 20;
    private static final float MUSIC_VOLUME = .42f;

    private final Context context;
    private final AudioManager manager;
    private final AudioAttributes musicAttributes;
    private final AudioManager.OnAudioFocusChangeListener focusListener = this::onFocusChange;
    private final AudioFocusRequest focusRequest;
    private final SoundPool effects;
    private final int[] tracks = new int[GamePalette.values().length];
    private final int[][] samples = new int[tracks.length][];
    private final SparseBooleanArray loaded = new SparseBooleanArray();
    private final SparseIntArray streams = new SparseIntArray();
    private final Handler musicHandler = new Handler(Looper.getMainLooper());
    private final Runnable fadeMusic = this::advanceMusicFade;
    private GamePalette palette;
    private MediaPlayer music, fadingMusic;
    private int musicTrack;
    private long fadeStartedAt;
    private boolean foreground, focused;

    GameAudio(Context context) {
        this.context = context;
        manager = context.getSystemService(AudioManager.class);
        musicAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(musicAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build();
        } else focusRequest = null;

        effects = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        effects.setOnLoadCompleteListener((pool, sample, status) -> loaded.put(sample, status == 0));
        loadTheme(GamePalette.PINE, R.raw.pine_music, R.raw.pine_button, R.raw.pine_cell_tap,
                R.raw.pine_reveal, R.raw.pine_flag, R.raw.pine_mine);
        loadTheme(GamePalette.SKY, R.raw.sky_music, R.raw.sky_button, R.raw.sky_cell_tap,
                R.raw.sky_reveal, R.raw.sky_flag, R.raw.sky_mine);
        loadTheme(GamePalette.SAND, R.raw.sand_music, R.raw.sand_button, R.raw.sand_cell_tap,
                R.raw.sand_reveal, R.raw.sand_flag, R.raw.sand_mine);
        loadTheme(GamePalette.BLOSSOM, R.raw.blossom_music, R.raw.blossom_button, R.raw.blossom_cell_tap,
                R.raw.blossom_reveal, R.raw.blossom_flag, R.raw.blossom_mine);
        loadTheme(GamePalette.SNOW, R.raw.snow_music, R.raw.snow_button, R.raw.snow_cell_tap,
                R.raw.snow_reveal, R.raw.snow_flag, R.raw.snow_mine);
    }

    private void loadTheme(GamePalette theme, int track, int button, int cellTap, int reveal, int flag, int mine) {
        tracks[theme.ordinal()] = track;
        int[] bank = new int[Effect.values().length];
        bank[Effect.BUTTON.ordinal()] = effects.load(context, button, 1);
        bank[Effect.CELL_TAP.ordinal()] = effects.load(context, cellTap, 1);
        bank[Effect.REVEAL.ordinal()] = effects.load(context, reveal, 1);
        bank[Effect.FLAG.ordinal()] = effects.load(context, flag, 1);
        bank[Effect.MINE.ordinal()] = effects.load(context, mine, 1);
        samples[theme.ordinal()] = bank;
    }

    void setPalette(GamePalette palette) {
        if (this.palette == palette) return;
        this.palette = palette;
        stopEffects();
        updateMusic();
    }

    private void updateMusic() {
        int track = tracks[palette.ordinal()];
        if (fadingMusic != null || track == musicTrack) return;
        MediaPlayer next = MediaPlayer.create(context, track, musicAttributes,
                AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (next == null) return;
        boolean crossfade = focused && music != null;
        float volume = crossfade ? 0f : MUSIC_VOLUME;
        next.setLooping(true);
        next.setVolume(volume, volume);
        next.setOnErrorListener((player, what, extra) -> {
            if (player == music) releaseMusic();
            else if (player == fadingMusic) {
                finishMusicFade();
                updateMusic();
            }
            return true;
        });
        if (crossfade) fadingMusic = music;
        else if (music != null) music.release();
        music = next;
        musicTrack = track;
        if (focused) music.start();
        if (crossfade) {
            fadeStartedAt = SystemClock.uptimeMillis();
            musicHandler.post(fadeMusic);
        }
    }

    private void advanceMusicFade() {
        float progress = (SystemClock.uptimeMillis() - fadeStartedAt) / (float) MUSIC_FADE_MILLIS;
        if (progress >= 1f) {
            finishMusicFade();
            updateMusic();
            return;
        }
        double angle = progress * Math.PI / 2;
        float fadeIn = MUSIC_VOLUME * (float) Math.sin(angle);
        float fadeOut = MUSIC_VOLUME * (float) Math.cos(angle);
        music.setVolume(fadeIn, fadeIn);
        fadingMusic.setVolume(fadeOut, fadeOut);
        musicHandler.postDelayed(fadeMusic, MUSIC_FADE_STEP_MILLIS);
    }

    private void finishMusicFade() {
        if (fadingMusic == null) return;
        musicHandler.removeCallbacks(fadeMusic);
        fadingMusic.release();
        fadingMusic = null;
        if (music != null) music.setVolume(MUSIC_VOLUME, MUSIC_VOLUME);
    }

    void resume() {
        foreground = true;
        int result;
        if (Build.VERSION.SDK_INT >= 26) result = manager.requestAudioFocus(focusRequest);
        else result = manager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        setFocused(result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
    }

    void pause() {
        foreground = false;
        setFocused(false);
        if (Build.VERSION.SDK_INT >= 26) manager.abandonAudioFocusRequest(focusRequest);
        else manager.abandonAudioFocus(focusListener);
    }

    private void onFocusChange(int change) {
        if (foreground) setFocused(change == AudioManager.AUDIOFOCUS_GAIN);
    }

    private void setFocused(boolean focused) {
        if (this.focused == focused) return;
        this.focused = focused;
        if (focused) {
            if (music != null) music.start();
        } else {
            if (music != null) music.pause();
            finishMusicFade();
            stopEffects();
            updateMusic();
        }
    }

    void play(Effect effect) {
        play(effect, 0, 1f);
    }

    void playReveal(int opened, long waveMillis) {
        if (opened == 0) return;
        if (opened == 1) {
            play(Effect.REVEAL);
            return;
        }
        long span = waveMillis > 0 ? waveMillis : REVEAL_SPACING_MILLIS * Math.min(opened - 1, 8);
        int repeats = Math.min(opened - 1, Math.max(1, Math.round((float) span / REVEAL_SPACING_MILLIS)));
        float rate = (float) (REVEAL_SOUND_MILLIS * repeats) / span;
        play(Effect.REVEAL, repeats, Math.max(.5f, Math.min(2f, rate)));
    }

    void stopReveal() {
        stopSample(samples[palette.ordinal()][Effect.REVEAL.ordinal()]);
    }

    private void play(Effect effect, int repeats, float rate) {
        if (!focused) return;
        int sample = samples[palette.ordinal()][effect.ordinal()];
        if (!loaded.get(sample)) return;
        stopSample(sample);
        streams.put(sample, effects.play(sample, 1, 1, 1, repeats, rate));
    }

    private void stopSample(int sample) {
        int stream = streams.get(sample);
        if (stream != 0) effects.stop(stream);
        streams.delete(sample);
    }

    private void stopEffects() {
        for (int i = 0; i < streams.size(); i++) effects.stop(streams.valueAt(i));
        streams.clear();
    }

    void release() {
        effects.release();
        releaseMusic();
    }

    private void releaseMusic() {
        if (music != null) {
            music.release();
            music = null;
        }
        musicTrack = 0;
        finishMusicFade();
    }
}
