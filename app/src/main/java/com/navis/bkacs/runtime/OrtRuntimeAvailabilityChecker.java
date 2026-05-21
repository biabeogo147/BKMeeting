package com.navis.bkacs.runtime;

public final class OrtRuntimeAvailabilityChecker {
    public Availability check() {
        return check(() -> Class.forName(
                "ai.onnxruntime.OrtEnvironment",
                true,
                OrtRuntimeAvailabilityChecker.class.getClassLoader()
        ));
    }

    Availability check(LoaderProbe loaderProbe) {
        LoaderProbe probe = loaderProbe == null ? () -> { } : loaderProbe;
        try {
            probe.load();
            return Availability.available();
        } catch (ExceptionInInitializerError error) {
            return Availability.unavailable(messageFor(error));
        } catch (NoClassDefFoundError error) {
            return Availability.unavailable(messageFor(error));
        } catch (UnsatisfiedLinkError error) {
            return Availability.unavailable(messageFor(error));
        } catch (Throwable error) {
            return Availability.unavailable(messageFor(error));
        }
    }

    private static String messageFor(Throwable error) {
        if (error == null) {
            return "unknown ORT runtime error";
        }
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = error.getClass().getSimpleName();
        }
        return error.getClass().getSimpleName() + ": " + message;
    }

    interface LoaderProbe {
        void load() throws Throwable;
    }

    public static final class Availability {
        public final boolean available;
        public final String reason;

        private Availability(boolean available, String reason) {
            this.available = available;
            this.reason = reason == null ? "" : reason;
        }

        public static Availability available() {
            return new Availability(true, "");
        }

        public static Availability unavailable(String reason) {
            return new Availability(false, reason);
        }
    }
}
