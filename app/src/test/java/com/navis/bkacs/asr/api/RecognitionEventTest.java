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
        WordTimestamp word1 = new WordTimestamp("hello", 1000L, 1200L);
        WordTimestamp word2 = new WordTimestamp("world", 1300L, 1500L);

        RecognitionEvent.PartialResult event = new RecognitionEvent.PartialResult(
                "hello world",
                Arrays.asList(word1, word2)
        );

        Assert.assertEquals("hello world", event.getText());
        Assert.assertEquals(2, event.getWords().size());
        Assert.assertEquals("hello", event.getWords().get(0).getWord());
        Assert.assertEquals(1000L, event.getWords().get(0).getStartMs());
        Assert.assertEquals("world", event.getWords().get(1).getWord());
    }

    @Test
    public void partialResult_emptyWordsAllowed() {
        RecognitionEvent.PartialResult event = new RecognitionEvent.PartialResult(
                "test",
                Collections.emptyList()
        );

        Assert.assertEquals("test", event.getText());
        Assert.assertTrue(event.getWords().isEmpty());
    }

    @Test
    public void finalResult_carriesTextAndWords() {
        WordTimestamp word = new WordTimestamp("speech", 500L, 800L);

        RecognitionEvent.FinalResult event = new RecognitionEvent.FinalResult(
                "speech",
                Collections.singletonList(word)
        );

        Assert.assertEquals("speech", event.getText());
        Assert.assertEquals(1, event.getWords().size());
        Assert.assertEquals(500L, event.getWords().get(0).getStartMs());
        Assert.assertEquals(800L, event.getWords().get(0).getEndMs());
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
        WordTimestamp word = new WordTimestamp("test", 1000L, 1200L);

        Assert.assertEquals("test", word.getWord());
        Assert.assertEquals(1000L, word.getStartMs());
        Assert.assertEquals(1200L, word.getEndMs());
    }

    @Test
    public void wordTimestamp_emptyWordAllowed() {
        WordTimestamp word = new WordTimestamp("", 0L, 0L);

        Assert.assertEquals("", word.getWord());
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
