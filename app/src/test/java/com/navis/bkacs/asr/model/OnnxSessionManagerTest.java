package com.navis.bkacs.asr.model;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * Unit tests for OnnxSessionManager.
 * Tests session lifecycle without complex mocking.
 */
public class OnnxSessionManagerTest {

    private OnnxSessionManager sessionManager;

    @Before
    public void setUp() {
        sessionManager = new OnnxSessionManager();
    }

    @Test
    public void isLoaded_returnsFalseInitially() {
        Assert.assertFalse(sessionManager.isLoaded());
    }

    @Test
    public void getEncoderSession_throwsWhenNotLoaded() {
        try {
            sessionManager.getEncoderSession();
            Assert.fail("Should throw IllegalStateException when not loaded");
        } catch (IllegalStateException e) {
            Assert.assertEquals("ONNX session is not loaded", e.getMessage());
        }
    }

    @Test
    public void getDecoderSession_throwsWhenNotLoaded() {
        try {
            sessionManager.getDecoderSession();
            Assert.fail("Should throw IllegalStateException when not loaded");
        } catch (IllegalStateException e) {
            Assert.assertEquals("ONNX session is not loaded", e.getMessage());
        }
    }

    @Test
    public void getJoinerSession_throwsWhenNotLoaded() {
        try {
            sessionManager.getJoinerSession();
            Assert.fail("Should throw IllegalStateException when not loaded");
        } catch (IllegalStateException e) {
            Assert.assertEquals("ONNX session is not loaded", e.getMessage());
        }
    }

    @Test
    public void close_safeWhenNotLoaded() {
        // Should not throw when closing unloaded manager
        try {
            sessionManager.close();
        } catch (Exception e) {
            Assert.fail("close() should be safe when not loaded: " + e.getMessage());
        }
    }

    @Test
    public void close_idempotent() {
        // Multiple close calls should be safe
        try {
            sessionManager.close();
            sessionManager.close();
            sessionManager.close();
        } catch (Exception e) {
            Assert.fail("Multiple close() calls should be safe: " + e.getMessage());
        }
    }
}
