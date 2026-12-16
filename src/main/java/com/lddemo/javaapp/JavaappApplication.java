// ToggleWear Mini: a small storefront that shows how to use LaunchDarkly
// feature flags and targeting from Java and from JavaScript in the browser.
//
// This file starts the app and connects to LaunchDarkly.
//
// What to look for:
//   1. Connecting to LaunchDarkly      -> ldClient() in this file
//   2. Building a context              -> buildContext() in StoreController.java
//   3. Evaluating a flag for a context -> getProducts() in StoreController.java
//   4. Sending a custom event          -> addToCart() in StoreController.java
//   5. The browser half                -> src/main/resources/static/js/app.js

package com.lddemo.javaapp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;

import com.launchdarkly.sdk.server.LDClient;

import jakarta.annotation.PreDestroy;

@SpringBootApplication
public class JavaappApplication {

    /** The port the site runs on. It is set in src/main/resources/application.properties. */
    @Value("${server.port}")
    private int port;

    /**
     * Connect to LaunchDarkly. Create one client and share it for the life
     * of the app. It keeps a streaming connection open, so flag changes
     * arrive within moments and every evaluation uses the latest rules.
     *
     * Spring calls this method once at startup and hands the client to
     * StoreController. When the app stops, Spring calls the client's close()
     * method, which sends any analytics events that are still waiting and
     * then disconnects.
     *
     * LD_SDK_KEY comes from the .env file or from an environment variable.
     */
    @Bean
    LDClient ldClient(@Value("${LD_SDK_KEY}") String sdkKey) {
        // This waits up to 5 seconds for the first set of flag data.
        LDClient client = new LDClient(sdkKey);

        if (client.isInitialized()) {
            System.out.println("LaunchDarkly SDK successfully initialized!");
        } else {
            System.err.println("LaunchDarkly SDK failed to initialize. Flags will use fallback values.");
        }
        return client;
    }

    // Note: the Java SDK can also tell you when a flag changes, with
    // client.getFlagTracker().addFlagChangeListener(...). This app does not
    // need it: the client always holds the latest flag data, so each request
    // evaluates the current rules. The browser listens for changes instead
    // (see static/js/app.js).

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        System.out.println("ToggleWear Mini is running at http://localhost:" + port);
    }

    /** Spring calls this when the app stops, after it has closed the LaunchDarkly client. */
    @PreDestroy
    public void onStop() {
        System.out.println("Service closed successfully");
    }

    public static void main(String[] args) {
        SpringApplication.run(JavaappApplication.class, args);
    }

}
