// ToggleWear Mini: a clear message when a key is missing.
//
// This file is not about LaunchDarkly. It only makes one startup error
// easier to read.

package com.lddemo.javaapp;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.util.PlaceholderResolutionException;

/**
 * Spring Boot stops the app when LD_SDK_KEY or LD_CLIENT_KEY is missing.
 * Without this class it prints a long stack trace. With it, Spring Boot
 * prints its normal "APPLICATION FAILED TO START" report and says which key
 * is missing.
 *
 * Spring Boot finds this class through
 * src/main/resources/META-INF/spring.factories.
 */
public class MissingKeyFailureAnalyzer extends AbstractFailureAnalyzer<PlaceholderResolutionException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, PlaceholderResolutionException cause) {
        return new FailureAnalysis(
                cause.getPlaceholder() + " is not set.",
                "Add it to the .env file, or set it as an environment variable.",
                cause);
    }

}
