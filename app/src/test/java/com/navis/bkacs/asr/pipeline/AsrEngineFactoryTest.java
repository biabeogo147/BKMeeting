package com.navis.bkacs.asr.pipeline;

import android.content.Context;

import com.navis.bkacs.asr.api.SpeechRecognizerEngine;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * Unit tests for AsrEngineFactory.
 */
public class AsrEngineFactoryTest {

    private Context context;

    @Before
    public void setUp() {
        context = Mockito.mock(Context.class);
        Mockito.when(context.getApplicationContext()).thenReturn(context);
    }

    @Test
    public void create_returnsStreamingAsrOrchestrator() {
        SpeechRecognizerEngine engine = AsrEngineFactory.create(context);

        Assert.assertNotNull(engine);
        Assert.assertTrue(engine instanceof StreamingAsrOrchestrator);
    }

    @Test
    public void create_returnsNewInstanceEachCall() {
        SpeechRecognizerEngine engine1 = AsrEngineFactory.create(context);
        SpeechRecognizerEngine engine2 = AsrEngineFactory.create(context);

        Assert.assertNotNull(engine1);
        Assert.assertNotNull(engine2);
        Assert.assertNotSame(engine1, engine2);
    }
}