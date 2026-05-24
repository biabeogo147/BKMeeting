package com.navis.bkacs.asr.api;

import java.util.Collections;
import java.util.List;

public abstract class RecognitionEvent {
    private RecognitionEvent() {}

    public static final class PartialResult extends RecognitionEvent {
        private final String text;
        private final List<TokenTimestamp> tokens;

        public PartialResult(String text, List<TokenTimestamp> tokens) {
            this.text = text;
            this.tokens = tokens == null ? Collections.emptyList() : tokens;
        }

        public String getText() {
            return text;
        }

        public List<TokenTimestamp> getTokens() {
            return tokens;
        }
    }

    public static final class FinalResult extends RecognitionEvent {
        private final String text;
        private final List<TokenTimestamp> tokens;

        public FinalResult(String text, List<TokenTimestamp> tokens) {
            this.text = text;
            this.tokens = tokens == null ? Collections.emptyList() : tokens;
        }

        public String getText() {
            return text;
        }

        public List<TokenTimestamp> getTokens() {
            return tokens;
        }
    }

    public static final class RawFinalResult extends RecognitionEvent {
        private final String text;
        private final List<TokenTimestamp> tokens;

        public RawFinalResult(String text, List<TokenTimestamp> tokens) {
            this.text = text;
            this.tokens = tokens == null ? Collections.emptyList() : tokens;
        }

        public String getText() {
            return text;
        }

        public List<TokenTimestamp> getTokens() {
            return tokens;
        }
    }

    public static final class StateChanged extends RecognitionEvent {
        private final RecognizerState state;

        public StateChanged(RecognizerState state) {
            this.state = state;
        }

        public RecognizerState getState() {
            return state;
        }
    }

    public static final class Error extends RecognitionEvent {
        private final String code;
        private final String message;
        private final Throwable cause;

        public Error(String code, String message, Throwable cause) {
            this.code = code;
            this.message = message;
            this.cause = cause;
        }

        public String getCode() {
            return code;
        }

        public String getMessage() {
            return message;
        }

        public Throwable getCause() {
            return cause;
        }
    }
}
