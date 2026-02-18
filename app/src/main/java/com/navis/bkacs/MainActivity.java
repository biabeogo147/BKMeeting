package com.navis.bkacs;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.api.WordTimestamp;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;

import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_RECORD_AUDIO = 1001;

    private SpeechRecognizerEngine engine;
    private TextView tvState;
    private TextView tvRealtime;
    private TextView tvFinal;
    private TextView tvWords;
    private Button btnInit;
    private Button btnStart;
    private Button btnStop;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        setupButtons();
    }

    private void initViews() {
        tvState = findViewById(R.id.tv_state);
        tvRealtime = findViewById(R.id.tv_realtime);
        tvFinal = findViewById(R.id.tv_final);
        tvWords = findViewById(R.id.tv_words);
        btnInit = findViewById(R.id.btn_init);
        btnStart = findViewById(R.id.btn_start);
        btnStop = findViewById(R.id.btn_stop);
    }

    private void setupButtons() {
        btnInit.setOnClickListener(v -> initializeEngine());
        btnStart.setOnClickListener(v -> checkPermissionAndStart());
        btnStop.setOnClickListener(v -> stopRecognition());
    }

    private void initializeEngine() {
        engine = AsrEngineFactory.create(this);
        engine.setListener(this::handleEvent);

        RecognizerConfig config = new RecognizerConfig();
        engine.initialize(config);

        showToast("Engine initialized");
        tvState.setText("Initialized");
    }

    private void checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO);
        } else {
            startRecognition();
        }
    }

    private void startRecognition() {
        if (engine == null) {
            showToast("Please initialize engine first");
            return;
        }
        engine.start();
        tvRealtime.setText("");
        tvFinal.setText("");
        tvWords.setText("");
    }

    private void stopRecognition() {
        if (engine != null) {
            engine.stop();
        }
    }

    private void handleEvent(RecognitionEvent event) {
        runOnUiThread(() -> {
            if (event instanceof RecognitionEvent.PartialResult) {
                RecognitionEvent.PartialResult partial = (RecognitionEvent.PartialResult) event;
                tvRealtime.setText(partial.getText());
            } else if (event instanceof RecognitionEvent.FinalResult) {
                RecognitionEvent.FinalResult result = (RecognitionEvent.FinalResult) event;
                tvFinal.setText(result.getText());
                tvRealtime.setText("");
                displayWordTimestamps(result.getWords());
            } else if (event instanceof RecognitionEvent.StateChanged) {
                RecognitionEvent.StateChanged state = (RecognitionEvent.StateChanged) event;
                tvState.setText(state.getState().name());
            } else if (event instanceof RecognitionEvent.Error) {
                RecognitionEvent.Error error = (RecognitionEvent.Error) event;
                showToast("Error: " + error.getCode());
            }
        });
    }

    private void displayWordTimestamps(List<WordTimestamp> words) {
        if (words == null || words.isEmpty()) {
            tvWords.setText("No word timestamps");
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (WordTimestamp word : words) {
            sb.append(word.getWord())
              .append(" [")
              .append(word.getStartMs())
              .append("ms - ")
              .append(word.getEndMs())
              .append("ms]")
              .append("\n");
        }
        tvWords.setText(sb.toString());
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                          @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startRecognition();
            } else {
                showToast("Record audio permission denied");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (engine != null) {
            engine.release();
        }
    }
}
