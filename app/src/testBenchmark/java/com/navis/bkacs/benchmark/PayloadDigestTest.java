package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class PayloadDigestTest {
    @Test
    public void calculatesLowercaseSha256ForPayloadProvenance() throws Exception {
        Path file = Files.createTempFile("benchmark-payload", ".json");
        Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));

        assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                PayloadDigest.sha256(file.toFile())
        );
    }
}
