package com.navis.bkacs;

import org.junit.Assert;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class MainActivityTest {
    @Test
    public void activityLayout_includesSampleSelectorAndSeparateTranscriptAreas() throws Exception {
        String layout = new String(
                Files.readAllBytes(Path.of("src/main/res/layout/activity_main.xml")),
                StandardCharsets.UTF_8
        );

        Assert.assertTrue(layout.contains("Session Controls"));
        Assert.assertTrue(layout.contains("Transcript Outputs"));
        Assert.assertTrue(layout.contains("@+id/spinner_sample"));
        Assert.assertTrue(layout.contains("@+id/tv_realtime"));
        Assert.assertTrue(layout.contains("@+id/tv_raw_output"));
        Assert.assertTrue(layout.contains("@+id/tv_final"));
        Assert.assertTrue(layout.contains("Punctuation output"));
        Assert.assertTrue(layout.contains("Raw output"));
        Assert.assertTrue(layout.contains("Token timestamps"));
    }
}
