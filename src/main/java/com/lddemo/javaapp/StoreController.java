// ToggleWear Mini: the two routes the page calls, and the sample data
// behind them.
//
// What to look for in this file:
//   1. Building a context              -> buildContext()
//   2. Evaluating a flag for a context -> getProducts()

package com.lddemo.javaapp;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.server.LDClient;

@RestController
public class StoreController {

    // -----------------------------------------------------------------------
    // Sample data
    // -----------------------------------------------------------------------

    /**
     * The people you can "shop as". Each one becomes a LaunchDarkly context.
     * `role` and `tier` are the attributes the targeting rules look at.
     *
     * @param role "shopper", "beta" or "developer"
     * @param tier "none", "gold" or "platinum"
     */
    record Shopper(String key, String name, String role, String tier, boolean anonymous) {
    }

    static final List<Shopper> SHOPPERS = List.of(
            new Shopper("guest", "Guest", "shopper", "none", true),
            new Shopper("alex-rivera", "Alex Rivera", "shopper", "gold", false),
            new Shopper("diane-whitaker", "Diane Whitaker", "shopper", "platinum", false),
            new Shopper("megan-caldwell", "Megan Caldwell", "beta", "none", false),
            new Shopper("chris-donovan", "Chris Donovan", "developer", "none", false));

    /**
     * @param price       whole US dollars
     * @param earlyAccess part of the "early access drop"
     */
    record Product(String name, int price, String image, boolean earlyAccess) {
    }

    static final List<Product> PRODUCTS = List.of(
            new Product("ToggleWear Hoodie", 68, "hoodie.webp", true),
            new Product("ToggleWear Tee", 34, "tee.webp", true),
            new Product("Bucket Hat", 34, "bucket-hat.webp", true),
            new Product("Checkerboard Socks", 18, "socks.webp", true),
            new Product("ToggleWear Cap", 32, "cap.webp", false),
            new Product("Enamel Mug Set", 28, "mugs.webp", false),
            new Product("Sticker Pack", 12, "stickers.webp", false),
            new Product("Canvas Tote", 24, "tote.webp", false));

    // The shapes of the JSON that the two routes send to the browser.

    record ConfigResponse(String clientSideId, List<Shopper> shoppers) {
    }

    /** A product as the browser sees it. `memberPrice` is null when there is no discount. */
    record PricedProduct(String name, int price, Integer memberPrice, String image, boolean earlyAccess) {
    }

    record ProductsResponse(boolean memberPricing, List<PricedProduct> products) {
    }

    // -----------------------------------------------------------------------
    // LaunchDarkly
    // -----------------------------------------------------------------------

    private final LDClient client;
    private final String clientSideId;

    /**
     * Spring passes in the LaunchDarkly client that was created in
     * JavaappApplication.java, and the client-side ID from the .env file
     * or from an environment variable.
     */
    public StoreController(LDClient client, @Value("${LD_CLIENT_KEY}") String clientSideId) {
        this.client = client;
        this.clientSideId = clientSideId;
    }

    /**
     * A context tells LaunchDarkly who a flag is being evaluated for.
     * Targeting rules match on its attributes (here: `role` and `tier`).
     * The browser builds the same context in static/js/app.js.
     */
    static LDContext buildContext(Shopper shopper) {
        return LDContext.builder(shopper.key())
                .kind("user")
                .name(shopper.name())
                .anonymous(shopper.anonymous())
                .set("role", shopper.role())
                .set("tier", shopper.tier())
                .build();
    }

    // -----------------------------------------------------------------------
    // Routes
    // -----------------------------------------------------------------------

    // The page itself, and everything else that is not listed here, is a
    // plain file from the src/main/resources/static folder.

    /**
     * GET /api/config
     * Gives the browser what it needs to start the JavaScript SDK.
     * The client-side ID is safe to share with browsers. The SDK key is not.
     */
    @GetMapping("/api/config")
    ConfigResponse getConfig() {
        return new ConfigResponse(clientSideId, SHOPPERS);
    }

    /**
     * GET /api/products?shopper=alex-rivera
     * Evaluates the `memberPricing` flag in Java for the chosen shopper.
     */
    @GetMapping("/api/products")
    ProductsResponse getProducts(@RequestParam(name = "shopper", required = false) String shopperKey) {
        // Find the shopper the browser asked for. Fall back to the guest.
        Shopper shopper = SHOPPERS.get(0);
        for (Shopper each : SHOPPERS) {
            if (each.key().equals(shopperKey)) {
                shopper = each;
            }
        }
        LDContext context = buildContext(shopper);

        // Evaluate the flag. The last argument is the fallback value, used when
        // the flag does not exist or LaunchDarkly cannot be reached.
        boolean memberPricing = client.boolVariation("memberPricing", context, false);

        List<PricedProduct> products = new ArrayList<>();
        for (Product product : PRODUCTS) {
            Integer memberPrice = null;
            if (memberPricing) {
                // Members get 15% off, rounded to the nearest dollar.
                memberPrice = (int) Math.round(product.price() * 0.85);
            }
            products.add(new PricedProduct(product.name(), product.price(), memberPrice, product.image(),
                    product.earlyAccess()));
        }

        return new ProductsResponse(memberPricing, products);
    }

}
