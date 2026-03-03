package com.navis.bkacs;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.audio.SampleAudioFrameExtractor;
import com.navis.bkacs.asr.model.ModelCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.asr.pipeline.StreamingAsrOrchestrator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_RECORD_AUDIO = 1001;

    private SpeechRecognizerEngine engine;
    private TextView tvState;
    private TextView tvRealtime;
    private TextView tvFinal;
    private TextView tvTokens;
    private Button btnInit;
    private Button btnStart;
    private Button btnStop;
    private Button btnTestSample;
    private Spinner spinnerModel;

    private List<ModelCatalog.ModelOption> modelOptions = new ArrayList<>();
    private ModelCatalog.ModelOption selectedModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        setupModelSelector();
        setupButtons();
    }

    private void initViews() {
        tvState = findViewById(R.id.tv_state);
        tvRealtime = findViewById(R.id.tv_realtime);
        tvFinal = findViewById(R.id.tv_final);
        tvTokens = findViewById(R.id.tv_tokens);
        btnInit = findViewById(R.id.btn_init);
        btnStart = findViewById(R.id.btn_start);
        btnStop = findViewById(R.id.btn_stop);
        btnTestSample = findViewById(R.id.btn_test_sample);
        spinnerModel = findViewById(R.id.spinner_model);
    }

    private void setupModelSelector() {
        modelOptions = ModelCatalog.all();
        ArrayAdapter<ModelCatalog.ModelOption> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                modelOptions
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerModel.setAdapter(adapter);
        selectedModel = modelOptions.isEmpty() ? null : modelOptions.get(0);
        spinnerModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                if (position >= 0 && position < modelOptions.size()) {
                    selectedModel = modelOptions.get(position);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // no-op
            }
        });
    }

    private void setupButtons() {
        btnInit.setOnClickListener(v -> initializeEngine());
        btnStart.setOnClickListener(v -> checkPermissionAndStart());
        btnStop.setOnClickListener(v -> stopRecognition());
        btnTestSample.setOnClickListener(v -> runSampleTest());
    }

    private void initializeEngine() {
        if (selectedModel == null) {
            showToast("No model selected");
            return;
        }
        if (engine != null) {
            engine.release();
        }
        engine = AsrEngineFactory.create(this);
        engine.setListener(this::handleEvent);

        RecognizerConfig defaults = new RecognizerConfig();
        RecognizerConfig baseConfig = AsrConfigLoader.loadFromAssets(this, "asr_config.json", defaults);
        RecognizerConfig config = new RecognizerConfig(
                baseConfig.audio,
                baseConfig.preprocess,
                baseConfig.pipeline,
                baseConfig.vad,
                baseConfig.inference,
                selectedModel.config
        );
        engine.initialize(config);

        showToast("Engine initialized: " + selectedModel.name);
        tvState.setText("Initialized - " + selectedModel.name);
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
        tvTokens.setText("");
    }

    private void stopRecognition() {
        if (engine != null) {
            engine.stop();
        }
    }

    private void runSampleTest() {
        if (!(engine instanceof StreamingAsrOrchestrator)) {
            showToast("Engine does not support sample test");
            return;
        }

        tvRealtime.setText("");
        tvFinal.setText("");
        tvTokens.setText("");

        new Thread(() -> {
            try {
                RecognizerConfig defaults = new RecognizerConfig();
                List<com.navis.bkacs.asr.audio.AudioFrame> frames = SampleAudioFrameExtractor.extractFramesFromAsset(
                        this,
                        "speech/sample-1.mp3",
                        defaults.audio.sampleRate,
                        defaults.audio.chunkMs
                );
                ((StreamingAsrOrchestrator) engine).runExternalFrames(frames);
            } catch (IOException e) {
                runOnUiThread(() -> showToast("Sample decode failed: " + e.getMessage()));
            }
        }, "sample-test-thread").start();
    }

    private void handleEvent(RecognitionEvent event) {
        runOnUiThread(() -> {
            if (event instanceof RecognitionEvent.PartialResult) {
                RecognitionEvent.PartialResult partial = (RecognitionEvent.PartialResult) event;
                tvRealtime.setText(partial.getText());
                displayWordTimestamps(partial.getTokens());
            } else if (event instanceof RecognitionEvent.FinalResult) {
                RecognitionEvent.FinalResult result = (RecognitionEvent.FinalResult) event;
                tvFinal.setText(result.getText());
                tvRealtime.setText("");
            } else if (event instanceof RecognitionEvent.StateChanged) {
                RecognitionEvent.StateChanged state = (RecognitionEvent.StateChanged) event;
                tvState.setText(state.getState().name());
            } else if (event instanceof RecognitionEvent.Error) {
                RecognitionEvent.Error error = (RecognitionEvent.Error) event;
                showToast("Error: " + error.getCode());
            }
        });
    }

    private void displayWordTimestamps(List<TokenTimestamp> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            tvTokens.setText("No token timestamps");
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (TokenTimestamp token : tokens) {
            sb.append(token.getToken())
              .append(" [")
              .append(token.getStartMs())
              .append("ms - ")
              .append(token.getEndMs())
              .append("ms]")
              .append("\n");
        }
        tvTokens.setText(sb.toString());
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
