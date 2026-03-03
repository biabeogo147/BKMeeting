package com.navis.bkacs.asr.api;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Unit tests for RecognitionEvent and its nested event types.
 */
public class RecognitionEventTest {

    @Test
    public void stateChanged_carriesState() {
        RecognitionEvent.StateChanged event = new RecognitionEvent.StateChanged(RecognizerState.RUNNING);

        Assert.assertEquals(RecognizerState.RUNNING, event.getState());

        RecognitionEvent.StateChanged initialized = new RecognitionEvent.StateChanged(RecognizerState.INITIALIZED);
        Assert.assertEquals(RecognizerState.INITIALIZED, initialized.getState());
    }

    @Test
    public void partialResult_carriesTextAndWords() {
        TokenTimestamp word1 = new TokenTimestamp("hello", 1000L, 1200L);
        TokenTimestamp word2 = new TokenTimestamp("world", 1300L, 1500L);

        RecognitionEvent.PartialResult event = new RecognitionEvent.PartialResult(
                "hello world",
                Arrays.asList(word1, word2)
        );

        Assert.assertEquals("hello world", event.getText());
        Assert.assertEquals(2, event.getTokens().size());
        Assert.assertEquals("hello", event.getTokens().get(0).getToken());
        Assert.assertEquals(1000L, event.getTokens().get(0).getStartMs());
        Assert.assertEquals("world", event.getTokens().get(1).getToken());
    }

    @Test
    public void partialResult_emptyWordsAllowed() {
        RecognitionEvent.PartialResult event = new RecognitionEvent.PartialResult(
                "test",
                Collections.emptyList()
        );

        Assert.assertEquals("test", event.getText());
        Assert.assertTrue(event.getTokens().isEmpty());
    }

    @Test
    public void finalResult_carriesTextAndWords() {
        TokenTimestamp word = new TokenTimestamp("speech", 500L, 800L);

        RecognitionEvent.FinalResult event = new RecognitionEvent.FinalResult(
                "speech",
                Collections.singletonList(word)
        );

        Assert.assertEquals("speech", event.getText());
        Assert.assertEquals(1, event.getTokens().size());
        Assert.assertEquals(500L, event.getTokens().get(0).getStartMs());
        Assert.assertEquals(800L, event.getTokens().get(0).getEndMs());
    }

    @Test
    public void error_carriesCodeMessageCause() {
        Exception cause = new RuntimeException("Original error");

        RecognitionEvent.Error event = new RecognitionEvent.Error(
                "MODEL_LOAD_FAILED",
                "Could not load model",
                cause
        );

        Assert.assertEquals("MODEL_LOAD_FAILED", event.getCode());
        Assert.assertEquals("Could not load model", event.getMessage());
        Assert.assertEquals(cause, event.getCause());
    }

    @Test
    public void error_nullCauseAllowed() {
        RecognitionEvent.Error event = new RecognitionEvent.Error(
                "UNKNOWN_ERROR",
                "Something went wrong",
                null
        );

        Assert.assertEquals("UNKNOWN_ERROR", event.getCode());
        Assert.assertNull(event.getCause());
    }

    @Test
    public void allRecognizerStates_defined() {
        // Verify all expected states exist
        Assert.assertNotNull(RecognizerState.INITIALIZED);
        Assert.assertNotNull(RecognizerState.RUNNING);
        Assert.assertNotNull(RecognizerState.STOPPED);
        Assert.assertNotNull(RecognizerState.RELEASED);
        Assert.assertNotNull(RecognizerState.IDLE);
    }

    @Test
    public void wordTimestamp_fieldsCorrect() {
        TokenTimestamp word = new TokenTimestamp("test", 1000L, 1200L);

        Assert.assertEquals("test", word.getToken());
        Assert.assertEquals(1000L, word.getStartMs());
        Assert.assertEquals(1200L, word.getEndMs());
    }

    @Test
    public void wordTimestamp_emptyWordAllowed() {
        TokenTimestamp word = new TokenTimestamp("", 0L, 0L);

        Assert.assertEquals("", word.getToken());
        Assert.assertEquals(0L, word.getStartMs());
        Assert.assertEquals(0L, word.getEndMs());
    }

    @Test
    public void eventType_variantsWork() {
        // Test that event type enum works correctly
        RecognitionEvent stateEvent = new RecognitionEvent.StateChanged(RecognizerState.RUNNING);
        RecognitionEvent partialEvent = new RecognitionEvent.PartialResult("text", Collections.emptyList());
        RecognitionEvent finalEvent = new RecognitionEvent.FinalResult("text", Collections.emptyList());
        RecognitionEvent errorEvent = new RecognitionEvent.Error("CODE", "msg", null);

        Assert.assertNotNull(stateEvent);
        Assert.assertNotNull(partialEvent);
        Assert.assertNotNull(finalEvent);
        Assert.assertNotNull(errorEvent);
    }
}
