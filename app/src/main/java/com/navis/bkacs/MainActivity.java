package com.navis.bkacs;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.catalog.AsrModelCatalog;
import com.navis.bkacs.asr.catalog.AsrSampleCatalog;
import com.navis.bkacs.asr.ui.AsrUiEffect;
import com.navis.bkacs.asr.ui.AsrUiState;
import com.navis.bkacs.asr.ui.AsrViewModel;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;

import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_RECORD_AUDIO = 1001;

    private AsrViewModel viewModel;
    private TextView tvState;
    private TextView tvRuntimeLane;
    private TextView tvLastError;
    private TextView tvRealtime;
    private TextView tvRawOutput;
    private TextView tvFinal;
    private TextView tvTokens;
    private LinearLayout layoutLiveControls;
    private Button btnStart;
    private Button btnStop;
    private Button btnTestSample;
    private Button btnClearOutput;
    private Spinner spinnerModel;
    private Spinner spinnerPunctuationModel;
    private Spinner spinnerSample;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        viewModel = new ViewModelProvider(this).get(AsrViewModel.class);
        setupModelSelector();
        setupPunctuationModelSelector();
        setupSampleSelector();
        setupButtons();
        applyBenchmarkOverrides(getIntent() == null ? null : getIntent().getExtras());
        observeUiState();
    }

    public void applyBenchmarkOverrides(Bundle arguments) {
        viewModel.applyBenchmarkOverrides(arguments);
    }

    private void initViews() {
        tvState = findViewById(R.id.tv_state);
        tvRuntimeLane = findViewById(R.id.tv_runtime_lane);
        tvLastError = findViewById(R.id.tv_last_error);
        tvRealtime = findViewById(R.id.tv_realtime);
        tvRawOutput = findViewById(R.id.tv_raw_output);
        tvFinal = findViewById(R.id.tv_final);
        tvTokens = findViewById(R.id.tv_tokens);
        layoutLiveControls = findViewById(R.id.layout_live_controls);
        btnStart = findViewById(R.id.btn_start);
        btnStop = findViewById(R.id.btn_stop);
        btnTestSample = findViewById(R.id.btn_test_sample);
        btnClearOutput = findViewById(R.id.btn_clear_output);
        spinnerModel = findViewById(R.id.spinner_model);
        spinnerPunctuationModel = findViewById(R.id.spinner_punctuation_model);
        spinnerSample = findViewById(R.id.spinner_sample);
    }

    private void setupModelSelector() {
        ArrayAdapter<AsrModelCatalog.ModelOption> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                viewModel.getAsrModelOptions()
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerModel.setAdapter(adapter);
        spinnerModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                viewModel.selectAsrModel(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // no-op
            }
        });
    }

    private void setupPunctuationModelSelector() {
        ArrayAdapter<PunctuationModelCatalog.ModelOption> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                viewModel.getPunctuationModelOptions()
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPunctuationModel.setAdapter(adapter);
        spinnerPunctuationModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                viewModel.selectPunctuationModel(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // no-op
            }
        });
    }

    private void setupSampleSelector() {
        bindSampleSelectorOptions();
        spinnerSample.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                viewModel.selectSample(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // no-op
            }
        });
    }

    private void bindSampleSelectorOptions() {
        ArrayAdapter<AsrSampleCatalog.SampleOption> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                viewModel.getSampleOptions()
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSample.setAdapter(adapter);
    }

    private void setupButtons() {
        btnStart.setOnClickListener(v -> checkPermissionAndStart());
        btnStop.setOnClickListener(v -> viewModel.stopRecognition());
        btnTestSample.setOnClickListener(v -> viewModel.runSampleTest());
        btnClearOutput.setOnClickListener(v -> viewModel.clearOutputs());
    }

    private void observeUiState() {
        viewModel.getUiState().observe(this, this::renderUiState);
        viewModel.getUiEffect().observe(this, this::handleUiEffect);
    }

    private void renderUiState(AsrUiState state) {
        if (state == null) {
            return;
        }
        tvState.setText(state.state.name());
        tvRuntimeLane.setText(state.runtimeLaneSummary);
        tvLastError.setText(state.lastError == null ? "" : state.lastError);
        tvRealtime.setText(state.realtimeText);
        tvRawOutput.setText(state.rawFinalText);
        tvFinal.setText(state.finalText);
        displayWordTimestamps(state.tokens);

        refreshSampleSelectorIfNeeded();
        syncSpinnerSelection(spinnerModel, findAsrModelIndex(state.selectedAsrModelName));
        syncSpinnerSelection(spinnerPunctuationModel, findPunctuationModelIndex(state.selectedPunctuationModelName));
        syncSpinnerSelection(spinnerSample, findSampleIndex(state.selectedSampleId));

        if (layoutLiveControls != null) {
            layoutLiveControls.setVisibility(state.liveControlsEnabled ? View.VISIBLE : View.GONE);
        }
        boolean interactionLocked = state.isInitializing || state.isSwitchingModel || state.isRunningSampleTest;
        btnStart.setEnabled(state.liveControlsEnabled && !interactionLocked);
        btnStop.setEnabled(state.liveControlsEnabled && state.state == com.navis.bkacs.asr.api.RecognizerState.RUNNING);
        btnTestSample.setEnabled(!interactionLocked);
        btnClearOutput.setEnabled(!interactionLocked);
        spinnerModel.setEnabled(!interactionLocked);
        spinnerPunctuationModel.setEnabled(!interactionLocked);
        spinnerSample.setEnabled(!interactionLocked);
    }

    private void handleUiEffect(AsrUiEffect effect) {
        if (effect == null || effect.message.isEmpty()) {
            return;
        }
        showToast(effect.message);
        viewModel.consumeUiEffect();
    }

    private void checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQUEST_RECORD_AUDIO);
        } else {
            viewModel.startRecognition();
        }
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

    private void syncSpinnerSelection(Spinner spinner, int index) {
        if (index < 0 || spinner.getSelectedItemPosition() == index) {
            return;
        }
        spinner.setSelection(index);
    }

    private int findAsrModelIndex(String modelName) {
        List<AsrModelCatalog.ModelOption> options = viewModel.getAsrModelOptions();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).name.equals(modelName)) {
                return i;
            }
        }
        return -1;
    }

    private int findPunctuationModelIndex(String modelName) {
        List<PunctuationModelCatalog.ModelOption> options = viewModel.getPunctuationModelOptions();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).displayName.equals(modelName)) {
                return i;
            }
        }
        return -1;
    }

    private int findSampleIndex(String sampleId) {
        List<AsrSampleCatalog.SampleOption> options = viewModel.getSampleOptions();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).sampleId.equals(sampleId)) {
                return i;
            }
        }
        return -1;
    }

    private void refreshSampleSelectorIfNeeded() {
        if (spinnerSample == null) {
            return;
        }
        List<AsrSampleCatalog.SampleOption> options = viewModel.getSampleOptions();
        if (!(spinnerSample.getAdapter() instanceof ArrayAdapter)) {
            bindSampleSelectorOptions();
            return;
        }
        if (spinnerSample.getAdapter().getCount() != options.size()) {
            bindSampleSelectorOptions();
            return;
        }
        for (int i = 0; i < options.size(); i++) {
            Object item = spinnerSample.getAdapter().getItem(i);
            if (!(item instanceof AsrSampleCatalog.SampleOption)) {
                bindSampleSelectorOptions();
                return;
            }
            AsrSampleCatalog.SampleOption current = (AsrSampleCatalog.SampleOption) item;
            AsrSampleCatalog.SampleOption expected = options.get(i);
            if (!current.sampleId.equals(expected.sampleId)
                    || !current.displayLabel.equals(expected.displayLabel)) {
                bindSampleSelectorOptions();
                return;
            }
        }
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
                viewModel.startRecognition();
            } else {
                showToast("Record audio permission denied");
            }
        }
    }
}
