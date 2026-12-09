package com.local.minesweeper;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Bundle;
import android.widget.FrameLayout;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

public final class MainActivity extends Activity {
    private GameAudio audio;
    private GameView game;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = new GameAudio(this);
        WoodlandBackdrop woodland = new WoodlandBackdrop(this);
        CandyBackdrop candy = new CandyBackdrop(this);
        game = new GameView(this, audio, woodland, candy);
        FrameLayout content = new FrameLayout(this);
        content.addView(woodland, MATCH_PARENT, MATCH_PARENT);
        content.addView(candy, MATCH_PARENT, MATCH_PARENT);
        content.addView(game, MATCH_PARENT, MATCH_PARENT);
        setContentView(content);
    }

    @Override protected void onResume() {
        super.onResume();
        game.resume();
        audio.resume();
    }

    @Override protected void onPause() {
        audio.pause();
        game.pause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        game.shutdown();
        audio.release();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!game.back()) super.onBackPressed();
    }
}
