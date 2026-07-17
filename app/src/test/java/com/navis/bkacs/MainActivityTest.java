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
        Assert.assertTrue(layout.contains("BKMeeting Sample Runner"));
        Assert.assertFalse(layout.contains("BKMeeting Realtime Harness"));
        Assert.assertFalse(layout.contains("Switch lanes, choose a bundled sample, and inspect raw versus punctuated output in one place."));
        Assert.assertTrue(layout.contains("@+id/layout_live_controls"));
        Assert.assertTrue(layout.contains("@+id/btn_test_sample"));
        Assert.assertTrue(layout.contains("@+id/btn_clear_output"));
        Assert.assertTrue(layout.contains("Clear output"));
        Assert.assertTrue(
                "Raw output should appear before Punctuation output",
                layout.indexOf("Raw output") < layout.indexOf("Punctuation output")
        );
        Assert.assertTrue(
                "Clear output should appear after Test Sample",
                layout.indexOf("@+id/btn_test_sample") < layout.indexOf("@+id/btn_clear_output")
        );
    }
}
