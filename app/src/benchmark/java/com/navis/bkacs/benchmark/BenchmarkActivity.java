package com.navis.bkacs.benchmark;

import android.app.ActivityManager;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.navis.bkacs.R;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class BenchmarkActivity extends AppCompatActivity {
    public static final String EXTRA_REQUEST_PATH = "benchmark_request_path";
    private static final String TAG = "ModelBenchmark";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView modelView;
    private TextView statusView;
    private TextView resultView;
    private Button runButton;
    private BenchmarkRequest request;
    private File payloadRoot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_benchmark);
        modelView = findViewById(R.id.benchmark_model);
        statusView = findViewById(R.id.benchmark_status);
        resultView = findViewById(R.id.benchmark_result);
        runButton = findViewById(R.id.benchmark_run);
        try {
            payloadRoot = new File(getExternalFilesDir(null), "benchmark").getCanonicalFile();
            String requestPath = getIntent().getStringExtra(EXTRA_REQUEST_PATH);
            if (requestPath == null || requestPath.trim().isEmpty()) {
                requestPath = "request.json";
            }
            File requestFile = new File(payloadRoot, requestPath).getCanonicalFile();
            if (!requestFile.toPath().startsWith(payloadRoot.toPath()) || !requestFile.isFile()) {
                throw new IllegalArgumentException("Benchmark request is unavailable");
            }
            request = BenchmarkRequest.fromJson(
                    new String(Files.readAllBytes(requestFile.toPath()), StandardCharsets.UTF_8)
            );
            modelView.setText(request.model + "\n" + request.configuration);
            setStatus("READY");
            runButton.setOnClickListener(view -> executeBenchmark());
        } catch (Exception error) {
            fail(error);
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void executeBenchmark() {
        runButton.setEnabled(false);
        setStatus("RUNNING");
        executor.execute(() -> {
            try {
                try (OrtModelBenchmarkSession session = new OrtModelBenchmarkSession(
                        getApplicationContext(), payloadRoot, request
                )) {
                    int pssAfterLoad = currentPssKib();
                    BenchmarkEngine.Measurement measurement = BenchmarkEngine.measure(
                            session,
                            SystemClock::elapsedRealtimeNanos,
                            request.warmupIterations,
                            request.measurementIterations
                    );
                    int pssAfterRun = currentPssKib();
                    BenchmarkQualityValidator.Evidence qualityEvidence = session.validateQuality();
                    BenchmarkPlacementEvidence placementEvidence = session.validatePlacement();
                    BenchmarkResult result = new BenchmarkResult(
                            request,
                            session.artifactId(),
                            session.payloadManifestChecksum(),
                            measurement.latencyMs,
                            session.sessionCreationMs(),
                            pssAfterLoad,
                            pssAfterRun,
                            session.isRuntimeOutputValid(),
                            qualityEvidence,
                            placementEvidence
                    );
                    File output = new File(
                            new File(payloadRoot, "results"),
                            "result-" + request.configuration + "-" + request.runIndex + ".json"
                    );
                    result.write(output);
                    BenchmarkStatistics statistics = BenchmarkStatistics.from(measurement.latencyMs);
                    runOnUiThread(() -> {
                        resultView.setText(String.format(
                                Locale.US,
                                "median %.3f ms | p95 %.3f ms",
                                statistics.medianMs,
                                statistics.p95Ms
                        ));
                        setStatus("COMPLETED");
                    });
                    Log.i(TAG, "COMPLETED result=" + output.getAbsolutePath());
                }
            } catch (Exception error) {
                runOnUiThread(() -> fail(error));
            }
        });
    }

    private int currentPssKib() {
        Debug.MemoryInfo[] memory = ((ActivityManager) getSystemService(ACTIVITY_SERVICE))
                .getProcessMemoryInfo(new int[]{android.os.Process.myPid()});
        return memory.length == 0 ? 0 : memory[0].getTotalPss();
    }

    private void setStatus(String status) {
        statusView.setText(status);
        statusView.setContentDescription(status);
    }

    private void fail(Exception error) {
        Log.e(TAG, "FAILED", error);
        setStatus("FAILED");
        resultView.setText(error.getClass().getSimpleName() + ": " + error.getMessage());
        runButton.setText("Retry");
        runButton.setVisibility(View.VISIBLE);
        runButton.setEnabled(request != null);
    }
}
