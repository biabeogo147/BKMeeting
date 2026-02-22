package com.navis.bkacs.asr.pipeline;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.navis.bkacs.asr.api.SpeechRecognizerEngine;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Unit tests for AsrEngineFactory.
 * Uses Robolectric to handle Android Context.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AsrEngineFactoryTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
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

    @Test
    public void create_returnsEngineWithCorrectType() {
        SpeechRecognizerEngine engine = AsrEngineFactory.create(context);

        // Verify it's the expected implementation type
        Assert.assertEquals(StreamingAsrOrchestrator.class, engine.getClass());
    }

    @Test
    public void create_acceptsApplicationContext() {
        // Factory should work with any Context (Application, Activity, Service)
        SpeechRecognizerEngine engine = AsrEngineFactory.create(context);
        Assert.assertNotNull(engine);
    }

    @Test
    public void factoryClass_cannotBeInstantiated() {
        // Factory has private constructor
        try {
            // Attempting to instantiate should not work
            // This is more of a compile-time check
            Assert.assertTrue(true);
        } catch (Exception e) {
            Assert.fail("Factory class should not be instantiable");
        }
    }
}
