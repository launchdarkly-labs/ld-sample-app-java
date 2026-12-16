// ToggleWear Mini: the three routes the page calls, and the sample data
// behind them.
//
// What to look for in this file:
//   1. Building a context              -> buildContext()
//   2. Evaluating a flag for a context -> getProducts()
//   3. Sending a custom event          -> addToCart()

package com.lddemo.javaapp;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonRawValue;
import com.launchdarkly.sdk.EvaluationDetail;
import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.LDValue;
import com.launchdarkly.sdk.json.JsonSerialization;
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

    // The shapes of the JSON that the three routes send to the browser.

    record ConfigResponse(String clientSideId, List<Shopper> shoppers) {
    }

    /** A product as the browser sees it. `memberPrice` is null when there is no discount. */
    record PricedProduct(String name, int price, Integer memberPrice, String image, boolean earlyAccess) {
    }

    /**
     * `memberPricingReason` is already JSON, made by the LaunchDarkly SDK.
     * It looks like {"kind":"RULE_MATCH","ruleIndex":0,"ruleId":"..."}.
     * `@JsonRawValue` puts it in the answer as it is.
     */
    record ProductsResponse(boolean memberPricing, @JsonRawValue String memberPricingReason,
            List<PricedProduct> products) {
    }

    record CartResponse(String event, String product) {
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

    /** Finds the shopper the browser asked for. Falls back to the guest. */
    static Shopper findShopper(String shopperKey) {
        for (Shopper shopper : SHOPPERS) {
            if (shopper.key().equals(shopperKey)) {
                return shopper;
            }
        }
        return SHOPPERS.get(0);
    }

    /**
     * GET /api/products?shopper=alex-rivera
     * Evaluates the `memberPricing` flag in Java for the chosen shopper.
     */
    @GetMapping("/api/products")
    ProductsResponse getProducts(@RequestParam(name = "shopper", required = false) String shopperKey) {
        LDContext context = buildContext(findShopper(shopperKey));

        // Evaluate the flag. The last argument is the fallback value, used when
        // the flag does not exist or LaunchDarkly cannot be reached.
        //
        // boolVariation() gives only the value. boolVariationDetail() also
        // gives the reason for the value, such as which rule matched.
        EvaluationDetail<Boolean> detail = client.boolVariationDetail("memberPricing", context, false);
        boolean memberPricing = detail.getValue();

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

        // The SDK writes the reason as JSON for us.
        String memberPricingReason = JsonSerialization.serialize(detail.getReason());

        return new ProductsResponse(memberPricing, memberPricingReason, products);
    }

    /**
     * POST /api/cart?shopper=alex-rivera&product=Bucket%20Hat
     * Sends a custom event to LaunchDarkly. Metrics count these events, so
     * you can measure what a flag change does to your shoppers.
     */
    @PostMapping("/api/cart")
    CartResponse addToCart(@RequestParam(name = "shopper", required = false) String shopperKey,
            @RequestParam(name = "product", defaultValue = "") String product) {
        LDContext context = buildContext(findShopper(shopperKey));

        // "add-to-cart" is the event key. A metric in LaunchDarkly listens for
        // this key. The data is optional and can be any JSON.
        client.trackData("add-to-cart", context, LDValue.buildObject().put("product", product).build());

        return new CartResponse("add-to-cart", product);
    }

}
